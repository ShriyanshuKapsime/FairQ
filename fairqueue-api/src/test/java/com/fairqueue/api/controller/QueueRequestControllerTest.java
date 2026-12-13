package com.fairqueue.api.controller;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Path;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class QueueRequestControllerTest {

    @TempDir
    static Path tempDataRoot;

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("fairqueue.data-root", () -> tempDataRoot.toAbsolutePath().toString());
    }

    @Autowired
    private MockMvc mockMvc;

    @Test
    void emptyQueueReturnsEmptyRequestList() throws Exception {
        mockMvc.perform(get("/api/v1/queue/requests"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.capturedAt").isNotEmpty())
                .andExpect(jsonPath("$.requests", hasSize(0)));
    }

    @Test
    void registerRequestCreatesWaitingRequestAndSupportsRetrievalAndFiltering() throws Exception {
        String payload = """
                {
                  "requestId": "REQ-101",
                  "label": "Acute Cardiac Consult",
                  "serviceCategory": "Critical patient",
                  "requiredCapabilities": ["triage", "cardiac"],
                  "normalizedUrgency": 0.85
                }
                """;

        mockMvc.perform(post("/api/v1/queue/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.requestId").value("REQ-101"))
                .andExpect(jsonPath("$.label").value("Acute Cardiac Consult"))
                .andExpect(jsonPath("$.serviceCategory").value("Critical patient"))
                .andExpect(jsonPath("$.requiredCapabilities", containsInAnyOrder("TRIAGE", "CARDIAC")))
                .andExpect(jsonPath("$.normalizedUrgency").value(0.85))
                .andExpect(jsonPath("$.status").value("WAITING"))
                .andExpect(jsonPath("$.fairnessDebt").value(0))
                .andExpect(jsonPath("$.arrivalTimestamp").isNotEmpty());

        mockMvc.perform(get("/api/v1/queue/requests"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requests", hasSize(1)))
                .andExpect(jsonPath("$.requests[0].requestId").value("REQ-101"))
                .andExpect(jsonPath("$.requests[0].status").value("WAITING"));

        mockMvc.perform(get("/api/v1/queue/requests")
                        .param("status", "WAITING")
                        .param("q", "cardiac"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requests", hasSize(1)));

        mockMvc.perform(get("/api/v1/queue/requests")
                        .param("status", "COMPLETED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requests", hasSize(0)));
    }

    @Test
    void invalidRequestInputsReturnValidationErrorsWithoutMutatingQueue() throws Exception {
        String blankIdPayload = """
                {
                  "requestId": "   ",
                  "serviceCategory": "Regular consultation",
                  "normalizedUrgency": 0.45
                }
                """;

        mockMvc.perform(post("/api/v1/queue/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(blankIdPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        String badUrgencyPayload = """
                {
                  "requestId": "REQ-BAD-U",
                  "serviceCategory": "Emergency patient",
                  "normalizedUrgency": 1.50
                }
                """;

        mockMvc.perform(post("/api/v1/queue/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(badUrgencyPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/api/v1/queue/requests"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requests", hasSize(0)));
    }

    @Test
    void duplicateRequestIdReturnsConflictAndDoesNotDuplicate() throws Exception {
        String payload = """
                {
                  "requestId": "REQ-DUP-1",
                  "label": "Initial Submission",
                  "serviceCategory": "Regular consultation",
                  "rawCapabilities": "GENERAL",
                  "normalizedUrgency": 0.45
                }
                """;

        mockMvc.perform(post("/api/v1/queue/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/queue/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_ID"))
                .andExpect(jsonPath("$.message", containsString("Duplicate request ID")));

        mockMvc.perform(get("/api/v1/queue/requests"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requests", hasSize(1)));
    }
}
