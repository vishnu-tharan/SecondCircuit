package com.secondcircuit;

import com.secondcircuit.controller.HealthController;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class HealthControllerTest {

    private final MongoTemplate mongoTemplate = mock(MongoTemplate.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new HealthController(mongoTemplate)).build();
    }

    @Test
    void reportsReadyAfterMongoDbResponds() throws Exception {
        Document ping = new Document("ping", 1);
        when(mongoTemplate.executeCommand(ping)).thenReturn(new Document("ok", 1.0));

        mvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.mongodb").value("UP"));

        verify(mongoTemplate).executeCommand(ping);
    }

    @Test
    void reportsUnavailableWithoutExposingMongoDbErrorDetails() throws Exception {
        when(mongoTemplate.executeCommand(new Document("ping", 1)))
                .thenThrow(new DataAccessResourceFailureException("Internal database error"));

        mvc.perform(get("/api/health"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("DOWN"))
                .andExpect(jsonPath("$.mongodb").value("DOWN"))
                .andExpect(jsonPath("$.message").doesNotExist());
    }
}
