# FairQueue Project Progress

## Completed Phases
- **Phase 0 — Workspace Inspection & Build Bootstrap:**
  - Verified JDK 24.0.1 (`C:\Program Files\Java\jdk-24`), configured Apache Maven Wrapper 3.3.2 (Maven 3.9.9), `.gitignore`, parent `pom.xml`, and 4 submodules (`fairqueue-core`, `fairqueue-simulation`, `fairqueue-demo`, `fairqueue-tests`).
- **Phase 1 — Foundation:**
  - Core immutable domain models, custom exceptions, explicit request lifecycle (`WAITING -> ASSIGNED -> SERVING -> COMPLETED`), hard resource capability compatibility, pure `FcfsPolicy`, `DefaultQueueEngine` + `AllocationCoordinator`, `SimulatedClock`, and initial JavaFX shell.
- **Phase 2 — FairQueue Engine (AFAS) & AHP:**
  - Independent AHP module (`PairwiseComparisonMatrix`, `AhpWeightCalculator`, `ConsistencyAnalyzer`, `WeightProfile`), configurable scoring (`UrgencyPolicy`, `AgingPolicyConfig`, `AgingCalculator`, `FairnessPolicyConfig`, centralized `FairnessDebtManager`, `PriorityCalculator`, `TieBreakingPolicy`), pure policies (`StaticPriorityPolicy`, `AgingOnlyPolicy`, `AgingDebtPolicy`, `FairQueuePolicy`), and resource selection strategies (`LeastUtilizedCompatiblePolicy`, `CapabilitySpecificityFirstPolicy`).
- **Phase 3 — Operational Dashboard & Allocation Explorer:**
  - Decision-time breakdown persistence, `QueueTimelineEvent` history, `OperationalMetricsCalculator`, thread-safe runtime policy switching, `PolicyCatalog`, event-driven `ApplicationSession`, Command Centre, Allocation Explorer, and Fairness Timeline.
- **Phase 4 — Multi-Domain System & AHP Policy Studio (Completed & Verified):**
  - Added domain-independent integration contracts in `fairqueue-core` (`DomainAdapter`, `AbstractDomainAdapter`, `DomainUrgencyStrategy`, `DomainUrgencyResult`, `DomainRequestSpec`, `DomainResourceSpec`, `DomainProfile`, `DomainRegistry`) and `WeightPresetCatalog` distinguishing direct presets from AHP-derived profiles.
  - Implemented 4 domain adapters & illustrative profiles in `fairqueue-demo`: `HospitalDomainAdapter` (Healthcare / Hospital), `BankingDomainAdapter` (Banking), `EducationDomainAdapter` (Educational Institutions), and `GovernmentDomainAdapter` (Government Services), registered via `DomainProfileCatalog`.
  - Implemented deterministic discrete-event `WorkloadComparisonRunner` (`SimulationRequestSpec`, `SimulationWorkload`, `PolicyComparisonTarget`, `PolicyComparisonMetrics`) in `fairqueue-simulation` backed by `SimulatedClock`.
  - Built **Domain Explorer**, **AHP Policy Studio** (Saaty 1–9 directional comparisons, live reciprocal 3×3 matrix, eigenvector & normalized-column methods, proportion bars, `λmax`/`CI`/`CR` with review warning gating, presets vs AHP-derived table, save & apply), and **Policy Comparison** (identical-workload multi-policy table + waiting/fairness `BarChart`s + allocation distribution).

- **Phase 5 — Persistence, Custom Scenario Builder, Experiment Lab, Reports & Concept Explorer (Implemented):**
  - **Local Persistence (`fairqueue-simulation/.../persistence`):** Implemented dependency-free `JsonCodec`, `AtomicFileStore`, `StorageLoadResult`, `StoredWeightProfile` (`WeightProfileOrigin`: `BUILTIN_PRESET`, `AHP_GENERATED`, `USER_CUSTOM`), `DomainConfigRecord`, `AppSettingsRecord`, `ProfileStorage`, `ScenarioStorage`, `ExperimentStorage`, `SettingsStorage`, and `FairQueueDataStore` under `data/{profiles,scenarios,experiments,settings}` with atomic writes and corrupted-file recovery warnings.
  - **Custom Scenarios & Controlled Experiments (`fairqueue-simulation`):** Added `CustomScenario`, `ScenarioResourceEntry`, `ScenarioRequestEntry`, `ScenarioValidator`, `ExperimentConfig`, `PolicyExperimentMetrics`, `ResourceAnalytics`, `ExperimentReport`, and deterministic `ExperimentRunner` using cloned identical workloads, `SimulatedClock`, cooperative cancellation, and progress callbacks. Added `offlineResourceIds` handling to `SimulationWorkload` and `WorkloadComparisonRunner`.
  - **Standalone Report Export (`fairqueue-simulation/.../report`):** Implemented `CsvReportExporter` (reproducible metadata + operational/fairness + resource analytics tables) and dependency-free PDF 1.4 `PdfReportExporter`.
  - **Phase 5 UI Workspaces (`fairqueue-demo`):** Extended `AHP Policy Studio` with persistent profile CRUD (AHP-generated & direct user custom creation, duplicate, rename, delete, comparison) and `Domain Explorer` with persistent domain parameter overrides (`agingSaturationSeconds`, `maxDebt`, `debtIncrementStep`, defaults). Built `Scenario Builder`, `Experiment Lab`, `Experiment Reports`, and `Concept Explorer` (10 topics + educational `PriorityCalculator` sandbox) and wired all 10 workspaces into `MainShellController`.

- **Phase 5.1 — End-to-End Product Verification & Quality Audit (Completed):**
  - Audited all four Maven modules, core policies, AHP calculations, domain adapters, simulation runner, JSON persistence, CSV/PDF exporters, and all 10 JavaFX workspaces (`PHASE_5_1_AUDIT.md`).
  - Fixed urgency persistence in `DefaultQueueEngine.register`, `.btn-danger-outline` CSS styling in Phase 5 FXMLs, Scenario Builder domain-switch revalidation, `PolicyComparisonController` unchecked warnings, and `@TempDir` test isolation.
- **Phase 5.2 — Simulation Metrics, Reproducibility & Persistence Hardening (Completed & Verified):**
  - **Extended Metrics (`fairqueue-simulation`):** Added Median Wait, Nearest-Rank p95 Wait, Urgent-Request Response Time (`urgentThreshold = 0.75`), Starvation Count (`starvationThresholdSeconds = 300s`), Jain's Fairness Index (`x_i = 1 / (1 + wait_i)`), and Available-Capacity vs. Total-Fleet Utilization to `PolicyExperimentMetrics` and `ExperimentRunner`.
  - **Experiment Modes & Repetition Aggregation:** Added `ExperimentMode` (`DETERMINISTIC` vs. `SEEDED_STOCHASTIC`), SplitMix64-seeded `StochasticWorkloadGenerator`, per-repetition retention (`PolicyRepetitionMetrics`), and `mean/min/max/stdDev` `PolicyAggregateMetrics`.
  - **Persistence, Migration & Restoration:** Added backward-compatible `fairqueue-experiment-v2` / `v1` support in `ExperimentStorage`, startup restoration of active domain, overrides, and weight profile (with safe fallback & recovery warnings) in `ApplicationSession`, and confirmation-guarded `"Reset to Built-in Default"` in Domain Explorer.
  - **Core Hardening (`fairqueue-core`):** Fixed transitive score quantization in `AbstractScoringPolicy`, and updated `OperationalMetricsCalculator` to return `0.0` on idle positive windows while distinguishing total-fleet vs. available-capacity utilization.
  - **Exports & UI:** Extended `CsvReportExporter`, `PdfReportExporter`, `ExperimentLabController`, and `ExperimentReportsController`, documented in `PHASE_5_2_IMPLEMENTATION_REPORT.md` (53/53 Maven reactor tests pass with 0 compiler warnings).

- **Phase 6 — Advanced Research Lab, Analytics & Interactive Java Concept Companion (Completed & Verified):**
  - **Parameter Sweeps & Research Engine (`fairqueue-simulation/.../sweep`, `persistence`, `report`):** Implemented `ParameterSweepType`, `WeightCriterion`, `ParameterSweepConfig`, `ParameterCombination`, `ParameterSweepValidator` (simplex & combinatorial limits), `WorkloadTransformer` (arrival/duration scaling & capability-preserving capacity scaling), `ParameterSweepRunner` (deterministic + seeded stochastic, cooperative cancellation preserving partial results via `SweepCancelledException`), `ParetoAnalyzer`, rule-based `ResearchInsightGenerator`, `HeatmapMatrixData`, `ParameterSweepStorage` (`data/research/`), `ResearchCsvExporter`, and `ResearchPdfExporter`.
  - **Advanced Research Lab Workspace (`fairqueue-demo`, Workspace #11):** Built `advanced-research-lab.fxml` and `AdvancedResearchLabController` integrated into `MainShellController` & `ApplicationSession`, featuring sweep preview/guardrails, sensitivity `LineChart`, policy comparison `BarChart`, click-to-drill-down color-scaled `GridPane` heatmap, Pareto table + `ScatterChart`, combination drill-down linked to `Experiment Reports`, insights viewer, saved sweep history, and CSV/PDF export.
  - **Global Floating Java Concept Companion & Extended Concept Explorer (`fairqueue-demo`):** Built `concept-companion.fxml`, `ConceptCompanionController`, `ComponentRegistry` (15 mapped interactive controls across all 11 workspaces), `SourceExcerptReader` (dynamic repo `.java` code snippet reader), `SyllabusModule` (Modules 1–5), `JavaConcept`, `JavaClassReference`, `QuizQuestion`, and extended `ConceptCatalog` (13 topics) + `ConceptExplorerController` syllabus & quiz browser.
  - **Verification (`PHASE_6_IMPLEMENTATION_REPORT.md`):** 61/61 Maven reactor tests pass with 0 compiler warnings (`fairqueue-core`: 32, `fairqueue-simulation`: 13, `fairqueue-tests`: 16), zero test pollution in `data/`, and verified live `javafx:run` desktop launch.

## Current Implementation Status
- Phases 0 through 6 implemented and verified cleanly across all four Maven modules (`fairqueue-core`, `fairqueue-simulation`, `fairqueue-demo`, `fairqueue-tests`).

## Architectural Decisions
1. **Domain Isolation:** `fairqueue-core` contains only generic `DomainAdapter` / `DomainProfile` contracts; all Healthcare, Banking, Education, and Government definitions reside in `fairqueue-demo`.
2. **Safe Domain Switching:** `ApplicationSession.switchDomain(...)` resets the engine before applying the target domain's `QueueProfile` and sample data so requests, resources, decisions, and timelines never mix across domains.
3. **AHP Provenance & Consistency Discipline:** `WeightPresetCatalog` presets keep `sourceMatrix = empty` to stay distinguishable from AHP-derived profiles; `AhpPolicyStudioController` prevents silently saving/applying inconsistent matrices (`CR >= 0.10`) without explicit review acknowledgement.
4. **Deterministic Policy Comparison:** `WorkloadComparisonRunner` uses `SimulatedClock` and ordered discrete events (`SERVICE_COMPLETED` before `REQUEST_ARRIVED` at equal timestamps) over identical initial inputs.

## Unresolved Assumptions & Provisional Parameters
- All four domain urgency tables, aging saturation windows, debt caps (`Dmax`), and sample workloads are explicitly marked illustrative configurable defaults.
- `JAVA_HOME` is not set globally in the Windows environment, so `$env:JAVA_HOME = "C:\Program Files\Java\jdk-24"` is passed when invoking `.\mvnw.cmd`.

## Next Implementation Step
- Phase 6 is complete and verified (`PHASE_6_IMPLEMENTATION_REPORT.md`); ready for interactive demonstration, packaging, or user-directed refinements.
