# FairQueue REST API Contract (`/api/v1`)

**Version:** `v1`  
**Base URL:** `/api/v1` (Dev backend: `http://localhost:8080/api/v1`; Vite dev proxy forwards `/api/**` to `http://localhost:8080`)  
**Content-Type:** `application/json; charset=utf-8` (except CSV `text/csv` and PDF `application/pdf` export endpoints)  
**Source of Truth:** All scheduling scores, AHP math, fairness debt, domain urgency mappings, simulations, Pareto dominance, and JSON persistence execute exclusively in Java (`fairqueue-core`, `fairqueue-simulation`, `fairqueue-application`).

---

## 1. Standard Response & Error Envelopes

### Success Responses
All JSON endpoints return strongly-typed DTOs directly (or a `{ "items": [...], ... }` wrapper for collections with metadata).

### Error Envelope (`ApiError`)
Returned for all `4xx` / `5xx` errors without leaking internal stack traces:
```json
{
  "timestamp": "2026-12-07T12:30:00Z",
  "status": 400,
  "error": "INVALID_REQUEST",
  "code": "INVALID_REQUEST",
  "message": "Duplicate request ID: 'REQ-001'",
  "path": "/api/v1/queue/requests",
  "details": []
}
```

### HTTP Status Mapping
- `200 OK`: Query or synchronous command succeeded.
- `201 Created`: Resource/request/profile/scenario/experiment/sweep created.
- `202 Accepted`: Asynchronous experiment or parameter sweep job submitted.
- `400 Bad Request`: Validation error, `InvalidRequestException`, `InvalidProfileException`, `InvalidSweepConfigurationException`, `IllegalArgumentException`.
- `404 Not Found`: Unknown request/resource/domain/profile/scenario/experiment/sweep/job ID.
- `409 Conflict`: `InvalidStateTransitionException`, `ResourceUnavailableException`, duplicate ID, or built-in preset mutation (`BUILTIN_PRESET` rename/delete).
- `500 Internal Server Error`: Unexpected persistence/server failure (sanitized message).

---

## 2. Endpoints by Capability

### A. Application Status & Control
- **`GET /api/v1/health`** -> `200 OK`
  - Returns `{ "status": "UP", "service": "fairqueue-api", "javaVersion": "24.0.1", "timestamp": "..." }`.
- **`GET /api/v1/application/status`** -> `200 OK`
  - Returns complete operational overview:
    - `activeDomain` (summary: `domainId`, `domainName`, `illustrativeDefault`)
    - `activePolicy` (`id`, `name`)
    - `activeResourceStrategy` (`id`, `name`)
    - `activeWeightProfile` (`profileId`, `label`, `urgencyWeight`, `agingWeight`, `fairnessDebtWeight`, `illustrativeDefault`)
    - `agingSaturationSeconds`, `maxDebt`, `debtIncrementStep`
    - `snapshot` (`capturedAt`, `engineStartedAt`, `requests[]` with live `waitingSeconds` and `agingPreview`, `resources[]`, `decisionCount`, `timelineEventCount`)
    - `metrics` (`OperationalMetrics` DTO: counts, `averageWaitingSeconds`, `maxWaitingSeconds`, `resourceUtilizationRatio`, `availableCapacityUtilizationRatio`)
    - `suggestedNextRequestId`, `suggestedNextResourceId`
    - `recoveryWarnings[]`, `activityLog[]`
- **`GET /api/v1/application/configuration`** -> `200 OK`
  - Returns available `schedulingPolicies[]`, `resourceStrategies[]`, `domains[]` (summaries), `activeProfile`, `appSettings`, `recoveryWarnings[]`.
- **`PUT /api/v1/application/policies`** -> `200 OK`
  - Request: `{ "schedulingPolicyId": "FAIRQUEUE_AFAS", "resourceSelectionPolicyId": "CAPABILITY_SPECIFICITY" }` (either or both fields optional).
  - Returns updated `ApplicationStatusDto`.
- **`POST /api/v1/application/sample`** -> `200 OK`
  - Loads active domain's illustrative sample (or generic illustrative sample) via `FairQueueApplicationService.loadIllustrativeSample()`. Returns `ApplicationStatusDto`.
- **`POST /api/v1/application/reset`** -> `200 OK`
  - Resets live `QueueEngine` requests, resources, decisions, and timeline (`resetSession()`). Returns `ApplicationStatusDto`.

---

### B. Queue Management
- **`GET /api/v1/queue/requests?status=ALL&q=`** -> `200 OK`
  - Returns `{ "capturedAt": "...", "requests": [ QueueRequestDto ] }`, each containing `requestId`, `label`, `serviceCategory`, `requiredCapabilities[]`, `normalizedUrgency`, `status`, `arrivalTimestamp`, `assignedTimestamp`, `serviceStartTimestamp`, `terminalTimestamp`, `assignedResourceId`, `fairnessDebt`, `waitingSeconds`, `agingPreview`.
- **`POST /api/v1/queue/requests`** -> `201 Created`
  - Request: `{ "requestId": "REQ-001", "label": "...", "serviceCategory": "...", "requiredCapabilities": ["GENERAL"], "normalizedUrgency": 0.50 }` (`rawCapabilities` comma-string also accepted if `requiredCapabilities` omitted).
  - Returns created `QueueRequestDto`.
- **`GET /api/v1/queue/requests/{id}`** -> `200 OK` (`404` if missing).
- **`POST /api/v1/queue/requests/{id}/start`** -> `200 OK` (`ASSIGNED -> SERVING`, clears debt).
- **`POST /api/v1/queue/requests/{id}/complete`** -> `200 OK` (`SERVING -> COMPLETED`, releases resource).
- **`POST /api/v1/queue/requests/{id}/cancel`** -> `200 OK` (`WAITING|ASSIGNED|SERVING -> CANCELLED`).
- **`POST /api/v1/queue/requests/{id}/expire`** -> `200 OK` (`WAITING -> EXPIRED`).

---

### C. Resource Management
- **`GET /api/v1/resources`** -> `200 OK`
  - Returns `{ "resources": [ ServiceResourceDto ] }` (`resourceId`, `displayName`, `capabilities[]`, `status`, `currentRequestId`, `completedCount`, `totalBusyMillis`).
- **`GET /api/v1/resources/availability`** -> `200 OK`
  - Returns `{ "total": N, "available": A, "busy": B, "offline": O, "availableResourceIds": [...] }`.
- **`POST /api/v1/resources`** -> `201 Created`
  - Request: `{ "resourceId": "RES-01", "displayName": "Counter 1", "capabilities": ["GENERAL"] }`.
- **`GET /api/v1/resources/{id}`** -> `200 OK`.
- **`PUT /api/v1/resources/{id}/status`** -> `200 OK`
  - Request: `{ "status": "AVAILABLE" | "OFFLINE" }` (rejects `BUSY` with `409 Conflict`).

---

### D. Allocation & Audit Explorer
- **`POST /api/v1/allocations/next`** -> `200 OK`
  - Optional header: `Idempotency-Key` (deduplicates accidental rapid double-submits within short window).
  - Returns `AllocationResultDto`: `outcome` (`ALLOCATED`, `NO_WAITING_REQUESTS`, `NO_COMPATIBLE_RESOURCE`), `allocated`, `timestamp`, `explanation`, `waitingRequestCount`, `availableResourceCount`, `busyResourceCount`, `offlineResourceCount`, `ineligibleWaitingRequestIds[]`, `decisionRecord` (`AllocationDecisionRecordDto` or `null`).
- **`GET /api/v1/allocations/history`** -> `200 OK`
  - Returns `{ "decisions": [ AllocationDecisionRecordDto ] }` (newest first or chronological with `opportunityNumber`):
    - `opportunityNumber`, `timestamp`, `schedulingPolicyName`, `resourceSelectionPolicyName`, `selectedRequestId`, `selectedResourceId`, `eligibleRequestIds[]`, `ineligibleRequestIds[]`, `availableResourceIds[]`, `compatibleResourceIds[]`, `bypassedEligibleRequestIds[]`, `bypassedDebtUpdates[]` (`requestId`, `debtBefore`, `debtAfter`), `ineligibleReasons{}` (map), `candidateBreakdowns[]` (`requestId`, `rank`, `urgencyValue`, `agingValue`, `fairnessDebtValue`, `urgencyWeight`, `agingWeight`, `fairnessWeight`, `finalScore`, `rawDebtAtDecision`, `selected`, `compatibleResourceIds[]`), `reason`.
- **`GET /api/v1/allocations/{opportunityNumber}`** -> `200 OK` (`404` if not found).

---

### E. Fairness Timeline
- **`GET /api/v1/timeline/events?requestId=`** -> `200 OK`
  - Returns `{ "events": [ QueueTimelineEventDto ] }` (`sequenceNumber`, `timestamp`, `requestId`, `eventType`, `resourceId`, `debtBefore`, `debtAfter`, `opportunityNumber`, `explanation`).

---

### F. Domains & Persistent Configuration
- **`GET /api/v1/domains`** -> `200 OK`
  - Lists all 4 built-in domains (`healthcare`, `banking`, `education`, `government`) with summaries + whether each has a persisted `DomainConfigRecord` override.
- **`GET /api/v1/domains/active`** -> `200 OK`
  - Returns active domain ID, profile, and effective `QueueProfile`.
- **`POST /api/v1/domains/activate`** -> `200 OK`
  - Request: `{ "domainId": "healthcare", "loadSampleScenario": true }`.
  - Calls `switchDomain` (resets engine cleanly). Returns updated `ApplicationStatusDto`.
- **`GET /api/v1/domains/{id}/profile`** -> `200 OK`
  - Returns full `DomainProfileDetailDto`: metadata, `disclaimerNote`, `requestCategories[]`, `urgencyCategoryScores{}`, `defaultResources[]`, `illustrativeSampleRequests[]` (with evaluated `DomainUrgencyResult`), built-in `QueueProfile`, effective `QueueProfile`, and any persisted `DomainConfigRecord` override.
- **`PUT /api/v1/domains/{id}/configuration`** -> `200 OK`
  - Request: `{ "agingSaturationSeconds": 480, "maxDebt": 6, "debtIncrementStep": 1, "defaultSchedulingPolicyId": "...", "defaultResourcePolicyId": "...", "weightProfileId": "..." }`.
  - Persists `DomainConfigRecord` and updates engine if active.
- **`DELETE /api/v1/domains/{id}/configuration`** -> `200 OK`
  - Deletes persisted override (`resetDomainConfiguration`) and restores built-in defaults.

---

### G. AHP Policy Studio & Weight Profiles
- **`POST /api/v1/ahp/calculate`** -> `200 OK`
  - Request: `{ "urgencyVsAging": 3.0, "urgencyVsFairnessDebt": 5.0, "agingVsFairnessDebt": 2.0, "method": "PRINCIPAL_EIGENVECTOR" | "NORMALIZED_COLUMN_AVERAGE" }`.
  - Computes weights + reciprocal `matrix[3][3]` + `ConsistencyReport` (`lambdaMax`, `consistencyIndex`, `randomIndex`, `consistencyRatio`, `warningThreshold`, `warningTriggered`, `message`) in Java.
- **`GET /api/v1/weights/profiles`** -> `200 OK`
  - Returns all `StoredWeightProfileDto`s (`BUILTIN_PRESET`, `AHP_GENERATED`, `USER_CUSTOM`).
- **`POST /api/v1/weights/profiles/ahp`** -> `201 Created`
  - Request: `{ "label": "...", "urgencyVsAging": 3.0, "urgencyVsFairnessDebt": 5.0, "agingVsFairnessDebt": 2.0, "method": "...", "acknowledgeInconsistency": false }`.
  - Rejects `CR >= 0.10` with `400` unless `acknowledgeInconsistency == true`.
- **`POST /api/v1/weights/profiles/custom`** -> `201 Created`
  - Request: `{ "label": "...", "urgencyWeight": 0.5, "agingWeight": 0.3, "fairnessDebtWeight": 0.2 }`.
  - Validates sum `== 1.0` via `WeightProfile.of(...)`.
- **`POST /api/v1/weights/profiles/{id}/duplicate`** -> `201 Created` (`{ "label": "..." }`).
- **`PUT /api/v1/weights/profiles/{id}/rename`** -> `200 OK` (`{ "label": "..." }`, `409` on `BUILTIN_PRESET`).
- **`DELETE /api/v1/weights/profiles/{id}`** -> `200 OK` (`409` on `BUILTIN_PRESET`).
- **`POST /api/v1/weights/profiles/{id}/apply`** -> `200 OK` (`{ "activateAfasPolicy": true }`) or **`POST /api/v1/weights/apply-ahp`** (applies computed AHP weights directly after checking `acknowledgeInconsistency`).

---

### H. Policy Comparison & Simulations
- **`GET /api/v1/simulations/workloads`** -> `200 OK`
  - Lists built-in workloads (`contention-stress`, plus `healthcare`, `banking`, `education`, `government` illustrative workloads).
- **`POST /api/v1/simulations/compare`** -> `200 OK`
  - Request: `{ "workloadId": "contention-stress", "policyIds": ["FCFS", "STATIC_PRIORITY", "AGING_ONLY", "AGING_DEBT", "FAIRQUEUE_AFAS"], "includeActiveAfas": true, "extraWeightProfileId": "..." }`.
  - Executes `WorkloadComparisonRunner.comparePolicies` on identical workloads and returns `{ "workload": ..., "results": [ PolicyComparisonMetricsDto ] }`.

---

### I. Scenario Builder
- **`GET /api/v1/scenarios`** -> `200 OK` (lists all saved `CustomScenario`s).
- **`GET /api/v1/scenarios/sample/{domainId}`** -> `200 OK` (returns `CustomScenario.fromDomainSample(...)` draft).
- **`POST /api/v1/scenarios/urgency-preview`** -> `200 OK` (`{ "domainId": "...", "priorityTier": "..." }` -> `DomainUrgencyResult`).
- **`POST /api/v1/scenarios/validate`** -> `200 OK` (runs `ScenarioValidator.validate(...)` and returns `{ "valid": true|false, "errors": [...], "evaluatedRequestUrgencies": {...} }`).
- **`POST /api/v1/scenarios`** -> `201 Created` (validates and persists `CustomScenario`).
- **`PUT /api/v1/scenarios/{id}`** -> `200 OK` (updates/renames validated scenario).
- **`POST /api/v1/scenarios/{id}/duplicate`** -> `201 Created`.
- **`DELETE /api/v1/scenarios/{id}`** -> `200 OK`.

---

### J. Experiment Lab & Experiment Reports
- **`POST /api/v1/experiments/jobs`** -> `202 Accepted`
  - Request: `ExperimentRunRequest` (`experimentName`, `domainId`, `scenarioSource`: `"DOMAIN_SAMPLE"` | `"CUSTOM"`, `scenarioId`, `policyIds[]`, `resourceSelectionPolicyId`, `weightProfileId`, `agingSaturationSeconds`, `maxDebt`, `mode`, `repetitions`, `randomSeed`, `urgentThreshold`, `starvationThresholdSeconds`, `arrivalVariationRatio`, `durationVariationRatio`).
  - Returns `{ "jobId": "...", "status": "SUBMITTED" }`.
- **`GET /api/v1/experiments`** -> `200 OK` (saved `ExperimentReport` summaries/full list).
- **`GET /api/v1/experiments/{id}`** -> `200 OK` (full `ExperimentReportDto`).
- **`POST /api/v1/experiments`** -> `201 Created` (persists a completed `ExperimentReport`, e.g., by `jobId` or report payload, matching manual "Save Result" workflow).
- **`DELETE /api/v1/experiments/{id}`** -> `200 OK`.
- **`GET /api/v1/experiments/{id}/export/csv`** -> `200 OK` (`text/csv`, `CsvReportExporter`).
- **`GET /api/v1/experiments/{id}/export/pdf`** -> `200 OK` (`application/pdf`, `PdfReportExporter`).
- **`POST /api/v1/experiments/export/csv`** & **`POST /api/v1/experiments/export/pdf`** -> `200 OK` (exports an unsaved/transient `ExperimentReport` from job cache or combination drill-down).

---

### K. Advanced Research Lab & Background Jobs
- **`GET /api/v1/jobs/{jobId}`** -> `200 OK`
  - Returns `{ "jobId": "...", "kind": "EXPERIMENT" | "RESEARCH_SWEEP", "status": "SUBMITTED" | "RUNNING" | "COMPLETED" | "CANCELLED" | "FAILED", "fractionComplete": 0.0..1.0, "statusMessage": "...", "errorMessage": null, "result": <ExperimentReportDto | ParameterSweepReportDto | partialParameterSweepReportDto> }`.
- **`POST /api/v1/jobs/{jobId}/cancel`** -> `200 OK` (sets `AtomicBoolean` cancellation flag).
- **`POST /api/v1/research/sweeps/validate`** -> `200 OK`
  - Validates `ParameterSweepConfig` via `ParameterSweepValidator.validateAndExpand(...)` and returns `SweepValidationResultDto` (`valid`, `errors[]`, `warnings[]`, `combinations[]`, `totalPolicyExecutions`).
- **`POST /api/v1/research/sweeps/jobs`** -> `202 Accepted`
  - Submits async `ParameterSweepRunner` job (`includeThroughputInPareto` flag included). Returns `{ "jobId": "...", "status": "SUBMITTED" }`.
- **`POST /api/v1/research/sweeps/heatmap`** -> `200 OK`
  - Request: `{ "sweepId": "...", "jobId": "...", "policyId": "...", "metric": "AVG_WAIT" | "P95_WAIT" | "MAX_WAIT" | "JAINS_INDEX" | "STARVATION" | "THROUGHPUT" | "UTILIZATION" }`.
  - Invokes `HeatmapMatrixData.build(...)` in Java and returns exact `HeatmapMatrixData` (`title`, `xAxisLabel`, `yAxisLabel`, `xLabels[]`, `yLabels[]`, `values[][]`, `combinationIndices[][]`, `minVal`, `maxVal`, `higherIsBetter`).
- **`GET /api/v1/research/sweeps`** -> `200 OK` (saved `ParameterSweepReport`s).
- **`GET /api/v1/research/sweeps/{id}`** -> `200 OK`.
- **`POST /api/v1/research/sweeps`** -> `201 Created` (saves completed/partial sweep by `jobId` or payload).
- **`DELETE /api/v1/research/sweeps/{id}`** -> `200 OK`.
- **`GET /api/v1/research/sweeps/{id}/export/csv`** & **`.../export/pdf`** -> `200 OK` (`ResearchCsvExporter`, `ResearchPdfExporter`).
- **`POST /api/v1/research/sweeps/export/csv`** & **`.../export/pdf`** -> `200 OK` (for unsaved/partial job results by `jobId`).

---

### L. Concept Explorer & Java Concept Companion
- **`GET /api/v1/concepts/topics?q=`** -> `200 OK` (13 `ConceptTopic`s from `ConceptCatalog`).
- **`GET /api/v1/concepts/syllabus`** -> `200 OK` (5 `SyllabusModule`s + `WebComponentDescriptor`s from `WebComponentRegistry`).
- **`GET /api/v1/concepts/components?workspace=`** -> `200 OK` (mapped interactive UI descriptors with `webTargetId`, `legacyFxId`, `workspaceName`, `displayTitle`, `whatItDoes`, `executionFlowSteps[]`, `involvedClasses[]`, `javaConcepts[]`, `sourceReferences[]`, `relatedConceptTopicId`, `quiz`).
- **`GET /api/v1/concepts/source?componentId=...&index=0`** -> `200 OK`
  - Safely resolves `SourceReference` from the component registry (never accepts raw arbitrary filesystem paths) and returns `{ "title": "...", "sourceRelativePath": "...", "anchorSignature": "...", "excerpt": "..." }` via `SourceExcerptReader`.
- **`POST /api/v1/concepts/sandbox/afas`** -> `200 OK`
  - Request: `{ "u": 0.8, "a": 0.4, "f": 0.2, "wU": 0.5, "wA": 0.3, "wF": 0.2 }`.
  - Validates via `WeightProfile.of(...)` and computes `PriorityCalculator.calculateAfasScore(...)` in Java, returning `{ "score": 0.58, "urgencyTerm": 0.40, "agingTerm": 0.12, "fairnessTerm": 0.06, "formula": "..." }`.
