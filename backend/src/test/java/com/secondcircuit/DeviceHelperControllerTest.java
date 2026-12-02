package com.secondcircuit;

import com.secondcircuit.config.SecurityConfig;
import com.secondcircuit.controller.DeviceHelperController;
import com.secondcircuit.model.CollectionRequest;
import com.secondcircuit.model.DeviceCategory;
import com.secondcircuit.model.User;
import com.secondcircuit.service.DeviceHelperService;
import com.secondcircuit.service.UserService;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DeviceHelperController.class)
@Import({SecurityConfig.class, DeviceHelperService.class})
class DeviceHelperControllerTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JsonMapper json;
    @MockitoBean
    private UserService users;

    @Test
    void enforcesUserRoleCsrfAndInputValidation() throws Exception {
        var regularUser = account("user-1", User.Role.USER);
        var adminUser = account("admin-1", User.Role.ADMIN);

        mvc.perform(post("/api/ai/device-helper").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"old HP laptop\"}").with(csrf()))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/ai/device-helper").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"old HP laptop\"}").with(regularUser))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/ai/device-helper").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"old HP laptop\"}").with(adminUser).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/ai/device-helper").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"   \"}").with(regularUser).with(csrf()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void suggestsLaptopWithBatterySafetyWarningAndMultipleCrackedPhones() throws Exception {
        var regularUser = account("user-1", User.Role.USER);

        mvc.perform(post("/api/ai/device-helper").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"old HP laptop with a swollen battery\"}")
                        .with(regularUser).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.category").value("LAPTOPS_AND_TABLETS"))
                .andExpect(jsonPath("$.brand").value("HP"))
                .andExpect(jsonPath("$.condition").value("DAMAGED"))
                .andExpect(jsonPath("$.quantity").value(1))
                .andExpect(jsonPath("$.estimatedWeightKg").value(1.8))
                .andExpect(jsonPath("$.safetyNotes").isString())
                .andExpect(jsonPath("$.tip").isString())
                .andExpect(jsonPath("$.source").value("FALLBACK"));

        mvc.perform(post("/api/ai/device-helper").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"two cracked Redmi phones\"}")
                        .with(regularUser).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.category").value("MOBILE_PHONES"))
                .andExpect(jsonPath("$.brand").value("Redmi"))
                .andExpect(jsonPath("$.condition").value("DAMAGED"))
                .andExpect(jsonPath("$.quantity").value(2))
                .andExpect(jsonPath("$.estimatedWeightKg").value(0.4))
                .andExpect(jsonPath("$.safetyNotes").isString());
    }

    @Test
    @SuppressWarnings("unchecked")
    void parsesGeminiJsonResponseAndFallsBackWhenApiFails() throws Exception {
        HttpClient client = mock(HttpClient.class);
        HttpResponse<String> okResponse = mock(HttpResponse.class);
        when(okResponse.statusCode()).thenReturn(200);
        when(okResponse.body()).thenReturn("""
                {
                  "candidates": [{
                    "content": {
                      "parts": [
                        {"thought": true, "text": "thinking..."},
                        {"text": "{\\"name\\":\\"HP Pavilion Laptop\\",\\"category\\":\\"LAPTOPS_AND_TABLETS\\",\\"brand\\":\\"HP\\",\\"model\\":\\"Pavilion\\",\\"condition\\":\\"DAMAGED\\",\\"quantity\\":1,\\"estimatedWeightKg\\":2.1,\\"safetyNotes\\":\\"Swollen battery: do not charge or puncture.\\",\\"tip\\":\\"Ask the center about safe battery removal and repair.\\"}"}
                      ]
                    }
                  }]
                }
                """);
        when(client.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(okResponse);

        var service = createService(client, "test-api-key");
        var aiResult = service.suggest("old HP Pavilion laptop with swollen battery");
        assertThat(aiResult.source()).isEqualTo("AI");
        assertThat(aiResult.name()).isEqualTo("HP Pavilion Laptop");
        assertThat(aiResult.category()).isEqualTo(DeviceCategory.LAPTOPS_AND_TABLETS);
        assertThat(aiResult.brand()).isEqualTo("HP");
        assertThat(aiResult.model()).isEqualTo("Pavilion");
        assertThat(aiResult.condition()).isEqualTo(CollectionRequest.Condition.DAMAGED);
        assertThat(aiResult.estimatedWeightKg()).isEqualByComparingTo("2.1");
        assertThat(aiResult.safetyNotes()).contains("Swollen battery");

        HttpResponse<String> errorResponse = mock(HttpResponse.class);
        when(errorResponse.statusCode()).thenReturn(429);
        when(client.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(errorResponse);

        var fallbackResult = service.suggest("broken Dell monitor");
        assertThat(fallbackResult.source()).isEqualTo("FALLBACK");
        assertThat(fallbackResult.category()).isEqualTo(DeviceCategory.MONITORS);
        assertThat(fallbackResult.brand()).isEqualTo("Dell");
    }

    private DeviceHelperService createService(HttpClient client, String apiKey) throws Exception {
        var constructor = DeviceHelperService.class.getDeclaredConstructor(
                JsonMapper.class, HttpClient.class, String.class, String.class);
        constructor.setAccessible(true);
        return constructor.newInstance(json, client, apiKey, "gemini-flash-latest");
    }

    private RequestPostProcessor account(String id, User.Role role) {
        User account = new User(id, "Vishnu", "vishnu@example.com", "test-hash",
                "077 123 4567", "Jaffna", "Nallur", role);
        when(users.findActiveAccount(id)).thenReturn(Optional.of(account));
        when(users.effectiveRole(account)).thenReturn(role);
        return user(id).roles(role.name());
    }
}
