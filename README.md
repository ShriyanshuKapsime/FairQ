# FairQueue — Adaptive Fair Allocation & Scheduling Platform

**FairQueue** is a multi-domain scheduling, resource allocation, and fairness research platform built on **Java 24**, **Spring Boot 3.5.x**, and a responsive **HTML5 / CSS3 / Vanilla ES Modules** web application powered by **Vite 6** and **Apache ECharts 5**.

It demonstrates how **Adaptive Fair Allocation & Scheduling (AFAS)** prevents starvation of lower-urgency requests under heavy contention while maintaining strict resource capability compatibility, reproducible discrete-event simulation, and transparent decision auditing.

---

## Table of Contents
1. [Current Website Features & UI/UX](#1-current-website-features--uiux)
2. [Backend Architecture Diagram](#2-backend-architecture-diagram)
3. [Complete Backend Java File Reference](#3-complete-backend-java-file-reference)
4. [Frontend File Reference (`fairqueue-frontend`)](#4-frontend-file-reference-fairqueue-frontend)
5. [Algorithms & Mathematical Models](#5-algorithms--mathematical-models)
6. [Complete Variable, Parameter & Metric Dictionary](#6-complete-variable-parameter--metric-dictionary)
7. [Running, Building & Testing](#7-running-building--testing)
8. [REST API Reference](#8-rest-api-reference)

---

## 1. Current Website Features & UI/UX

- **Royal Blue, White & Maroon Contrast Design System**: Deep Royal Navy sidebar (`#172554`), Royal Blue primary actions (`#1d4ed8`), crisp white surfaces (`#ffffff`) on `#f1f5f9`, and Maroon (`#9f1239`, `#fff1f2`) contrast badges/KPI highlights with zero side-border clutter and slim custom scrollbars.
- **5 Demo-Ready Hubs (Preserving All 11 Hash Routes)**:
  1. **Live Demo** (`#/command-centre`): 1-click Domain Switcher (`Healthcare`, `Banking`, `Education`, `Government`), `Allocate Next →` (with `Idempotency-Key` double-click protection), modal dialogs for `+ Request` & `+ Resource`, clean Queue / Resources / Policy & Settings / Activity tabs, and a direct `See Decision Math →` link.
  2. **Decision Audit** (`#/allocation-explorer` & `#/fairness-timeline`): Sub-tabbed view of candidate score breakdowns (`U(i)`, `A(i)`, `F(i)`, final score `S(i)`) without horizontal/nested scroll traps, plus chronological request timeline events.
  3. **Domains & AHP** (`#/domain-explorer` & `#/ahp-policy-studio`): 4 top domain selector cards, Urgency Tiers & Default Resources tables, persistent domain tuning overrides, and Saaty 1–9 AHP pairwise matrix + Consistency Ratio (`CR`) studio.
  4. **Benchmarks & Lab** (`#/policy-comparison`, `#/experiment-lab`, `#/experiment-reports`, `#/scenario-builder`, `#/advanced-research-lab`): Identical-workload policy comparison showing **Urgent Wait**, **Avg/Max Wait**, **Jain's Fairness Index**, and **Utilization**; async experiment runner defaulting to **Contention Stress Benchmark (10 req)**; saved & transient CSV/PDF 1.4 exports; scenario validator/builder; and 6-mode parameter sweeps with 2D heatmaps & Pareto frontiers.
  5. **Concepts & Code** (`#/concept-explorer`): 3-tab learning workspace (`1. Interactive AFAS Calculator` with Step 1–4 breakdown cards, `2. Core Concepts` with concise expandable cards, `3. Java Architecture & Source` with live `.java` excerpts).
- **Unclipped Global `"i"` Hover Tooltips (`#fq-tooltip`)**: Fixed-position `document.body` tooltip engine rendering beside every technical term (`U(i)`, `A(i)`, `F(i)`, `CR`, `λmax`, `CI`, `Jain's Index`, `P95 Wait`, `Starvation`, `Bypasses`, `Pareto Efficient`) without ever clipping inside tables.
- **"What This Graph / Table Signifies" Captions**: Plain-English explanations above every ECharts graph and every table, plus a callout explaining why **FairQueue AFAS** outperforms **FCFS** (protects urgent cases) and **Static Priority** (prevents low-urgency starvation) while maximizing resource utilization.
- **Per-Page Interactive Guided Tours (`? Tour`)**: Step-by-step spotlight tour tailored to each of the 11 pages.
- **Collapsible Java Concept Companion Pill**: Starts minimized as a bottom-right `JAVA Concept Companion` pill; expands into a draggable inspector with `Inspect Target` capture mode, live `.java` source excerpts, and quick quizzes, with `−` (minimize) and `×` (close) controls.

---

## 2. Backend Architecture Diagram

```text
+-----------------------------------------------------------------------------------+
|                        fairqueue-frontend (Browser SPA :5173)                     |
|   HTML5 + CSS3 + Vanilla ES Modules + Apache ECharts 5 + Vite Dev Proxy (/api)    |
+-----------------------------------------+-----------------------------------------+
                                          | HTTP / JSON / CSV / PDF (/api/v1/**)
                                          v
+-----------------------------------------------------------------------------------+
|                        fairqueue-api (Spring Boot 3.5.16 :8080)                   |
|  - Controllers (8 REST controllers + GlobalExceptionHandler -> ApiError)          |
|  - DtoMapper & ApiDtos (Java records -> JSON contracts)                           |
|  - AsyncJobService (bounded ThreadPoolExecutor for experiments & sweeps)          |
|  - IdempotencyCache (15s TTL deduplication for POST /allocations/next)            |
+-----------------------------------------+-----------------------------------------+
                                          | Direct Java Service Calls
                                          v
+-----------------------------------------------------------------------------------+
|                    fairqueue-application (Pure Java 24 Facade)                    |
|  - FairQueueApplicationService (single orchestrator shared by API & Desktop UI)   |
|  - DomainProfileCatalog + 4 DomainAdapters (Hospital, Banking, Edu, Government)   |
|  - PolicyCatalog + ConceptCatalog + WebComponentRegistry + SourceExcerptReader    |
+--------------------+-----------------------------------------+--------------------+
                     |                                         |
                     v                                         v
+----------------------------------------+   +--------------------------------------+
|  fairqueue-simulation (Pure Java 24)   |   |    fairqueue-core (Zero Deps)        |
|  - SimulatedClock & WorkloadComparison |   |  - DefaultQueueEngine (ReentrantLock)|
|  - ExperimentRunner & SplitMix64 RNG   |   |  - AllocationCoordinator             |
|  - ParameterSweepRunner & Pareto       |   |  - 5 SchedulingPolicies + AFAS Math  |
|  - HeatmapMatrixData & Insights        |   |  - FairnessDebtManager & AgingCalc   |
|  - FairQueueDataStore (Atomic JSON)    |   |  - 3 ResourceSelectionPolicies       |
|  - Raw CSV & PDF 1.4 Exporters         |   |  - AhpWeightCalculator & Consistency |
+--------------------+-------------------+   |  - DomainRegistry & Immutable Models |
                     |                       +--------------------------------------+
                     v
+----------------------------------------+   +--------------------------------------+
|   Local Disk Persistence (/data/)      |   |  fairqueue-demo (Legacy JavaFX 24)   |
|   profiles/ scenarios/ experiments/    |   |  13 FXML views + 13 FX Controllers   |
|   research/ settings/                  |   +--------------------------------------+
+----------------------------------------+
```

### Maven Module Dependency Graph (Acyclic)
```text
fairqueue-core (0 runtime deps)
  ▲
  ├── fairqueue-simulation ──▶ fairqueue-core
  │
  ├── fairqueue-application ─▶ fairqueue-core + fairqueue-simulation (0 JavaFX, 0 Spring)
  │     ▲
  │     └── fairqueue-api ───▶ fairqueue-core + fairqueue-simulation + fairqueue-application + Spring Boot 3.5.16
  │
  ├── fairqueue-demo ────────▶ fairqueue-core + fairqueue-simulation + JavaFX 24.0.1
  │
  └── fairqueue-tests ───────▶ fairqueue-core + fairqueue-simulation + fairqueue-demo + JUnit 5
```

---

## 3. Complete Backend Java File Reference

### 3.1 `fairqueue-core` — Zero-Dependency Core Scheduling & AHP Engine

#### `com.fairqueue.core.engine`
| File | Responsibility |
| :--- | :--- |
| `QueueEngine.java` | Public engine interface defining request/resource registration, `allocateNext()`, lifecycle transitions, and snapshots. |
| `DefaultQueueEngine.java` | Thread-safe (`ReentrantLock`) implementation managing queue state, listeners (notified outside locks), and atomic allocation opportunities. |
| `AllocationCoordinator.java` | Coordinates compatibility filtering, scoring via `SchedulingPolicy`, resource selection, and centralized bypass debt updates. |
| `CompatibilityEvaluator.java` | Evaluates capability matching (`request.requiredCapabilities ⊆ resource.capabilities`) and builds ineligibility reasons. |
| `SchedulingContext.java` | Immutable evaluation context (current timestamp, `QueueProfile`, eligible requests, compatible resources). |
| `EngineEventListener.java` | Callback interface notified whenever engine state changes. |
| `OperationalMetrics.java` | Immutable operational KPI snapshot (counts, average/max wait, utilization ratios). |
| `OperationalMetricsCalculator.java` | Computes `OperationalMetrics` from any `QueueSnapshot`. |

#### `com.fairqueue.core.algorithm`
| File | Responsibility |
| :--- | :--- |
| `SchedulingPolicy.java` | Strategy interface for candidate ranking and selection. |
| `AbstractScoringPolicy.java` | Base class implementing candidate scoring, deterministic tie-breaking, and `CandidateScoreBreakdown` construction. |
| `FairQueuePolicy.java` | Full AFAS policy combining normalized Urgency $U(i)$, Aging $A(i)$, and Fairness Debt $F(i)$. |
| `FcfsPolicy.java` | Baseline First-Come, First-Served scheduling by arrival timestamp. |
| `StaticPriorityPolicy.java` | Pure urgency $U(i)$ scheduling baseline. |
| `AgingOnlyPolicy.java` | Combines Urgency $U(i)$ and Aging $A(i)$ without bypass fairness debt. |
| `AgingDebtPolicy.java` | Schedules using Aging $A(i)$ and Fairness Debt $F(i)$ without static urgency dominance. |
| `PriorityCalculator.java` | Authoritative AFAS math (`calculateAfasScore(u, a, f, weightProfile)`). |
| `AgingCalculator.java` | Computes normalized aging $A(i) = \min(1.0, t_{\text{wait}} / T_{\text{sat}})$. |
| `FairnessDebtManager.java` | Centralized postponement debt owner (`incrementOnBypass`, `normalizeDebt`, `clearOnServiceStart`). |
| `PolicySelection.java` | Immutable result pairing selected candidate ID with ordered candidate breakdowns. |

#### `com.fairqueue.core.ahp`
| File | Responsibility |
| :--- | :--- |
| `PairwiseComparisonMatrix.java` | Validates and stores Saaty $n \times n$ reciprocal matrices ($M_{ji} = 1/M_{ij}$). |
| `AhpWeightCalculator.java` | Derives normalized criteria weights via `PRINCIPAL_EIGENVECTOR` or `NORMALIZED_COLUMN_AVERAGE`. |
| `ConsistencyAnalyzer.java` | Computes $\lambda_{\max}$, $CI$, Saaty $RI$, Consistency Ratio $CR$, and `CR >= 0.10` warnings (`ConsistencyReport`). |
| `WeightProfile.java` | Immutable normalized weight triple ($w_U + w_A + w_F = 1.0$) with optional source matrix & consistency report. |
| `WeightPresetCatalog.java` | Built-in presets (`balanced`, `urgencyFocused`, `fairnessFocused`, `waitingTimeFocused`). |

#### `com.fairqueue.core.config`
| File | Responsibility |
| :--- | :--- |
| `QueueProfile.java` | Immutable engine profile bundling urgency, aging, fairness, weights, resource selection, and tie-breaking configs. |
| `AgingPolicyConfig.java` | Configures `agingSaturationTime` ($T_{\text{sat}}$). |
| `FairnessPolicyConfig.java` | Configures `maxDebt` and `incrementStep`. |
| `UrgencyPolicy.java` | Maps domain tier labels to normalized urgency values `[0.0, 1.0]`. |
| `ResourceSelectionPolicy.java` | Strategy interface for choosing one resource among compatible `AVAILABLE` resources. |
| `CapabilitySpecificityFirstPolicy.java` | Prefers the compatible resource with the fewest extra capabilities. |
| `LeastUtilizedCompatiblePolicy.java` | Prefers the compatible resource with lowest cumulative `totalBusyMillis`. |
| `FirstAvailableResourcePolicy.java` | Deterministic ID-ordered compatible resource selection. |
| `TieBreakingPolicy.java` | Enum defining deterministic tie-breaking rules (`URGENCY_THEN_ARRIVAL_THEN_ID`, etc.). |

#### `com.fairqueue.core.model`, `repository`, `integration`, `exception`
| File | Responsibility |
| :--- | :--- |
| `QueueRequest.java`, `ServiceResource.java`, `QueueSnapshot.java` | Immutable domain snapshots for requests, resources, and engine state. |
| `RequestStatus.java`, `ResourceStatus.java` | Lifecycle enums with state-transition validation (`WAITING`→`ASSIGNED`→`SERVING`→`COMPLETED`/`CANCELLED`/`EXPIRED`; `AVAILABLE`/`BUSY`/`OFFLINE`). |
| `AllocationResult.java`, `AllocationOutcome.java` | Result wrapper returned by `allocateNext()`. |
| `AllocationDecisionRecord.java`, `CandidateScoreBreakdown.java`, `BypassedDebtUpdate.java` | Immutable decision audit records capturing all candidate scores, ranks, eligible/ineligible lists, and debt deltas. |
| `QueueTimelineEvent.java`, `QueueEventType.java` | Chronological lifecycle and bypass-debt event records. |
| `QueueRepository.java`, `InMemoryQueueRepository.java` | Repository interface and in-memory backing store used by `DefaultQueueEngine`. |
| `DomainAdapter.java`, `AbstractDomainAdapter.java`, `DomainProfile.java`, `DomainRegistry.java`, `DomainRequestSpec.java`, `DomainResourceSpec.java`, `DomainUrgencyResult.java`, `DomainUrgencyStrategy.java` | Pluggable multi-domain abstraction translating domain categories/tiers into normalized FairQueue requests & resources. |
| `FairQueueException.java`, `InvalidProfileException.java`, `InvalidRequestException.java`, `InvalidStateTransitionException.java`, `ResourceUnavailableException.java` | Domain-specific checked/unchecked exceptions mapped cleanly to HTTP 400/404/409 in the API. |

---

### 3.2 `fairqueue-simulation` — Discrete-Event Simulation, Sweeps, Persistence & Reports

#### Simulation & Experiments (`com.fairqueue.simulation`)
| File | Responsibility |
| :--- | :--- |
| `SimulatedClock.java` | Deterministic virtual `Clock` advancing instantaneously between discrete simulation events. |
| `SimulationWorkload.java`, `SimulationRequestSpec.java` | Immutable workload definitions (initial resources, request arrivals, durations, offline resources). |
| `WorkloadComparisonRunner.java`, `PolicyComparisonTarget.java`, `PolicyComparisonMetrics.java` | Runs identical workloads across multiple policy targets using `SimulatedClock`. |
| `ExperimentRunner.java`, `ExperimentConfig.java`, `ExperimentMode.java`, `ExperimentReport.java` | Runs deterministic or multi-repetition stochastic experiments with cancellation and progress callbacks. |
| `StochasticWorkloadGenerator.java` | Uses deterministic `SplitMix64` PRNG to apply seeded arrival/duration jitter across repetitions. |
| `PolicyRepetitionMetrics.java`, `PolicyExperimentMetrics.java`, `PolicyAggregateMetrics.java`, `MetricAggregateStats.java`, `ResourceAnalytics.java` | Per-repetition, per-policy, and min/max/mean/stdDev aggregate analytics (Wait percentiles, Jain's Index, Starvation, Utilization). |
| `CustomScenario.java`, `ScenarioRequestEntry.java`, `ScenarioResourceEntry.java`, `ScenarioValidator.java`, `ScenarioValidationResult.java` | Authoring model and validator checking capability coverage and domain urgency rules. |

#### Parameter Sweeps & Pareto (`com.fairqueue.simulation.sweep`)
| File | Responsibility |
| :--- | :--- |
| `ParameterSweepConfig.java`, `ParameterSweepType.java`, `WeightCriterion.java` | Configuration for all 6 sweep types (`WEIGHT_SINGLE_VARIABLE`, `WEIGHT_GRID`, `ARRIVAL_LOAD`, `RESOURCE_CAPACITY`, `SERVICE_DURATION`, `COMBINED`). |
| `ParameterSweepValidator.java`, `SweepValidationResult.java`, `InvalidSweepConfigurationException.java`, `ParameterCombination.java` | Validates and expands sweep dimensions (up to 500 combinations). |
| `ParameterSweepRunner.java`, `ParameterSweepReport.java`, `ParameterSweepCombinationResult.java`, `ParameterSweepProgress.java`, `SweepCancelledException.java` | Executes sweeps asynchronously with cooperative cancellation preserving partial results. |
| `WorkloadTransformer.java` | Scales arrival loads, capacities, offline counts, and service durations for each combination. |
| `HeatmapMatrixData.java` | Constructs 2D numeric heatmap matrices in Java for weight grids, load-vs-capacity, and combo-vs-policy views. |
| `ParetoAnalyzer.java`, `ParetoCandidate.java` | Computes multi-objective non-dominated Pareto frontier sets. |
| `ResearchInsightGenerator.java` | Generates automated analytical insights from sweep and Pareto outcomes. |

#### Persistence & Exporters (`persistence` & `report`)
| File | Responsibility |
| :--- | :--- |
| `AtomicFileStore.java`, `JsonCodec.java`, `FairQueueDataStore.java`, `StorageLoadResult.java` | Dependency-free JSON serializer and atomic temp-file/replace store under `<repo>/data/`. |
| `ProfileStorage.java`, `DomainConfigRecord.java`, `StoredWeightProfile.java`, `WeightProfileOrigin.java` | Persists custom/AHP weight profiles and domain configuration overrides. |
| `ScenarioStorage.java`, `ExperimentStorage.java`, `ParameterSweepStorage.java`, `SettingsStorage.java`, `AppSettingsRecord.java` | Persists custom scenarios, experiment reports, research sweeps, and active domain settings. |
| `CsvReportExporter.java`, `PdfReportExporter.java` | Generates RFC-4180 CSV and dependency-free raw PDF 1.4 bytes for experiment reports. |
| `ResearchCsvExporter.java`, `ResearchPdfExporter.java` | Generates multi-combination CSV and raw PDF 1.4 bytes for parameter sweeps. |

---

### 3.3 `fairqueue-application` — UI-Agnostic Application Service & Educational Catalog

| File | Responsibility |
| :--- | :--- |
| `FairQueueApplicationService.java` | Central UI-agnostic facade coordinating `QueueEngine`, persistence, AHP, scenarios, experiments, sweeps, exporters, and `createContentionStressWorkload()`. |
| `PolicyCatalog.java` | Canonical catalog enums (`SchedulingPolicyOption`, `ResourcePolicyOption`) mapping IDs to policy factories. |
| `DomainProfileCatalog.java` | Registers all 4 built-in domain profiles into `DomainRegistry`. |
| `HospitalDomainAdapter.java`, `BankingDomainAdapter.java`, `EducationDomainAdapter.java`, `GovernmentDomainAdapter.java` | Concrete domain adapters defining categories, urgency tier scores, default resources, and sample workloads. |
| `ConceptCatalog.java` | Curated catalog of 13 FairQueue scheduling, fairness, AHP, simulation, and sweep concepts. |
| `SyllabusModule.java`, `JavaConcept.java`, `JavaClassReference.java`, `QuizQuestion.java` | Semester III OOP Java curriculum definitions and interactive quiz metadata. |
| `WebComponentRegistry.java`, `WebComponentDescriptor.java` | Maps interactive UI controls (`data-fq-component`) to REST endpoints, execution steps, Java classes, and source anchors. |
| `SourceExcerptReader.java`, `SourceReference.java` | Path-traversal-safe reader extracting targeted `.java` code snippets from the repository. |

---

### 3.4 `fairqueue-api` — Spring Boot 3.5.16 REST Backend

| File | Responsibility |
| :--- | :--- |
| `FairQueueApiApplication.java` | Spring Boot entry point (`@SpringBootApplication`). |
| `config/FairQueueBeansConfig.java` | Wires `FairQueueApplicationService` (with `fairqueue.data-root` override & clean shutdown) and restricted CORS for Vite (`:5173` / `:4173`). |
| `controller/HealthController.java` | `GET /api/v1/health` service liveness check. |
| `controller/ApplicationController.java` | `GET /status`, `GET /configuration`, `PUT /policies`, `POST /sample`, `POST /reset`. |
| `controller/QueueRequestController.java` | `GET/POST /queue/requests`, `GET /requests/{id}`, `start`, `complete`, `cancel`, `expire`. |
| `controller/ResourceController.java` | `GET/POST /resources`, `GET /availability`, `PUT /{id}/status` (`409` on manual `BUSY`). |
| `controller/AllocationAndTimelineController.java` | `POST /allocations/next` (with `Idempotency-Key`), `GET /allocations/history`, `/{opportunityNumber}`, `GET /timeline/events`. |
| `controller/DomainAndAhpController.java` | `/domains/**`, `/ahp/calculate`, `/weights/profiles/**`, `/weights/apply-ahp`. |
| `controller/SimulationAndScenarioController.java` | `/simulations/workloads`, `/simulations/compare` (enriched with `urgentResponseTimeSeconds` & `jainsFairnessIndex`), `/scenarios/**`. |
| `controller/ExperimentAndResearchController.java` | `/experiments/**`, `/research/sweeps/**`, `/jobs/{jobId}` polling & cancellation, Java 2D heatmap builder, CSV/PDF binary streaming. |
| `controller/ConceptsController.java` | `/concepts/topics`, `/concepts/syllabus`, `/concepts/components`, `/concepts/source`, `/concepts/sandbox/afas`. |
| `dto/ApiDtos.java`, `dto/DtoMapper.java` | Strongly typed request/response Java records and pure core-to-DTO mappers. |
| `error/ApiError.java`, `error/GlobalExceptionHandler.java`, `error/ResourceNotFoundException.java` | Uniform JSON error envelope mapping core/validation exceptions to `400`/`404`/`409`/`500` without leaking stack traces. |
| `service/AsyncJobService.java` | Bounded `ThreadPoolExecutor` managing background experiment & sweep jobs, progress, and partial sweep recovery. |
| `service/IdempotencyCache.java` | Bounded 15-second TTL `LinkedHashMap` cache preventing duplicate `POST /allocations/next` submissions. |
| `service/ResearchMetric.java` | Enum extracting `AVG_WAIT`, `P95_WAIT`, `MAX_WAIT`, `JAINS_INDEX`, `STARVATION`, `THROUGHPUT`, and `UTILIZATION` for Java heatmaps. |
| `test/.../HealthControllerTest.java`, `QueueRequestControllerTest.java`, `FairQueueApiIntegrationTest.java` | Spring Boot `MockMvc` test suites verifying endpoints, idempotency, async jobs, and CSV/PDF exports. |

---

### 3.5 `fairqueue-demo` & `fairqueue-tests` — Legacy JavaFX Desktop App & Integration Suites
- **`fairqueue-demo`**: Legacy JavaFX 24 desktop shell (`Main.java`, `AppLauncher.java`, `ApplicationSession.java`, `PolicyCatalog.java`, `FormattingHelper.java`, 5 `domain/` adapters, 9 `concepts/` classes, 13 `controller/` classes, and 13 `.fxml` views). Kept intact so all desktop smoke tests pass during migration.
- **`fairqueue-tests`**: 12 cross-module JUnit 5 suites (`AhpAndPolicyComparisonWorkflowTest`, `ConcurrencyTest`, `CoreDemoSimulationIntegrationTest`, `DomainAdaptersAndSwitchingTest`, `JavaFxShellSmokeTest`, `Phase3WorkflowIntegrationTest`, `Phase51InteractiveAuditTest`, `Phase52PersistenceResetAndUiTest`, `Phase5WorkflowIntegrationTest`, `Phase6ConceptCompanionIntegrityTest`, `Phase6ResearchLabWorkflowTest`, `SimulatedClockAfasIntegrationTest`).

---

## 4. Frontend File Reference (`fairqueue-frontend`)

```text
fairqueue-frontend/
├── index.html                  # 5-hub sidebar, single-row topbar, companion pill, tour & modal shells
├── package.json                # Vite 6.2 + Apache ECharts 5.6
├── vite.config.js              # Dev server (:5173) + /api proxy to http://localhost:8080
└── src/
    ├── main.js                 # Hash router (11 routes -> 5 hubs), global bootstrap, tooltips & tour init
    ├── api/client.js           # Typed fetch wrapper (/api/v1/**) + binary CSV/PDF blob download helper
    ├── state/store.js          # Global reactive status/config state & topbar telemetry chip updates
    ├── styles/main.css         # Royal Blue/White/Maroon palette, slim scrollbars, fixed tooltip & tour CSS
    ├── components/
    │   ├── charts.js           # Apache ECharts lifecycle & ResizeObserver auto-resize helper
    │   ├── companion.js        # Collapsible/draggable Java Concept Companion + capture-phase Inspect Target
    │   ├── subnav.js           # Shared horizontal hub tab bars (AUDIT_TABS, CONFIG_TABS, LAB_TABS)
    │   ├── tour.js             # Per-page interactive spotlight tour definitions for all 11 workspaces
    │   └── ui.js               # Global unclipped floating tooltip engine, toast pills, modals, formatters
    └── workspaces/
        ├── commandCentre.js        # Live Demo: 1-click domain switch, Allocate Next, tabs, request/resource modals
        ├── allocationExplorer.js   # Decision Audit: opportunity selector, clean score breakdown table
        ├── fairnessTimeline.js     # Event Timeline: per-request chronological QueueTimelineEvent viewer
        ├── domainExplorer.js       # Domains & AHP: 4 domain cards, urgency tiers, default resources, overrides
        ├── ahpPolicyStudio.js      # AHP Studio: Saaty 1-9 sliders, 3x3 matrix, CR check, weight CRUD
        ├── policyComparison.js     # Policy Comparison: Urgent/Avg/Max Wait, Util%, Jain's Index & AFAS callout
        ├── experimentLab.js        # Experiment Lab: Contention Stress default, async job progress, Urgent Wait
        ├── experimentReports.js    # Reports: saved & transient drill-down reports + CSV/PDF export buttons
        ├── scenarioBuilder.js      # Scenarios: custom workload editor, Java validation & CRUD
        ├── advancedResearchLab.js  # Parameter Sweeps: 6 sweep types, 2D heatmaps & Pareto scatter plot
        └── conceptExplorer.js      # Concepts & Code: Step 1-4 AFAS calculator, 13 concept cards, Java source
```

---

## 5. Algorithms & Mathematical Models

### 5.1 Adaptive Fair Allocation & Scheduling (AFAS)
At each allocation opportunity, `DefaultQueueEngine` filters `WAITING` requests that have at least one compatible `AVAILABLE` resource (`request.requiredCapabilities ⊆ resource.capabilities`). Each eligible candidate $i$ is scored by:

$$S(i) = w_U \cdot U(i) + w_A \cdot A(i) + w_F \cdot F(i)$$

- **Centralized Fairness Debt**: Owned by `FairnessDebtManager` in `fairqueue-core`. Each bypassed eligible request increments its `fairnessDebt` by `debtIncrementStep` (capped at `maxDebt`), and resets to `0` on `startService()`.

### 5.2 All 5 Scheduling Policies & 3 Resource Selection Strategies
- **Scheduling Policies**: `FAIRQUEUE_AFAS` ($w_U U + w_A A + w_F F$), `FCFS` (arrival time), `STATIC_PRIORITY` ($U$ only), `AGING_ONLY` ($w_U U + w_A A$), `AGING_DEBT` ($A$ + $F$).
- **Resource Strategies**: `CAPABILITY_SPECIFICITY` (fewest extra capabilities), `LEAST_UTILIZED` (lowest `totalBusyMillis`), `FIRST_AVAILABLE` (deterministic ID order).

### 5.3 Why FairQueue AFAS Beats FCFS & Static Priority
- **vs. FCFS**: FCFS ignores urgency—an acute emergency ($U = 0.95$) arriving behind routine tasks ($U = 0.10$) waits behind them, inflating **Urgent Wait**. AFAS serves urgent requests immediately while maintaining higher **Resource Utilization** (e.g., `97.1%` vs `92.7%` on Contention Stress).
- **vs. Static Priority**: Static Priority starves low-urgency requests indefinitely under continuous urgent load. AFAS pairs **Aging $A(i)$** + **Fairness Debt $F(i)$** so bypassed requests steadily gain score and are guaranteed eventual service.

### 5.4 Analytic Hierarchy Process (AHP) & Research Analytics
- **AHP (`AhpWeightCalculator` & `ConsistencyAnalyzer`)**: Converts Saaty $1\text{--}9$ pairwise judgments into normalized weights via `PRINCIPAL_EIGENVECTOR` or `NORMALIZED_COLUMN_AVERAGE`, and computes $\lambda_{\max}$, $CI = (\lambda_{\max} - 3)/2$, and $CR = CI / 0.58$ (warning if $CR \ge 0.10$).
- **Jain's Fairness Index**: $J(x_1,\dots,x_k) = \frac{(\sum x_i)^2}{k \sum x_i^2} \in [1/k, 1]$.
- **Pareto Frontier (`ParetoAnalyzer`)**: Identifies non-dominated configurations balancing low waiting times/starvation against high fairness/throughput.

---

## 6. Complete Variable, Parameter & Metric Dictionary

### AFAS & Queue Engine Variables
| Symbol | API / Java Field | Type / Range | Description |
| :--- | :--- | :--- | :--- |
| $U(i)$ | `normalizedUrgency` | `double` $[0.0, 1.0]$ | Normalized urgency score from domain rules or manual input. |
| $A(i)$ | `agingPreview` / `agingValue` | `double` $[0.0, 1.0]$ | $\min(1.0,\ \text{waitingSeconds} / T_{\text{sat}})$. |
| $F(i)$ | `fairnessDebtValue` | `double` $[0.0, 1.0]$ | $\min(1.0,\ \text{fairnessDebt} / \text{maxDebt})$. |
| — | `fairnessDebt` / `rawDebtAtDecision` | `int` $[0, \text{maxDebt}]$ | Integer bypass count while eligible and `WAITING`. |
| $w_U, w_A, w_F$ | `urgencyWeight`, `agingWeight`, `fairnessDebtWeight` | `double` $[0.0, 1.0]$ | Criteria weights summing to `1.0`. |
| $S(i)$ | `finalScore` | `double` $[0.0, 1.0]$ | Composite AFAS score: $w_U U(i) + w_A A(i) + w_F F(i)$. |
| $T_{\text{sat}}$ | `agingSaturationSeconds` | `long` $\ge 1$ | Seconds of waiting after which $A(i)$ reaches `1.0`. |
| — | `maxDebt`, `debtIncrementStep` | `int` $\ge 1$ | Cap and per-bypass increment for fairness debt. |

### AHP, Simulation & Output Metrics
| Field | Type / Unit | Description |
| :--- | :--- | :--- |
| `urgencyVsAging`, `urgencyVsFairnessDebt`, `agingVsFairnessDebt` | `double` $[1/9, 9]$ | Saaty pairwise preference ratios. |
| `lambdaMax`, `consistencyIndex`, `randomIndex`, `consistencyRatio` | `double` | AHP consistency diagnostics ($RI = 0.58$ for $n=3$; `warningTriggered` when $CR \ge 0.10$). |
| `mode`, `repetitions`, `randomSeed` | enum, `1..200`, `long` | `DETERMINISTIC` or `SEEDED_STOCHASTIC` (`SplitMix64` RNG). |
| `urgentThreshold`, `starvationThresholdSeconds` | `0.75`, `300s` | Thresholds for `urgentResponseTimeSeconds` and `starvationCount`. |
| `arrivalVariationRatio`, `durationVariationRatio` | `double` $[0.0, 0.90]$ | Relative stochastic jitter applied to arrivals and service durations. |
| `urgentResponseTimeSeconds` | seconds | Mean wait time for urgent requests ($U(i) \ge \text{urgentThreshold}$). |
| `averageWaitingSeconds`, `medianWaitingSeconds`, `p95WaitingSeconds`, `maxWaitingSeconds` | seconds | Mean, 50th percentile, 95th percentile, and worst-case wait times. |
| `jainsFairnessIndex` | $[1/k, 1.0]$ | Wait-time fairness across requests (`1.0` = perfectly uniform). |
| `resourceUtilizationRatio`, `availableCapacityUtilizationRatio` | $[0.0, 1.0]$ | Fraction of resource-time spent `BUSY`. |
| `totalBypasses`, `totalDebtAccrued`, `starvationCount`, `throughputPerHour` | count / req/hr | Contention bypasses, accrued debt, starved requests, and hourly throughput. |

---

## 7. Running, Building & Testing

### Prerequisites
- **Java 24** (`JAVA_HOME` configured)
- **Node.js 20+** and **npm**

### 1. Run Full Maven Reactor Test Suite (All 7 Modules)
```powershell
.\mvnw.cmd test
```

### 2. Start the Java REST API (`http://localhost:8080`)
```powershell
.\mvnw.cmd -pl fairqueue-core,fairqueue-simulation,fairqueue-application install -DskipTests
.\mvnw.cmd -f fairqueue-api\pom.xml spring-boot:run
```

### 3. Start the Web Frontend (`http://localhost:5173`)
```powershell
cd fairqueue-frontend
npm install
npm run dev
```

### 4. Production Frontend Build
```powershell
cd fairqueue-frontend
npm run build
```

---

## 8. REST API Reference
See [API_CONTRACT.md](API_CONTRACT.md) for the complete `/api/v1` endpoint specification, request/response DTOs, and `ApiError` envelope details.
