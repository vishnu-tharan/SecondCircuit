package com.secondcircuit;

import com.secondcircuit.config.SecurityConfig;
import com.secondcircuit.controller.CenterController;
import com.secondcircuit.model.DeviceCategory;
import com.secondcircuit.model.RecyclingCenter;
import com.secondcircuit.model.User;
import com.secondcircuit.repository.RecyclingCenterRepository;
import com.secondcircuit.service.CenterService;
import com.secondcircuit.service.UserService;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CenterController.class)
@Import({SecurityConfig.class, CenterService.class})
class CenterServiceTest {

    private static final String OWNER = "first-operator";
    private static final String APPLICATION = """
            {"name":"Vavuniya Green Technology Center","contactPerson":"Tharan",
             "email":" Center@Example.com ","phone":"024 123 4567","district":"Vavuniya",
             "town":"Vavuniya","address":"Station Road, Vavuniya","openingHours":"Monday to Friday, 9 am to 5 pm",
             "description":"Collects used electronics for repair and recycling.","acceptedCategories":["MOBILE_PHONES","LAPTOPS_AND_TABLETS"],
             "services":["REPAIR","RECYCLING"],"pickupAvailable":false,"dropOffAvailable":true,
             "registrationReference":"Demo referral"}
            """;

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private UserService users;
    @MockitoBean
    private RecyclingCenterRepository centers;
    @MockitoBean
    private MongoTemplate mongo;

    @BeforeEach
    void mockIndexOperations() {
        when(mongo.indexOps(RecyclingCenter.class)).thenReturn(mock(IndexOperations.class));
    }

    @Test
    void publishesTheAllowedDeviceCategories() throws Exception {
        mvc.perform(get("/api/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(10))
                .andExpect(jsonPath("$[0].value").value("MOBILE_PHONES"));
    }

    @Test
    void savesApplicationAsPendingForTheSignedInOperator() throws Exception {
        when(centers.insert(any(RecyclingCenter.class))).thenAnswer(call -> call.getArgument(0));

        mvc.perform(application(APPLICATION).with(account(OWNER, User.Role.USER)).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.verificationStatus").value("PENDING"))
                .andExpect(jsonPath("$.submittedAt").isString())
                .andExpect(jsonPath("$.registrationReference").doesNotExist())
                .andExpect(jsonPath("$.ownerId").doesNotExist());

        var saved = ArgumentCaptor.forClass(RecyclingCenter.class);
        verify(centers).insert(saved.capture());
        assertThat(saved.getValue().getOwnerId()).isEqualTo(OWNER);
        assertThat(saved.getValue().getEmail()).isEqualTo("center@example.com");
        assertThat(saved.getValue().isActive()).isFalse();
        assertThat(saved.getValue().isPickupAvailable()).isFalse();
        assertThat(saved.getValue().isDropOffAvailable()).isTrue();
        assertThat(saved.getValue().getAcceptedCategories()).containsExactlyInAnyOrder(
                DeviceCategory.MOBILE_PHONES, DeviceCategory.LAPTOPS_AND_TABLETS);
        assertThat(saved.getValue().getServices()).contains(RecyclingCenter.Service.REPAIR);
    }

    @Test
    void rejectsInvalidContactInformationAndMissingCenterDetails() throws Exception {
        String invalid = APPLICATION.replace(" Center@Example.com ", "invalid-email")
                .replace("024 123 4567", "not a phone").replace("Station Road, Vavuniya", "");
        mvc.perform(application(invalid).with(account(OWNER, User.Role.USER)).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.email").exists())
                .andExpect(jsonPath("$.fields.phone").exists())
                .andExpect(jsonPath("$.fields.address").exists());
        verify(centers, never()).insert(any(RecyclingCenter.class));
    }

    @Test
    void rejectsInvalidCategoriesAndMissingService() throws Exception {
        var operator = account(OWNER, User.Role.USER);
        mvc.perform(application(APPLICATION.replace("MOBILE_PHONES", "INVALID_CATEGORY")).with(operator).with(csrf()))
                .andExpect(status().isBadRequest());
        mvc.perform(application(APPLICATION.replace("\"MOBILE_PHONES\"", "0")).with(operator).with(csrf()))
                .andExpect(status().isBadRequest());
        mvc.perform(application(APPLICATION.replace("\"REPAIR\",\"RECYCLING\"", "")).with(operator).with(csrf()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields.services").exists());
        verify(centers, never()).insert(any(RecyclingCenter.class));
    }

    @Test
    void requiresACollectionMethod() throws Exception {
        mvc.perform(application(APPLICATION.replace("\"dropOffAvailable\":true", "\"dropOffAvailable\":false"))
                .with(account(OWNER, User.Role.USER)).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Select pickup, drop-off, or both."));
    }

    @Test
    void preventsMultipleApplicationsPerAccount() throws Exception {
        when(centers.insert(any(RecyclingCenter.class))).thenThrow(new DuplicateKeyException("Duplicate owner"));
        mvc.perform(application(APPLICATION).with(account(OWNER, User.Role.USER)).with(csrf()))
                .andExpect(status().isConflict());
    }

    @Test
    void protectsAccessAndUsesOnlyTheAuthenticatedOwner() throws Exception {
        var existing = new RecyclingCenter(OWNER, "Vavuniya Green Technology Center", "Tharan",
                "center@example.com", "024 123 4567", "Vavuniya", "Vavuniya", "Station Road, Vavuniya", "Weekdays",
                "Collects used electronics.", Set.of(DeviceCategory.MOBILE_PHONES), Set.of(RecyclingCenter.Service.RECYCLING),
                false, true, "");
        when(centers.findByOwnerId(OWNER)).thenReturn(Optional.of(existing));

        mvc.perform(get("/api/centers/my-center")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/centers/my-center").with(account(OWNER, User.Role.USER)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.verificationStatus").value("PENDING"));
        mvc.perform(get("/api/centers/my-center").param("ownerId", OWNER).with(account("second-operator", User.Role.USER)))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsUnauthorizedApplicationsAndChanges() throws Exception {
        var operator = account(OWNER, User.Role.USER);
        mvc.perform(application(APPLICATION).with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(application(APPLICATION).with(operator)).andExpect(status().isForbidden());
        mvc.perform(application(APPLICATION).with(account("admin-user", User.Role.ADMIN)).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(application(APPLICATION.replace("{", "{\"verificationStatus\":\"APPROVED\","))
                .with(operator).with(csrf())).andExpect(status().isBadRequest());
        mvc.perform(put("/api/centers/my-center").with(operator).with(csrf()))
                .andExpect(status().isForbidden());
        verify(centers, never()).insert(any(RecyclingCenter.class));
    }

    private MockHttpServletRequestBuilder application(String body) {
        return post("/api/centers/apply").contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private RequestPostProcessor account(String id, User.Role role) {
        User operator = new User(id, "Operator", "operator@example.com", "stored-hash",
                "024 123 4567", "Vavuniya", "Vavuniya", role);
        when(users.findActiveAccount(id)).thenReturn(Optional.of(operator));
        when(users.effectiveRole(operator)).thenReturn(role);
        return user(id).roles(role.name());
    }
}
