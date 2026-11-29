package com.secondcircuit;

import com.jayway.jsonpath.JsonPath;
import com.secondcircuit.config.SecurityConfig;
import com.secondcircuit.controller.AuthController;
import com.secondcircuit.controller.UserController;
import com.secondcircuit.model.DeviceCategory;
import com.secondcircuit.model.RecyclingCenter;
import com.secondcircuit.model.User;
import com.secondcircuit.repository.RecyclingCenterRepository;
import com.secondcircuit.repository.UserRepository;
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
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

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

@WebMvcTest({AuthController.class, UserController.class})
@Import({SecurityConfig.class, UserService.class})
class AuthControllerTest {

    private static final String EMAIL = "vishnu@example.com";
    private static final String PASSWORD = "GoodTestPassword21";
    private static final String REGISTRATION = """
            {"name":"Vishnu","email":" Vishnu@Example.com ","phone":"077 123 4567",
             "district":"Vavuniya","town":"Vavuniya","password":"GoodTestPassword21",
             "confirmPassword":"GoodTestPassword21"}
            """;

    @Autowired
    private MockMvc mvc;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private UserService userService;
    @MockitoBean
    private UserRepository users;
    @MockitoBean
    private RecyclingCenterRepository centers;
    @MockitoBean
    private MongoTemplate mongo;

    @BeforeEach
    void mockIndexOperations() {
        when(mongo.indexOps(User.class)).thenReturn(mock(IndexOperations.class));
    }

    @Test
    void registersWithNormalizedEmailAndHashedPassword() throws Exception {
        when(users.insert(any(User.class))).thenAnswer(call -> call.getArgument(0));

        mvc.perform(registration(REGISTRATION).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(EMAIL))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).insert(saved.capture());
        assertThat(saved.getValue().getPasswordHash()).isNotEqualTo(PASSWORD);
        assertThat(passwordEncoder.matches(PASSWORD, saved.getValue().getPasswordHash())).isTrue();
    }

    @Test
    void rejectsInvalidEmailShortPasswordAndMismatchedConfirmation() throws Exception {
        String invalid = REGISTRATION.replace("Vishnu@Example.com", "bad-email")
                .replace(PASSWORD, "short");
        mvc.perform(registration(invalid).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.email").exists())
                .andExpect(jsonPath("$.fields.password").exists());
        mvc.perform(registration(REGISTRATION.replace("\"confirmPassword\":\"" + PASSWORD,
                "\"confirmPassword\":\"DifferentPassword")).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The passwords do not match."));
        verify(users, never()).insert(any(User.class));
    }

    @Test
    void rejectsRoleInPublicRegistration() throws Exception {
        String privileged = REGISTRATION.replace("{", "{\"role\":\"ADMIN\",");
        mvc.perform(registration(privileged).with(csrf())).andExpect(status().isBadRequest());
        verify(users, never()).insert(any(User.class));
    }

    @Test
    void returnsConflictForAnExistingEmail() throws Exception {
        when(users.insert(any(User.class))).thenThrow(new DuplicateKeyException("Email already exists"));
        mvc.perform(registration(REGISTRATION).with(csrf())).andExpect(status().isConflict());
    }

    @Test
    void protectsProfileAndRequiresCsrfForRegistrationAndLogin() throws Exception {
        mvc.perform(get("/api/users/profile")).andExpect(status().isUnauthorized());
        mvc.perform(registration(REGISTRATION)).andExpect(status().isForbidden());
        mvc.perform(login(PASSWORD)).andExpect(status().isForbidden());
    }

    @Test
    void rejectsIncorrectPassword() throws Exception {
        existingUser();
        mvc.perform(login("WrongTestPassword").with(csrf())).andExpect(status().isUnauthorized());
    }

    @Test
    void signsInWithTheCsrfEndpointAndInvalidatesSessionOnLogout() throws Exception {
        existingUser();
        var beforeLogin = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn();
        var anonymousSession = (MockHttpSession) beforeLogin.getRequest().getSession(false);
        String token = JsonPath.read(beforeLogin.getResponse().getContentAsString(), "$.token");

        var signedIn = mvc.perform(login(PASSWORD).session(anonymousSession).header("X-CSRF-TOKEN", token))
                .andExpect(status().isNoContent()).andReturn();
        var authenticatedSession = (MockHttpSession) signedIn.getRequest().getSession(false);
        mvc.perform(get("/api/auth/me").session(authenticatedSession))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(EMAIL));
        mvc.perform(get("/api/admin/users").session(authenticatedSession)).andExpect(status().isForbidden());
        mvc.perform(post("/logout").session(authenticatedSession).header("X-CSRF-TOKEN", token))
                .andExpect(status().isForbidden());

        var beforeLogout = mvc.perform(get("/api/auth/csrf").session(authenticatedSession))
                .andExpect(status().isOk()).andReturn();
        String newToken = JsonPath.read(beforeLogout.getResponse().getContentAsString(), "$.token");
        mvc.perform(post("/logout").session(authenticatedSession).header("X-CSRF-TOKEN", newToken))
                .andExpect(status().isNoContent());
        assertThat(authenticatedSession.isInvalid()).isTrue();
    }

    @Test
    void endsSessionsWhenTheAccountBecomesUnavailable() throws Exception {
        existingUser();
        var signedIn = mvc.perform(login(PASSWORD).with(csrf())).andExpect(status().isNoContent()).andReturn();
        var session = (MockHttpSession) signedIn.getRequest().getSession(false);
        when(users.findById("user-id")).thenReturn(Optional.empty());

        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isUnauthorized());
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void allowsCsrfFetchEvenWhenSessionAccountIsDeactivated() throws Exception {
        existingUser();
        var signedIn = mvc.perform(login(PASSWORD).with(csrf())).andExpect(status().isNoContent()).andReturn();
        var session = (MockHttpSession) signedIn.getRequest().getSession(false);
        when(users.findById("user-id")).thenReturn(Optional.empty());

        mvc.perform(get("/api/auth/csrf").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isString());
    }

    @Test
    void deactivatingCenterOperatorSuspendsTheirActiveCenter() {
        var center = new RecyclingCenter("operator-id", "Vavuniya Green Technology Center", "Tharan",
                "center@example.com", "024 123 4567", "Vavuniya", "Vavuniya", "Station Road", "Weekdays",
                "Collects used electronics.", Set.of(DeviceCategory.MOBILE_PHONES),
                Set.of(RecyclingCenter.Service.RECYCLING), false, true, "");
        center.recordDecision(RecyclingCenter.VerificationStatus.APPROVED, "admin-id", null);
        center.activate();
        var deactivated = new User("operator-id", "Tharan", "tharan@example.com", "stored-hash",
                "077 123 4567", "Vavuniya", "Vavuniya", User.Role.CENTER_STAFF);
        when(centers.findByOwnerId("operator-id")).thenReturn(Optional.of(center));
        when(centers.save(center)).thenReturn(center);
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class),
                org.mockito.ArgumentMatchers.eq(User.class))).thenReturn(deactivated);

        userService.changeAccountStatus("operator-id", "admin-id", false);

        assertThat(center.getVerificationStatus()).isEqualTo(RecyclingCenter.VerificationStatus.SUSPENDED);
        assertThat(center.isActive()).isFalse();
        verify(centers).save(center);
    }

    @Test
    void changesPasswordWhenCurrentPasswordMatchesAndRejectsWrongCurrentPassword() throws Exception {
        existingUser();
        when(mongo.updateFirst(any(Query.class), any(Update.class), org.mockito.ArgumentMatchers.eq(User.class)))
                .thenReturn(com.mongodb.client.result.UpdateResult.acknowledged(1L, 1L, null));

        String wrongCurrent = """
                {"currentPassword":"WrongPassword21","newPassword":"UpdatedPassword21","confirmPassword":"UpdatedPassword21"}
                """;
        mvc.perform(put("/api/users/password").contentType(MediaType.APPLICATION_JSON).content(wrongCurrent)
                        .with(user("user-id").roles("USER")).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The current password is incorrect."));

        String valid = """
                {"currentPassword":"GoodTestPassword21","newPassword":"UpdatedPassword21","confirmPassword":"UpdatedPassword21"}
                """;
        mvc.perform(put("/api/users/password").contentType(MediaType.APPLICATION_JSON).content(valid)
                        .with(user("user-id").roles("USER")).with(csrf()))
                .andExpect(status().isNoContent());
        verify(mongo).updateFirst(any(Query.class), any(Update.class), org.mockito.ArgumentMatchers.eq(User.class));
    }

    @Test
    void limitsRepeatedLoginAttemptsFromOneAddress() throws Exception {
        for (int index = 0; index < 30; index++) {
            mvc.perform(post("/login").with(csrf()).with(request -> {
                request.setRemoteAddr("192.0.2.10");
                return request;
            })).andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/login").with(csrf()).with(request -> {
            request.setRemoteAddr("192.0.2.10");
            return request;
        })).andExpect(status().isTooManyRequests());
    }

    private MockHttpServletRequestBuilder registration(String body) {
        return post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private MockHttpServletRequestBuilder login(String password) {
        return post("/login").param("email", "Vishnu@Example.com").param("password", password);
    }

    private void existingUser() {
        User user = new User("user-id", "Vishnu", EMAIL, passwordEncoder.encode(PASSWORD),
                "077 123 4567", "Vavuniya", "Vavuniya", User.Role.USER);
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
    }
}
