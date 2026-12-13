# FairQueue — Migration Recovery Report

**Date:** 2026-12-07  
**Repository:** `C:\Users\shriy\OneDrive\Documents\FairQueue`  
**Note on VCS:** This workspace does not contain a `.git` repository (`git status` returned `fatal: not a git repository`), so file inventory and changes were audited directly from the workspace tree, timestamps, POM files, and source inspection.

---

## 1. Files Created

### Stage 1 Documentation (Root)
- [FRONTEND_MIGRATION_AUDIT.md](file:///C:/Users/shriy/OneDrive/Documents/FairQueue/FRONTEND_MIGRATION_AUDIT.md)
- [API_CONTRACT.md](file:///C:/Users/shriy/OneDrive/Documents/FairQueue/API_CONTRACT.md)

### New Module: `fairqueue-application` (17 files)
- [fairqueue-application/pom.xml](file:///C:/Users/shriy/OneDrive/Documents/FairQueue/fairqueue-application/pom.xml)
- **Domain (`com.fairqueue.app.domain`):**
  - `HospitalDomainAdapter.java`
  - `BankingDomainAdapter.java`
  - `EducationDomainAdapter.java`
  - `GovernmentDomainAdapter.java`
  - `DomainProfileCatalog.java`
- **Services (`com.fairqueue.app.service`):**
  - `FairQueueApplicationService.java`
  - `PolicyCatalog.java`
- **Concepts (`com.fairqueue.app.concepts`):**
  - `ConceptCatalog.java`
  - `JavaClassReference.java`
  - `JavaConcept.java`
  - `QuizQuestion.java`
  - `SourceExcerptReader.java`
  - `SourceReference.java`
  - `SyllabusModule.java`
  - `WebComponentDescriptor.java`
  - `WebComponentRegistry.java`

### New Module: `fairqueue-api` (12 files)
- [fairqueue-api/pom.xml](file:///C:/Users/shriy/OneDrive/Documents/FairQueue/fairqueue-api/pom.xml)
- [application.properties](file:///C:/Users/shriy/OneDrive/Documents/FairQueue/fairqueue-api/src/main/resources/application.properties)
- `FairQueueApiApplication.java`
- `config/FairQueueBeansConfig.java`
- `dto/ApiDtos.java`
- `dto/DtoMapper.java`
- `error/ApiError.java`
- `error/GlobalExceptionHandler.java`
- `error/ResourceNotFoundException.java`
- `service/AsyncJobService.java`
- `service/IdempotencyCache.java`
- `service/ResearchMetric.java`

---

## 2. Files Modified

- [pom.xml](file:///C:/Users/shriy/OneDrive/Documents/FairQueue/pom.xml): Added `<module>fairqueue-application</module>` and `<module>fairqueue-api</module>` to `<modules>`, and added `com.fairqueue:fairqueue-application` to `<dependencyManagement>`.
- **Recovery Fixes Applied During Verification (2 compilation defects in `fairqueue-api`):**
  - [ApiDtos.java](file:///C:/Users/shriy/OneDrive/Documents/FairQueue/fairqueue-api/src/main/java/com/fairqueue/api/dto/ApiDtos.java): Corrected `PolicyExperimentMetricsDto` fields `fairnessDebtDistribution` and `waitingTimeDistribution` from `Map<Integer, Long>` / `Map<String, Long>` to `Map<String, Integer>` matching `PolicyExperimentMetrics`.
  - [IdempotencyCache.java](file:///C:/Users/shriy/OneDrive/Documents/FairQueue/fairqueue-api/src/main/java/com/fairqueue/api/service/IdempotencyCache.java): Renamed inner record `Entry<T>` to `CacheEntry<T>` and supplied explicit type arguments on the anonymous `LinkedHashMap` subclass so it does not collide with `LinkedHashMap.Entry`.
- **Untouched Modules:** `fairqueue-core`, `fairqueue-simulation`, `fairqueue-demo`, and `fairqueue-tests` have **not** been modified.

---

## 3. Existing Features Reused

- **`fairqueue-core` & `fairqueue-simulation` preserved intact:** `FairQueueApplicationService`, `AsyncJobService`, `ResearchMetric`, and `DtoMapper` delegate directly to `DefaultQueueEngine`, `OperationalMetricsCalculator`, `AhpWeightCalculator`, `PairwiseComparisonMatrix`, `PriorityCalculator`, `WorkloadComparisonRunner`, `ScenarioValidator`, `ExperimentRunner`, `ParameterSweepRunner`, `ParameterSweepValidator`, `FairQueueDataStore`, `CsvReportExporter`, `PdfReportExporter`, `ResearchCsvExporter`, and `ResearchPdfExporter`.
- **Zero scheduling math in new modules:** `FairQueueApplicationService` contains no independent AFAS, aging, fairness debt, AHP, Pareto, or simulation algorithms.
- **`WebComponentRegistry` verification:** All 15 web component descriptors reference real existing Java classes, existing methods, and existing source files (`DefaultQueueEngine`, `FairQueuePolicy`, `FairnessDebtManager`, `QueueRequest`, `AbstractScoringPolicy`, `CompatibilityEvaluator`, `CapabilitySpecificityFirstPolicy`, `CandidateScoreBreakdown`, `PriorityCalculator`, `QueueTimelineEvent`, `DomainAdapter`, `DomainRegistry`, `AhpWeightCalculator`, `ConsistencyAnalyzer`, `WorkloadComparisonRunner`, `ScenarioValidator`, `AtomicFileStore`, `ExperimentRunner`, `PdfReportExporter`, `ParameterSweepRunner`, `ParameterSweepValidator`, `HeatmapMatrixData`, `ParetoAnalyzer`).

---

## 4. Duplicate Implementations Identified

Because the previous run was interrupted before refactoring `fairqueue-demo` to depend on `fairqueue-application`, two parallel copies currently exist:

1. **Domain Adapters & Registry (`fairqueue-application` vs `fairqueue-demo`):**
   - `com.fairqueue.app.domain.{HospitalDomainAdapter, BankingDomainAdapter, EducationDomainAdapter, GovernmentDomainAdapter, DomainProfileCatalog}` duplicate `com.fairqueue.demo.domain.*` verbatim.
2. **Policy Catalog (`fairqueue-application` vs `fairqueue-demo`):**
   - `com.fairqueue.app.service.PolicyCatalog` duplicates `com.fairqueue.demo.state.PolicyCatalog` (`SchedulingPolicyOption` and `ResourcePolicyOption` enums). Note: `app.service.PolicyCatalog.fromPolicyName` additionally matches enum `.name()` case-insensitively.
3. **Application Orchestration & Benchmark Workload (`fairqueue-application` vs `fairqueue-demo`):**
   - `com.fairqueue.app.service.FairQueueApplicationService` duplicates the orchestration logic of `com.fairqueue.demo.state.ApplicationSession` (without JavaFX `Platform.runLater`).
   - `FairQueueApplicationService.createContentionStressWorkload()` duplicates `PolicyComparisonController.buildContentionWorkload()`.
4. **Concept Catalog & Curriculum Models (`fairqueue-application` vs `fairqueue-demo`):**
   - `com.fairqueue.app.concepts.{ConceptCatalog, SyllabusModule, QuizQuestion, JavaClassReference, JavaConcept, SourceReference, SourceExcerptReader}` duplicate `com.fairqueue.demo.concepts.*` (with minor wording updates for web/API in `SyllabusModule.MODULE_5` and `ConceptCatalog` topic 10/13).
   - Note: `Phase6ConceptCompanionIntegrityTest` explicitly inspects `com.fairqueue.demo.state.PolicyCatalog$SchedulingPolicyOption` via reflection and checks `fairqueue-demo/src/main/java/com/fairqueue/demo/concepts/ConceptCatalog.java` on disk, so `fairqueue-demo` must retain thin compatibility classes/delegates rather than deleting those legacy symbols prematurely.
5. **Minor DTO Field Omission:**
   - `ApiDtos.ParetoCandidateDto` / `DtoMapper.toParetoCandidateDto` omit `Double availableUtilizationRatio`, which is present on `com.fairqueue.simulation.sweep.ParetoCandidate`.

---

## 5. Incomplete Classes & Missing Components

- **`fairqueue-api`:** Foundation compiles, **but contains 0 `@RestController` classes** (none of the `/api/v1/**` endpoints specified in `API_CONTRACT.md` are implemented yet) and **0 tests**.
- **`fairqueue-application`:** Compiles cleanly, **but contains 0 unit tests** and is not yet wired into `fairqueue-demo`.
- **`fairqueue-demo`:** Not yet refactored to delegate `ApplicationSession` and domain/policy catalogs to `fairqueue-application`.
- **`fairqueue-frontend`:** Not yet created (per recovery constraints, frontend generation was not started).

---

## 6. Dependency & Maven Architecture Audit

- **Module Graph (Acyclic):**
  - `fairqueue-core` (0 runtime deps)
  - `fairqueue-simulation` -> `fairqueue-core`
  - `fairqueue-application` -> `fairqueue-core`, `fairqueue-simulation` (0 JavaFX, 0 Spring deps)
  - `fairqueue-api` -> `fairqueue-core`, `fairqueue-simulation`, `fairqueue-application`, Spring Boot `3.5.16` (`spring-boot-starter-web`, `spring-boot-starter-validation`, `spring-boot-starter-test` via `spring-boot-dependencies` BOM)
  - `fairqueue-demo` -> `fairqueue-core`, `fairqueue-simulation`, JavaFX `24.0.1` (does not yet depend on `fairqueue-application`)
  - `fairqueue-tests` -> `fairqueue-core`, `fairqueue-simulation`, `fairqueue-demo`, JUnit `5.11.4`
- **Java Version:** `--release 24` across all modules (verified on JDK `24.0.1`).
- **JavaFX Isolation:** Verified `fairqueue-core`, `fairqueue-simulation`, `fairqueue-application`, and `fairqueue-api` have zero JavaFX imports or dependencies.
- **Dependency Conflicts:** None observed; Spring Boot `3.5.16` BOM stays scoped inside `fairqueue-api/pom.xml` without affecting `fairqueue-core` or `fairqueue-simulation`.

---

## 7. Build Results

Command: `.\mvnw.cmd test` (after fixing the 2 `fairqueue-api` compile errors)
- **Status:** `BUILD SUCCESS` (Total time: 23.716 s)
- **Compiler Warnings:** `0` across all 7 reactor modules:
  1. `fairqueue-parent` — SUCCESS
  2. `fairqueue-core` — SUCCESS
  3. `fairqueue-simulation` — SUCCESS
  4. `fairqueue-application` — SUCCESS
  5. `fairqueue-api` — SUCCESS
  6. `fairqueue-demo` — SUCCESS
  7. `fairqueue-tests` — SUCCESS

---

## 8. Test Results

All **61 / 61** existing tests passed with **0 failures, 0 errors, 0 skipped**, and zero pollution to `FairQueue/data/` (`Test-Path data` -> `False`):
- `fairqueue-core`: **32 / 32** passed (`AhpWeightCalculatorTest`: 6, `FairnessDebtTest`: 3, `FcfsBaselineTest`: 2, `OperationalMetricsAndTimelineTest`: 4, `RequestLifecycleTest`: 4, `ResourceCompatibilityTest`: 3, `SchedulingPoliciesTest`: 7, `UrgencyAndAgingTest`: 3)
- `fairqueue-simulation`: **13 / 13** passed (`PersistenceScenarioExperimentReportTest`: 3, `Phase52MetricsAndReproducibilityTest`: 3, `Phase61ParameterSweepTest`: 5, `SimulatedClockTest`: 1, `WorkloadComparisonRunnerTest`: 1)
- `fairqueue-application`: **0** tests (none created yet)
- `fairqueue-api`: **0** tests (none created yet)
- `fairqueue-tests`: **16 / 16** passed (`AhpAndPolicyComparisonWorkflowTest`: 2, `ConcurrencyTest`: 1, `CoreDemoSimulationIntegrationTest`: 1, `DomainAdaptersAndSwitchingTest`: 2, `JavaFxShellSmokeTest`: 1, `Phase3WorkflowIntegrationTest`: 1, `Phase51InteractiveAuditTest`: 1, `Phase52PersistenceResetAndUiTest`: 2, `Phase5WorkflowIntegrationTest`: 1, `Phase6ConceptCompanionIntegrityTest`: 2, `Phase6ResearchLabWorkflowTest`: 1, `SimulatedClockAfasIntegrationTest`: 1)

---

## 9. Exact Next Recommended Task

Before building the frontend, complete **Stage 2 cleanly** by eliminating duplication and implementing the REST controllers:
1. **Deduplicate `fairqueue-demo` and `fairqueue-application`:**
   - Add `fairqueue-application` as a dependency of `fairqueue-demo`.
   - Refactor `ApplicationSession` to wrap/delegate to `FairQueueApplicationService` (injecting JavaFX `Platform.runLater` as `eventDispatcher`), and delegate `fairqueue-demo`'s domain adapters (`Hospital`, `Banking`, `Education`, `Government`, `DomainProfileCatalog`) and `PolicyComparisonController.buildContentionWorkload()` to `fairqueue-application` while preserving compatibility delegates required by `fairqueue-tests`.
   - Add `availableUtilizationRatio` to `ApiDtos.ParetoCandidateDto` / `DtoMapper`.
2. **Implement REST Controllers & API Integration Tests in `fairqueue-api`:**
   - Implement controllers for `/api/v1/{health,application,queue,resources,allocations,timeline,domains,ahp,weights,simulations,scenarios,experiments,research,jobs,concepts}` per [API_CONTRACT.md](file:///C:/Users/shriy/OneDrive/Documents/FairQueue/API_CONTRACT.md).
   - Add Spring Boot integration tests in `fairqueue-api/src/test` and unit tests in `fairqueue-application/src/test`, then run `.\mvnw.cmd test` to verify all modules and endpoints end-to-end.
