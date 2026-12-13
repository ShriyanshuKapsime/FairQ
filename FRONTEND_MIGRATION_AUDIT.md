# FairQueue — Frontend Migration Audit (Stage 1)

**Date:** 2026-12-07  
**Repository:** `C:\Users\shriy\OneDrive\Documents\FairQueue`  
**Baseline Verified:** Java 24.0.1, Maven 3.9.9, Node v24.11.1, npm 11.6.2, **61/61 Maven reactor tests passing** (`fairqueue-core`: 32, `fairqueue-simulation`: 13, `fairqueue-tests`: 16).

---

## 1. Existing Architecture

FairQueue is a 4-module Maven reactor targeting `--release 24`:

| Module | Artifact | Dependencies | Responsibilities |
| :--- | :--- | :--- | :--- |
| `fairqueue-core` | `com.fairqueue:fairqueue-core` | Zero runtime deps (JUnit 5 test only) | Immutable models (`QueueRequest`, `ServiceResource`, `QueueSnapshot`, `AllocationDecisionRecord`, `QueueTimelineEvent`), `DefaultQueueEngine` (`ReentrantLock`-guarded), `AllocationCoordinator`, `CompatibilityEvaluator`, `OperationalMetricsCalculator`, `FcfsPolicy`, `StaticPriorityPolicy`, `AgingOnlyPolicy`, `AgingDebtPolicy`, `FairQueuePolicy`, `FairnessDebtManager`, `AgingCalculator`, `PriorityCalculator`, `ResourceSelectionPolicy` (3), `AhpWeightCalculator`, `ConsistencyAnalyzer`, `PairwiseComparisonMatrix`, `WeightPresetCatalog`, `DomainAdapter`/`DomainProfile`/`DomainRegistry`. |
| `fairqueue-simulation` | `com.fairqueue:fairqueue-simulation` | `fairqueue-core` (JUnit 5 test only) | `SimulatedClock`, `SimulationWorkload`, `WorkloadComparisonRunner`, `StochasticWorkloadGenerator` (SplitMix64), `ExperimentRunner` (`DETERMINISTIC` & `SEEDED_STOCHASTIC`), `CustomScenario` & `ScenarioValidator`, `ParameterSweepRunner` (6 sweep types), `ParameterSweepValidator`, `WorkloadTransformer`, `ParetoAnalyzer`, `HeatmapMatrixData`, `ResearchInsightGenerator`, dependency-free `JsonCodec` & `AtomicFileStore` (`FairQueueDataStore`), and dependency-free `CsvReportExporter`, `PdfReportExporter`, `ResearchCsvExporter`, `ResearchPdfExporter` (raw PDF 1.4). |
| `fairqueue-demo` | `com.fairqueue:fairqueue-demo` | `fairqueue-core`, `fairqueue-simulation`, JavaFX 24.0.1 | `ApplicationSession` (facade + executors + persistence loading), `PolicyCatalog`, `DomainProfileCatalog` + 4 adapters (`HospitalDomainAdapter`, `BankingDomainAdapter`, `EducationDomainAdapter`, `GovernmentDomainAdapter`), `concepts` package (`ConceptCatalog`, `ComponentRegistry`, `SourceExcerptReader`, `SyllabusModule`), `MainShellController` + 11 workspace controllers + `ConceptCompanionController` + 13 FXML views + `fairqueue-light.css`. |
| `fairqueue-tests` | `com.fairqueue:fairqueue-tests` | `fairqueue-core`, `fairqueue-simulation`, `fairqueue-demo`, JUnit 5 | 12 integration & JavaFX UI test suites verifying concurrency, simulated clock, multi-domain isolation, AHP, persistence recovery, exports, sweeps, and Concept Companion integrity. |

### Target Migration Architecture
To keep JavaFX completely isolated during migration and keep the REST backend free of JavaFX runtime dependencies, introduce:
1. **`fairqueue-application`** (pure Java 24, depends on `fairqueue-core` & `fairqueue-simulation`): extracts UI-agnostic `FairQueueApplicationService`, canonical `DomainProfileCatalog` + 4 adapters, `PolicyCatalog`, `ConceptCatalog`, `SyllabusModule`, `SourceExcerptReader`, and `WebComponentRegistry`. `fairqueue-demo` delegates to `fairqueue-application` (keeping all `com.fairqueue.demo.*` classes/signatures intact so all 61 existing tests and JavaFX continue to pass).
2. **`fairqueue-api`** (Java 24 + Spring Boot 3.5.x Web + Jackson): REST API under `/api/v1`, bounded async job runner (`ExecutorService` with clean `@PreDestroy` shutdown), global exception handling, CORS for Vite dev, and binary CSV/PDF streaming.
3. **`fairqueue-frontend`** (Vite + HTML5 + Modern CSS + Vanilla ES Modules + Apache ECharts): modern B2B SaaS web interface communicating strictly with `/api/v1`.

---

## 2. All 11 Workspaces + Global Companion Overlay

| # | Workspace | Existing Controller & FXML | Core Role |
| :-: | :--- | :--- | :--- |
| 1 | **Command Centre** | `CommandCentreController` / `command-centre.fxml` | Live operational queue, policy/resource-strategy switching, resource & request registration, `Allocate Next`, lifecycle actions (`Start Service`, `Complete`, `Cancel`, `Expire`), resource `AVAILABLE`/`OFFLINE` toggle, live metrics, search/filter/sort, activity feed. |
| 2 | **Allocation Explorer** | `AllocationExplorerController` / `allocation-explorer.fxml` | Decision audit trail over immutable `AllocationDecisionRecord`s: opportunity selection, candidate `S = wU*U + wA*A + wF*F` breakdown table, compatibility explanation, bypassed debt updates, ineligible reasons. |
| 3 | **Fairness Timeline** | `FairnessTimelineController` / `fairness-timeline.fxml` | Per-request chronological `QueueTimelineEvent` viewer (`REQUEST_REGISTERED`, `ELIGIBLE_AT_OPPORTUNITY`, `INELIGIBLE_AT_OPPORTUNITY`, `REQUEST_BYPASSED_DEBT_UPDATED`, `REQUEST_ASSIGNED`, `SERVICE_STARTED`, `SERVICE_COMPLETED`, `REQUEST_CANCELLED`, `REQUEST_EXPIRED`). |
| 4 | **Domain Explorer** | `DomainExplorerController` / `domain-explorer.fxml` | Inspects all 4 domain profiles (`healthcare`, `banking`, `education`, `government`), urgency tier mappings, default resources, illustrative samples, persistent `DomainConfigRecord` overrides + reset to defaults, safe domain switching (`engine.reset()`), and quick 3-policy domain simulation. |
| 5 | **AHP Policy Studio** | `AhpPolicyStudioController` / `ahp-policy-studio.fxml` | Saaty 1–9 pairwise comparisons (`U vs A`, `U vs F`, `A vs F`), live 3×3 reciprocal matrix, `PRINCIPAL_EIGENVECTOR` / `NORMALIZED_COLUMN_AVERAGE`, `lambdaMax`/`CI`/`RI`/`CR` with `CR >= 0.10` acknowledgement gate, direct custom profile creation, persistent profile CRUD (`Duplicate`, `Rename`, `Delete`), profile comparison, apply to engine. |
| 6 | **Policy Comparison** | `PolicyComparisonController` / `policy-comparison.fxml` | Runs `WorkloadComparisonRunner` across identical deterministic workloads (Contention Stress Workload + 4 domain workloads) for `FCFS`, `Static Priority`, `Aging Only`, `Aging + Debt`, `FairQueue AFAS (Active)`, and optional extra `WeightProfile`; renders table, wait/fairness charts, and category/resource distribution details. |
| 7 | **Scenario Builder** | `ScenarioBuilderController` / `scenario-builder.fxml` | Builds/edits/validates/persists `CustomScenario`s (resources, requests, live `DomainAdapter` urgency preview, `ScenarioValidator` checks, New Blank, Reset to Sample, Duplicate, Rename, Delete). |
| 8 | **Experiment Lab** | `ExperimentLabController` / `experiment-lab.fxml` | Configures and runs async `ExperimentRunner` (`DETERMINISTIC` / `SEEDED_STOCHASTIC`, seed, repetitions, arrival/duration variation, urgent & starvation thresholds, aging/debt params), progress & cancellation, operational/fairness/aggregate/repetition/resource analytics tables, wait/debt-util charts, save/rerun/delete/compare saved experiments. |
| 9 | **Experiment Reports** | `ExperimentReportsController` / `experiment-reports.fxml` | Views saved (and transient drill-down) `ExperimentReport`s with methodology definitions, summary/aggregate/repetition/resource tables, observations, charts, delete, and real CSV (`CsvReportExporter`) & PDF (`PdfReportExporter`) downloads. |
| 10 | **Advanced Research Lab** | `AdvancedResearchLabController` / `advanced-research-lab.fxml` | Configures and previews all 6 `ParameterSweepType`s (`WEIGHT_SINGLE_VARIABLE`, `WEIGHT_GRID`, `ARRIVAL_LOAD`, `RESOURCE_CAPACITY`, `SERVICE_DURATION`, `COMBINED`), runs async sweeps with cancellation retaining partial results (`SweepCancelledException`), renders sensitivity line chart, policy bar chart, interactive 2D `HeatmapMatrixData` drill-down, `ParetoAnalyzer` frontier table + scatter chart, combination drill-down + `"Open in Experiment Reports"`, `ResearchInsightGenerator` insights, saved sweep history, and `ResearchCsvExporter` / `ResearchPdfExporter` exports. |
| 11 | **Concept Explorer** | `ConceptExplorerController` / `concept-explorer.fxml` | Searchable catalog of 13 FairQueue concepts (`ConceptCatalog`), deep-link to target workspaces, read-only educational AFAS calculator (`PriorityCalculator.calculateAfasScore`), Syllabus Modules 1–5 filter + component source excerpt browser (`SourceExcerptReader`) + interactive quizzes. |
| + | **Java Concept Companion** | `ConceptCompanionController` / `concept-companion.fxml` | Global floating, draggable, collapsible overlay across all 11 workspaces with non-invasive `Inspect Target` mode (hover highlight + click/drop without triggering control actions), execution flow, Java class/method refs, OOP concepts, dynamic `.java` source excerpts, quick quiz, and `"Open in Concept Explorer"`. |

---

## 3. Existing Features, Operations & Java Service Mapping

| Workspace | User Operation | Existing Java Method(s) | Migration Strategy |
| :--- | :--- | :--- | :--- |
| Global / Shell | Startup load & domain/weight restoration | `ApplicationSession.loadPersistedState()`, `restoreStartupDomainAndWeights()`, `getRecoveryWarnings()` | Port directly to `FairQueueApplicationService`; expose via `GET /api/v1/application/status` & `configuration`. |
| Global / Shell | Activity log | `ApplicationSession.getActivityLog()` | Expose via `GET /api/v1/application/activity`. |
| Command Centre | Get queue snapshot & operational metrics | `engine.getSnapshot()`, `metricsCalculator.calculate(snapshot)`, `calculateAgingPreview(...)` | Wrap in `QueueSnapshotView` DTO returned by `GET /api/v1/application/status` and `GET /api/v1/queue/requests`. |
| Command Centre | Switch scheduling / resource policy | `engine.setSchedulingPolicy(...)`, `engine.setResourceSelectionPolicy(...)` | `PUT /api/v1/application/policies` via `PolicyCatalog`. |
| Command Centre | Register resource / request | `engine.registerResource(...)`, `engine.register(...)` | `POST /api/v1/resources`, `POST /api/v1/queue/requests` (returns HTTP 400/409 on validation/duplicate errors). |
| Command Centre | Allocate Next | `engine.allocateNext()` | `POST /api/v1/allocations/next` (serialized/synchronized, supports optional `Idempotency-Key` header). |
| Command Centre | Start / Complete / Cancel / Expire | `engine.startService(id)`, `complete(id)`, `cancel(id)`, `expire(id)` | `POST /api/v1/queue/requests/{id}/{start|complete|cancel|expire}`. |
| Command Centre | Toggle resource AVAILABLE/OFFLINE | `engine.setResourceStatus(id, status)` | `PUT /api/v1/resources/{id}/status`. |
| Command Centre | Load sample / Reset engine | `loadIllustrativeSample()`, `resetSession()` | `POST /api/v1/application/sample`, `POST /api/v1/application/reset`. |
| Allocation Explorer | View decision history & breakdowns | `snapshot.getDecisionHistory()` (`AllocationDecisionRecord`, `CandidateScoreBreakdown`) | `GET /api/v1/allocations/history`, `GET /api/v1/allocations/{opportunityNumber}`. |
| Fairness Timeline | Filter requests & view timeline events | `snapshot.getRequests()`, `snapshot.getTimelineEventsForRequest(id)` | `GET /api/v1/timeline/requests`, `GET /api/v1/timeline/requests/{id}`. |
| Domain Explorer | List domains & inspect profile/preview | `domainRegistry.listAll()`, `resolveEffectiveQueueProfile(domain)` | `GET /api/v1/domains`, `GET /api/v1/domains/active`, `GET /api/v1/domains/{id}/profile`. |
| Domain Explorer | Activate domain (optionally load sample) | `ApplicationSession.switchDomain(profile, loadSample)` | `POST /api/v1/domains/activate`. |
| Domain Explorer | Save / Reset domain overrides | `saveDomainConfiguration(DomainConfigRecord)`, `resetDomainConfiguration(id)` | `PUT /api/v1/domains/{id}/configuration`, `DELETE /api/v1/domains/{id}/configuration`. |
| Domain Explorer | Quick domain simulation | `SimulationWorkload.fromDomainProfile(d)` + `WorkloadComparisonRunner` | `POST /api/v1/simulations/domain-quick` (or unified `/api/v1/simulations/compare`). |
| AHP Studio | Compute AHP weights & consistency | `PairwiseComparisonMatrix.forThreeCriteria(...)`, `AhpWeightCalculator.buildThreeCriterionProfile(...)` | `POST /api/v1/ahp/calculate` (authoritative Java math, zero JS math). |
| AHP Studio | Save / Duplicate / Rename / Delete / Apply profile | `saveStoredWeightProfile`, `duplicateWeightProfile`, `renameWeightProfile`, `deleteWeightProfile`, `applyWeightProfile` | `/api/v1/weights/profiles/**` + `POST /api/v1/weights/profiles/{id}/apply`. |
| Policy Comparison | Run identical-workload comparison | `WorkloadComparisonRunner.comparePolicies(workload, targets)` | `POST /api/v1/simulations/compare` (supports `contention-stress` & all 4 domains). |
| Scenario Builder | Validate / Save / Duplicate / Rename / Delete | `ScenarioValidator.validate(...)`, `DomainAdapter.evaluateUrgency(...)`, `saveScenario`, `duplicateScenario`, `deleteScenario` | `/api/v1/scenarios/**`, `POST /api/v1/scenarios/validate`, `POST /api/v1/scenarios/urgency-preview`. |
| Experiment Lab | Run async experiment, poll progress, cancel | `ExperimentRunner.execute(...)` on bounded executor + `AtomicBoolean` | `POST /api/v1/experiments/jobs`, `GET /api/v1/jobs/{jobId}`, `POST /api/v1/jobs/{jobId}/cancel`. |
| Experiment Lab & Reports | Save / List / Delete / Rerun experiments | `saveExperimentReport`, `getSavedExperiments`, `deleteExperimentReport` | `GET /api/v1/experiments`, `POST /api/v1/experiments`, `DELETE /api/v1/experiments/{id}`. |
| Experiment Reports | Export CSV / PDF | `CsvReportExporter.toCsv(...)`, `PdfReportExporter.toPdfBytes(...)` | `GET /api/v1/experiments/{id}/export/csv`, `GET /api/v1/experiments/{id}/export/pdf` (+ `POST` for transient drill-down reports). |
| Advanced Research Lab | Validate/preview sweep combinations | `ParameterSweepValidator.validateAndExpand(...)` | `POST /api/v1/research/sweeps/validate`. |
| Advanced Research Lab | Run async sweep, poll, cancel (partial kept) | `ParameterSweepRunner.execute(...)`, `SweepCancelledException.getPartialReport()` | `POST /api/v1/research/sweeps/jobs`, `GET /api/v1/jobs/{jobId}`, `POST /api/v1/jobs/{jobId}/cancel`. |
| Advanced Research Lab | Build 2D heatmap matrix | `HeatmapMatrixData.build(...)` | `POST /api/v1/research/sweeps/{id}/heatmap` (computed in Java, never JS). |
| Advanced Research Lab | Save / List / Delete sweeps & Export CSV/PDF | `saveResearchSweep`, `getSavedResearchSweeps`, `deleteResearchSweep`, `ResearchCsvExporter`, `ResearchPdfExporter` | `/api/v1/research/sweeps/**` & `/api/v1/research/sweeps/{id}/export/{csv|pdf}` (+ transient export). |
| Concept Explorer & Companion | Topics, syllabus, components, source excerpts, AFAS sandbox | `ConceptCatalog.allConcepts()`, `SyllabusModule`, `WebComponentRegistry`, `SourceExcerptReader.readExcerpt(...)`, `PriorityCalculator.calculateAfasScore(...)` | `GET /api/v1/concepts/topics`, `GET /api/v1/concepts/components`, `GET /api/v1/concepts/source`, `POST /api/v1/concepts/sandbox/afas`. |

---

## 4. Existing Java Service Dependencies & Persistence Ownership

- **Runtime State (`InMemoryQueueRepository` via `DefaultQueueEngine`)**: Thread-safe via `ReentrantLock`; never persisted across restarts (by design — `restoreStartupDomainAndWeights()` explicitly restores domain/weights with a clean operational queue).
- **Persistent JSON Storage (`FairQueueDataStore` + `AtomicFileStore` + `JsonCodec`)**:
  - Root resolved by `AtomicFileStore.resolveDefaultDataRoot()` -> `<repo>/data/`:
    - `profiles/weight-*.json` (`fairqueue-weight-profile-v1`)
    - `profiles/domain-*.json` (`fairqueue-domain-config-v1`)
    - `scenarios/*.json` (`fairqueue-scenario-v1`)
    - `experiments/*.json` (`fairqueue-experiment-v2`, backward-compatible with `v1`)
    - `research/*.json` (`fairqueue-research-sweep-v1`)
    - `settings/app-settings.json` (`fairqueue-settings-v1`)
  - **Ownership Rule**: All reads/writes stay 100% inside Java (`FairQueueDataStore`); browser `localStorage` must NEVER store authoritative profiles, scenarios, experiments, sweeps, or settings.

---

## 5. Migration Risks & Special Integration Requirements

1. **JavaFX Coupling in `ApplicationSession`**: `ApplicationSession.dispatchToUiThread()` imports `javafx.application.Platform`. Extracting `FairQueueApplicationService` into `fairqueue-application` eliminates all JavaFX imports from the server runtime while keeping `ApplicationSession` working cleanly for JavaFX tests.
2. **Duplicate Allocation & Concurrency**: Accidental double-clicks on `Allocate Next` could trigger two sequential allocations. Guard via `Idempotency-Key` caching on `POST /api/v1/allocations/next` (with short TTL) plus frontend button disablement during in-flight requests.
3. **Long-Running Experiments & Sweeps**: `ExperimentRunner` and `ParameterSweepRunner` can run up to 500 combinations × multiple repetitions. Must run on a bounded `ExecutorService` (`AsyncJobRegistry`), never blocking Tomcat HTTP worker threads, with cooperative `AtomicBoolean` cancellation and partial result retention (`SweepCancelledException`).
4. **Transient Combination Drill-Down Reports**: In Advanced Research Lab, a user can inspect an unsaved sweep's combination inside Experiment Reports and export it as CSV/PDF. The API must support both saved report IDs and transient report retrieval/export (via job result cache or POST export payload validated/serialized in Java, or referencing `sweepId` + `combinationIndex`).
5. **Path Traversal & Source Excerpt Security**: `SourceExcerptReader.resolveSourceFile` already enforces `candidate.startsWith(workspaceRoot)`. The API must only accept registered `componentId` + `sourceIndex` (or validated relative paths matching `ComponentRegistry`/`WebComponentRegistry`) rather than arbitrary filesystem paths.
6. **PDF/CSV Downloads**: Serve raw bytes generated by `PdfReportExporter`, `CsvReportExporter`, `ResearchPdfExporter`, and `ResearchCsvExporter` with `Content-Disposition: attachment` and safe sanitized filenames.
7. **Live Aging Preview Synchronization**: Queue aging `A(i)` advances with wall-clock time while requests wait. Expose an explicit "Refresh Clock" action and poll/refresh snapshots cleanly without drifting from Java `Clock.systemUTC()`.
8. **Concept Companion Non-Invasive Inspection**: In the web DOM, `Inspect Target` mode must intercept pointer/click events at the document capture phase (`capture: true`) when inspection mode is active (or drag-and-drop an inspect reticle) so hovering/clicking `#allocateNextBtn` or other controls inspects their `data-fq-component` metadata without triggering API mutations.

---

## 6. Current Test Coverage Baseline

Verified via `.\mvnw.cmd test`: **61/61 tests pass, 0 failures, 0 errors, 0 skipped**:
- `fairqueue-core` (**32 tests**): `AhpWeightCalculatorTest` (6), `FairnessDebtTest` (3), `FcfsBaselineTest` (2), `OperationalMetricsAndTimelineTest` (4), `RequestLifecycleTest` (4), `ResourceCompatibilityTest` (3), `SchedulingPoliciesTest` (7), `UrgencyAndAgingTest` (3).
- `fairqueue-simulation` (**13 tests**): `PersistenceScenarioExperimentReportTest` (3), `Phase52MetricsAndReproducibilityTest` (3), `Phase61ParameterSweepTest` (5), `SimulatedClockTest` (1), `WorkloadComparisonRunnerTest` (1).
- `fairqueue-tests` (**16 tests**): `AhpAndPolicyComparisonWorkflowTest` (2), `ConcurrencyTest` (1), `CoreDemoSimulationIntegrationTest` (1), `DomainAdaptersAndSwitchingTest` (2), `JavaFxShellSmokeTest` (1), `Phase3WorkflowIntegrationTest` (1), `Phase51InteractiveAuditTest` (1), `Phase52PersistenceResetAndUiTest` (2), `Phase5WorkflowIntegrationTest` (1), `Phase6ConceptCompanionIntegrityTest` (2), `Phase6ResearchLabWorkflowTest` (1), `SimulatedClockAfasIntegrationTest` (1).
