package com.secondcircuit;

import com.secondcircuit.config.SecurityConfig;
import com.secondcircuit.controller.AdminController;
import com.secondcircuit.model.DeviceCategory;
import com.secondcircuit.model.RecyclingCenter;
import com.secondcircuit.model.RecyclingCenter.Service;
import com.secondcircuit.model.RecyclingCenter.VerificationStatus;
import com.secondcircuit.model.User;
import com.secondcircuit.repository.RecyclingCenterRepository;
import com.secondcircuit.service.ApiException;
import com.secondcircuit.service.CenterService;
import com.secondcircuit.service.UserService;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminController.class)
@Import({SecurityConfig.class, CenterService.class})
class AdminControllerTest {

    private static final String CENTER = "/api/admin/centers/center-id";
    private static final String OWNER = "operator-id";
    private static final String ADMIN = "admin-id";

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private UserService users;
    @MockitoBean
    private RecyclingCenterRepository centers;
    @MockitoBean
    private MongoTemplate mongo;

    @BeforeEach
    void accountRoles() {
        User admin = account(ADMIN, User.Role.ADMIN);
        User operator = account(OWNER, User.Role.USER);
        when(users.findActiveAccount(ADMIN)).thenReturn(Optional.of(admin));
        when(users.findActiveAccount(OWNER)).thenReturn(Optional.of(operator));
        when(users.effectiveRole(admin)).thenReturn(User.Role.ADMIN);
        when(users.effectiveRole(operator)).thenReturn(User.Role.USER);
    }

    @Test
    void protectsReviewAndAccountControls() throws Exception {
        mvc.perform(get("/api/admin/users")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/centers").with(user(OWNER))).andExpect(status().isForbidden());
        mvc.perform(patch(CENTER + "/approve").with(user(OWNER)).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(patch(CENTER + "/approve").with(user(ADMIN).roles("ADMIN"))).andExpect(status().isForbidden());
        verify(centers, never()).findById("center-id");
    }

    @Test
    void approvalCanResumeAfterTheRoleUpdateFails() throws Exception {
        RecyclingCenter center = pendingCenter();
        when(centers.findById("center-id")).thenReturn(Optional.of(center));
        when(centers.save(center)).thenReturn(center);
        doThrow(new ApiException(HttpStatus.CONFLICT, "The center operator account is unavailable."))
                .doNothing().when(users).grantCenterStaff(OWNER);

        mvc.perform(patch(CENTER + "/approve").with(user(ADMIN).roles("ADMIN")).with(csrf()))
                .andExpect(status().isConflict());
        assertThat(center.isInApproval()).isTrue();
        assertThat(center.allowsOperatorAccess()).isFalse();

        mvc.perform(patch(CENTER + "/approve").with(user(ADMIN).roles("ADMIN")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.center.verificationStatus").value("APPROVED"))
                .andExpect(jsonPath("$.center.active").value(true))
                .andExpect(jsonPath("$.approvalIncomplete").value(false))
                .andExpect(jsonPath("$.verifiedBy").value(ADMIN));
        var writes = inOrder(centers, users);
        writes.verify(centers).save(center);
        writes.verify(users, times(2)).grantCenterStaff(OWNER);
        writes.verify(centers).save(center);
    }

    @Test
    void rejectionRequiresAReasonAndPreventsLaterApproval() throws Exception {
        RecyclingCenter center = pendingCenter();
        when(centers.findById("center-id")).thenReturn(Optional.of(center));
        when(centers.save(center)).thenReturn(center);

        mvc.perform(patch(CENTER + "/reject").with(user(ADMIN).roles("ADMIN")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\" \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch(CENTER + "/reject").with(user(ADMIN).roles("ADMIN")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"  Confirm authorization details.  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.center.verificationStatus").value("REJECTED"))
                .andExpect(jsonPath("$.center.verificationNotes").value("Confirm authorization details."));
        mvc.perform(patch(CENTER + "/approve").with(user(ADMIN).roles("ADMIN")).with(csrf()))
                .andExpect(status().isConflict());
        verify(users, never()).grantCenterStaff(OWNER);
    }

    @Test
    void incompleteApprovalCanBeRejectedWithAReason() throws Exception {
        RecyclingCenter center = pendingCenter();
        center.recordDecision(VerificationStatus.APPROVED, ADMIN, null);
        when(centers.findById("center-id")).thenReturn(Optional.of(center));
        when(centers.save(center)).thenReturn(center);

        mvc.perform(patch(CENTER + "/reject").with(user(ADMIN).roles("ADMIN")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Operator account deactivated.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.center.verificationStatus").value("REJECTED"))
                .andExpect(jsonPath("$.approvalIncomplete").value(false));
    }

    @Test
    void suspensionRemovesActiveStatusAndPreservesOperatorAccess() throws Exception {
        RecyclingCenter center = pendingCenter();
        center.recordDecision(VerificationStatus.APPROVED, ADMIN, null);
        center.activate();
        when(centers.findById("center-id")).thenReturn(Optional.of(center));
        when(centers.save(center)).thenReturn(center);

        mvc.perform(patch(CENTER + "/suspend").with(user(ADMIN).roles("ADMIN")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.center.verificationStatus").value("SUSPENDED"))
                .andExpect(jsonPath("$.center.active").value(false));
        assertThat(center.allowsOperatorAccess()).isTrue();
    }

    @Test
    void reactivatesASuspendedCenterWhenTheOperatorIsActive() throws Exception {
        RecyclingCenter center = pendingCenter();
        center.recordDecision(VerificationStatus.SUSPENDED, ADMIN, null);
        when(centers.findById("center-id")).thenReturn(Optional.of(center));
        when(centers.save(center)).thenReturn(center);

        mvc.perform(patch(CENTER + "/reactivate").with(user(ADMIN).roles("ADMIN")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.center.verificationStatus").value("APPROVED"))
                .andExpect(jsonPath("$.center.active").value(true));
        verify(users).grantCenterStaff(OWNER);
    }

    @Test
    void rejectsOverflowingPageNumbersOnAdminLists() throws Exception {
        mvc.perform(get("/api/admin/users").param("page", "200000000").with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/centers").param("page", "200000000").with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isBadRequest());
    }

    private static User account(String id, User.Role role) {
        return new User(id, "Test account", id + "@example.com", "stored-hash",
                "077 123 4567", "Vavuniya", "Vavuniya", role);
    }

    private static RecyclingCenter pendingCenter() {
        return new RecyclingCenter(OWNER, "Vavuniya Green Technology Center", "Tharan",
                "center@example.com", "024 123 4567", "Vavuniya", "Vavuniya", "Station Road",
                "Weekdays", "Collects used electronics.", Set.of(DeviceCategory.MOBILE_PHONES),
                Set.of(Service.RECYCLING), false, true, "Demo reference");
    }
}
