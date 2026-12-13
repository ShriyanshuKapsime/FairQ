package com.fairqueue.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.file.Path;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class FairQueueApiIntegrationTest {

    @TempDir
    static Path tempDataRoot;

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("fairqueue.data-root", () -> tempDataRoot.toAbsolutePath().toString());
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void healthAndApplicationLifecycleEndpointsWork() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/api/v1/application/configuration"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schedulingPolicies.length()").value(5))
                .andExpect(jsonPath("$.resourceStrategies.length()").value(3))
                .andExpect(jsonPath("$.domains.length()").value(4));

        mockMvc.perform(post("/api/v1/application/reset"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.snapshot.requests.length()").value(0));

        mockMvc.perform(post("/api/v1/application/sample"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.snapshot.requests.length()").value(greaterThanOrEqualTo(1)));
    }

    @Test
    void queueResourceAllocationAndTimelineFlowWorksWithIdempotency() throws Exception {
        mockMvc.perform(post("/api/v1/application/reset"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/resources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "resourceId": "RES-TEST-1",
                                  "displayName": "Test Counter 1",
                                  "capabilities": ["GENERAL", "TRIAGE"]
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.resourceId").value("RES-TEST-1"));

        mockMvc.perform(post("/api/v1/queue/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "requestId": "REQ-TEST-1",
                                  "serviceCategory": "TRIAGE",
                                  "label": "Test Patient",
                                  "requiredCapabilities": ["TRIAGE"],
                                  "normalizedUrgency": 0.85
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("WAITING"));

        // Allocate next with Idempotency-Key
        MvcResult firstAlloc = mockMvc.perform(post("/api/v1/allocations/next")
                        .header("Idempotency-Key", "idem-key-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allocated").value(true))
                .andExpect(jsonPath("$.decisionRecord.selectedRequestId").value("REQ-TEST-1"))
                .andReturn();

        MvcResult secondAlloc = mockMvc.perform(post("/api/v1/allocations/next")
                        .header("Idempotency-Key", "idem-key-1"))
                .andExpect(status().isOk())
                .andReturn();

        assertEquals(firstAlloc.getResponse().getContentAsString(), secondAlloc.getResponse().getContentAsString());

        // Start & Complete lifecycle
        mockMvc.perform(post("/api/v1/queue/requests/REQ-TEST-1/start"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SERVING"));

        mockMvc.perform(post("/api/v1/queue/requests/REQ-TEST-1/complete"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        // Resource status BUSY must be rejected with 409 Conflict
        mockMvc.perform(put("/api/v1/resources/RES-TEST-1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "BUSY" }
                                """))
                .andExpect(status().isConflict());

        // Timeline & History
        mockMvc.perform(get("/api/v1/allocations/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.decisions.length()").value(1));

        mockMvc.perform(get("/api/v1/timeline/events").param("requestId", "REQ-TEST-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.events.length()").value(greaterThanOrEqualTo(3)));
    }

    @Test
    void ahpDomainSimulationAndConceptsEndpointsWork() throws Exception {
        mockMvc.perform(post("/api/v1/ahp/calculate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "urgencyVsAging": 3.0,
                                  "urgencyVsFairnessDebt": 5.0,
                                  "agingVsFairnessDebt": 2.0,
                                  "method": "PRINCIPAL_EIGENVECTOR"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.consistencyReport.consistencyRatio").isNumber())
                .andExpect(jsonPath("$.weightSum").value(1.0));

        mockMvc.perform(get("/api/v1/domains"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.domains.length()").value(4));

        mockMvc.perform(post("/api/v1/simulations/compare")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "workloadId": "contention-stress",
                                  "policyIds": ["FCFS", "STATIC_PRIORITY", "FAIRQUEUE_AFAS"],
                                  "includeActiveAfas": false
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results.length()").value(3));

        mockMvc.perform(get("/api/v1/concepts/topics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.topics.length()").value(13));

        mockMvc.perform(get("/api/v1/concepts/source")
                        .param("componentId", "cc-allocate-next")
                        .param("index", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.excerpt", containsString("allocateNext")));

        mockMvc.perform(post("/api/v1/concepts/sandbox/afas")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "u": 0.8, "a": 0.4, "f": 0.2, "wU": 0.5, "wA": 0.3, "wF": 0.2 }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.score").value(0.56));
    }

    @Test
    void asyncExperimentAndExportsWork() throws Exception {
        MvcResult submitRes = mockMvc.perform(post("/api/v1/experiments/jobs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "experimentName": "API Integration Test Exp",
                                  "domainId": "healthcare",
                                  "scenarioSource": "DOMAIN_SAMPLE",
                                  "policyIds": ["FCFS", "FAIRQUEUE_AFAS"],
                                  "resourceSelectionPolicyId": "CAPABILITY_SPECIFICITY",
                                  "weightProfileId": "preset-balanced",
                                  "agingSaturationSeconds": 300,
                                  "maxDebt": 5,
                                  "mode": "DETERMINISTIC",
                                  "repetitions": 1,
                                  "randomSeed": 42,
                                  "urgentThreshold": 0.75,
                                  "starvationThresholdSeconds": 300,
                                  "arrivalVariationRatio": 0.0,
                                  "durationVariationRatio": 0.0
                                }
                                """))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.jobId", notNullValue()))
                .andReturn();

        String jobId = objectMapper.readTree(submitRes.getResponse().getContentAsString()).get("jobId").asText();

        String status = "SUBMITTED";
        for (int i = 0; i < 40; i++) {
            MvcResult poll = mockMvc.perform(get("/api/v1/jobs/{jobId}", jobId))
                    .andExpect(status().isOk())
                    .andReturn();
            JsonNode node = objectMapper.readTree(poll.getResponse().getContentAsString());
            status = node.get("status").asText();
            if ("COMPLETED".equals(status) || "FAILED".equals(status)) {
                break;
            }
            Thread.sleep(50);
        }
        assertEquals("COMPLETED", status);

        // Save experiment from job
        MvcResult saved = mockMvc.perform(post("/api/v1/experiments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jobId\":\"" + jobId + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String expId = objectMapper.readTree(saved.getResponse().getContentAsString()).get("experimentId").asText();

        // Export CSV & PDF
        mockMvc.perform(get("/api/v1/experiments/{id}/export/csv", expId))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString(".csv")))
                .andExpect(content().contentTypeCompatibleWith("text/csv"));

        MvcResult pdfRes = mockMvc.perform(get("/api/v1/experiments/{id}/export/pdf", expId))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString(".pdf")))
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn();
        assertTrue(pdfRes.getResponse().getContentAsByteArray().length > 100);

        mockMvc.perform(delete("/api/v1/experiments/{id}", expId))
                .andExpect(status().isOk());
    }
}
