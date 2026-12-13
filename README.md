# FairQueue — Adaptive Fair Allocation & Scheduling Platform

**FairQueue** is a multi-domain scheduling, resource allocation, and fairness research platform built on **Java 24**, **Spring Boot 3.5.x**, and a responsive **HTML5 / CSS3 / Vanilla ES Modules** web application powered by **Vite 6** and **Apache ECharts 5**.

It demonstrates how **Adaptive Fair Allocation & Scheduling (AFAS)** prevents starvation of lower-urgency requests under heavy contention while maintaining strict resource capability compatibility, reproducible discrete-event simulation, and transparent decision auditing.

---

## Table of Contents
1. [Website Navigation & Features](#1-website-navigation--features)
2. [Algorithms & Mathematical Models](#2-algorithms--mathematical-models)
3. [Complete Variable, Parameter & Metric Dictionary](#3-complete-variable-parameter--metric-dictionary)
4. [All 5 Demo Hubs & 11 Workspaces](#4-all-5-demo-hubs--11-workspaces)
5. [Architecture & Project Structure](#5-architecture--project-structure)
6. [Running, Building & Testing](#6-running-building--testing)
7. [REST API Reference](#7-rest-api-reference)

---

## 1. Website Navigation & Features

The FairQueue web application (`fairqueue-frontend`) is a single-page application (SPA) organized into **5 demo-ready sidebar hubs** (while preserving all 11 hash routes) and backed 100% by the Java REST API (`/api/v1/**`). All scheduling math, AHP eigenvector calculations, discrete-event simulations, Pareto dominance checks, and atomic JSON file persistence execute exclusively in Java.

### Core UI & UX Features
- **5-Hub Streamlined Sidebar (`index.html`, `src/main.js`)**:
  1. **Live Demo** (`#/command-centre`) — Operational queue, 1-click domain switcher, `Allocate Next`, resource toggles, and request lifecycle actions.
  2. **Decision Audit** (`#/allocation-explorer` & `#/fairness-timeline`) — Tabbed view of candidate score breakdowns and chronological request event logs.
  3. **Domains & AHP** (`#/domain-explorer` & `#/ahp-policy-studio`) — Tabbed view of domain profiles/overrides and Saaty AHP weight studio.
  4. **Benchmarks & Lab** (`#/policy-comparison`, `#/experiment-lab`, `#/experiment-reports`, `#/scenario-builder`, `#/advanced-research-lab`) — Tabbed evaluation suite for policy comparisons, async experiments, CSV/PDF reports, custom scenarios, and 2D parameter sweeps.
  5. **Concepts & Code** (`#/concept-explorer`) — AFAS score sandbox, 13 core concepts, Java OOP syllabus, and live `.java` source excerpts.
- **Sticky Telemetry Topbar**: Displays live **Active Domain**, **Active Policy**, **AFAS Weights (`wU/wA/wF`)**, **`↻ Refresh`** (re-syncs live waiting times and aging previews with Java `Clock.systemUTC()`), and **`? Tour`**.
- **Per-Page Interactive Guided Tours (`src/components/tour.js`)**: Available via **`? Tour`** on every page; spotlights key controls, explains the underlying Java logic in plain language, and supports `Back`, `Next`, `Finish`, and `Esc`.
- **3-Step Quick Start & Modal Forms (`src/workspaces/commandCentre.js`)**: Shows a 3-step onboarding strip when the queue is empty (`Load Sample` → `Allocate Next` → `Decision Audit`) and uses clean modals for `+ Request` and `+ Resource`.
- **Idempotent Allocation (`IdempotencyCache.java`)**: `Allocate Next →` sends a unique `Idempotency-Key` header and disables the button while in-flight so accidental double-clicks cannot trigger duplicate allocations.
- **Collapsible Java Concept Companion (`src/components/companion.js`)**: Starts minimized as a bottom-right **`JAVA Concept Companion`** pill (`#companion-pill`). Expands into a draggable panel with **`Inspect Target`** (capture-phase DOM inspector for `[data-fq-component]` elements), live `.java` source excerpts, and quick-check quizzes, plus `−` (minimize) and `×` (close) controls.
- **Interactive Visualizations (`src/components/charts.js`)**: Apache ECharts 5 bar charts, donut charts, multi-axis Wait vs. Jain's Index charts, 2D parameter sweep heatmaps, and Pareto frontier scatter plots.
- **Java-Generated CSV & PDF Exports**: Downloads real `text/csv` and raw PDF 1.4 (`application/pdf`) reports for both saved and transient drill-down results.

---

## 2. Algorithms & Mathematical Models

### 2.1 Adaptive Fair Allocation & Scheduling (AFAS)
At each allocation opportunity, `DefaultQueueEngine` (`ReentrantLock`-guarded) filters `WAITING` requests that have at least one compatible `AVAILABLE` resource (`CompatibilityEvaluator`: `request.requiredCapabilities ⊆ resource.capabilities`). Each eligible candidate $i$ is scored by:

$$S(i) = w_U \cdot U(i) + w_A \cdot A(i) + w_F \cdot F(i)$$

- **Tie-Breaking**: Deterministic arrival order / request ID tie-breaking (`TieBreakingPolicy`) when two candidates have equal scores.
- **Centralized Fairness Debt**: Owned by `FairnessDebtManager` in `fairqueue-core`. Whenever an eligible `WAITING` request is bypassed in favor of another candidate during `allocateNext()`, its integer `fairnessDebt` increases by `debtIncrementStep` (capped at `maxDebt`). When `startService()` is called, `fairnessDebt` resets to `0`.

### 2.2 All 5 Scheduling Policies
| Policy ID | Name | Scoring / Selection Rule | Starvation Risk |
| :--- | :--- | :--- | :--- |
| `FAIRQUEUE_AFAS` | FairQueue AFAS | $S(i) = w_U U(i) + w_A A(i) + w_F F(i)$ | Low (bounded by aging + bypass debt) |
| `FCFS` | First Come First Served | Earliest `arrivalTimestamp` first | None (ignores urgency) |
| `STATIC_PRIORITY` | Static Priority | Highest $U(i)$ only | High for low-$U$ requests under contention |
| `AGING_ONLY` | Aging Only | Combines $U(i)$ and $A(i)$ without bypass debt | Moderate under bursty high-$U$ arrivals |
| `AGING_DEBT` | Aging + Fairness Debt | Combines $A(i)$ and $F(i)$ without static $U(i)$ | Very low |

### 2.3 All 3 Resource Selection Strategies
Given the set of `AVAILABLE` resources compatible with the winning request:
1. `CAPABILITY_SPECIFICITY` (**Capability Specificity First**): Selects the compatible resource with the **fewest total capabilities** (minimizing over-qualification so specialized resources stay available for specialized requests).
2. `LEAST_UTILIZED` (**Least Utilized Compatible**): Selects the compatible resource with the lowest `totalBusyMillis` to balance wear/load.
3. `FIRST_AVAILABLE` (**First Available Compatible**): Deterministic ID-sorted selection.

### 2.4 Analytic Hierarchy Process (AHP) & Consistency Check
Given user pairwise comparisons $a_{UA}$ (`urgencyVsAging`), $a_{UF}$ (`urgencyVsFairnessDebt`), and $a_{AF}$ (`agingVsFairnessDebt`) on Saaty's $1\text{--}9$ scale, Java constructs the $3\times 3$ reciprocal matrix $M$ where $M_{ji} = 1 / M_{ij}$ and $M_{ii} = 1$.

- **Weight Derivation (`AhpWeightCalculator`)**:
  - `PRINCIPAL_EIGENVECTOR`: Power-iteration approximation of the dominant eigenvector normalized so $w_U + w_A + w_F = 1.0$.
  - `NORMALIZED_COLUMN_AVERAGE`: Column-sum normalization followed by row averaging.
- **Consistency Analysis (`ConsistencyAnalyzer`)**:
  $$\lambda_{\max} = \frac{1}{n}\sum_{i=1}^{n}\frac{(M \mathbf{w})_i}{w_i}, \qquad CI = \frac{\lambda_{\max} - n}{n - 1}, \qquad CR = \frac{CI}{RI}$$
  For $n = 3$, Saaty's Random Index is $RI = 0.58$. If $CR \ge 0.10$ (`warningThreshold`), a consistency warning is triggered and explicit acknowledgement (`acknowledgeInconsistency = true`) is required before saving or applying.

### 2.5 Fairness & Research Analytics
- **Jain's Fairness Index**: Measures how evenly waiting times $\{x_1, \dots, x_k\}$ are distributed across requests:
  $$J(x_1, \dots, x_k) = \frac{\left(\sum_{i=1}^{k} x_i\right)^2}{k \cdot \sum_{i=1}^{k} x_i^2} \in \left[\frac{1}{k},\ 1\right]$$
  Values closer to $1.0$ indicate more uniform waiting times.
- **Stochastic Simulation (`SEEDED_STOCHASTIC`)**: Uses deterministic `SplitMix64` PRNG seeded by `randomSeed + repetitionIndex` to perturb inter-arrival offsets by `±arrivalVariationRatio` and service durations by `±durationVariationRatio`.
- **Pareto Frontier (`ParetoAnalyzer`)**: Evaluates each `(combination, policy)` candidate across multiple objectives (minimizing `averageWaitingSeconds`, `p95WaitingSeconds`, `starvationCount`; maximizing `jainsFairnessIndex`, and optionally `throughputPerHour`). Non-dominated solutions are marked `paretoEfficient = true`.

---

## 3. Complete Variable, Parameter & Metric Dictionary

### 3.1 AFAS & Queue Engine Variables
| Symbol | API / Java Field | Type / Range | Description |
| :--- | :--- | :--- | :--- |
| $U(i)$ | `normalizedUrgency` | `double` $[0.0, 1.0]$ | Normalized urgency score assigned to request $i$ (directly or via `DomainAdapter`). |
| $A(i)$ | `agingPreview` / `agingValue` | `double` $[0.0, 1.0]$ | Normalized waiting-time factor: $\min(1.0,\ \text{waitingSeconds} / T_{\text{sat}})$. |
| $F(i)$ | `fairnessDebtValue` | `double` $[0.0, 1.0]$ | Normalized fairness debt: $\min(1.0,\ \text{fairnessDebt} / \text{maxDebt})$. |
| — | `fairnessDebt` / `rawDebtAtDecision` | `int` $[0, \text{maxDebt}]$ | Raw integer bypass count accrued while eligible and `WAITING`. |
| $w_U$ | `urgencyWeight` | `double` $[0.0, 1.0]$ | Weight applied to urgency $U(i)$. |
| $w_A$ | `agingWeight` | `double` $[0.0, 1.0]$ | Weight applied to aging $A(i)$. |
| $w_F$ | `fairnessDebtWeight` | `double` $[0.0, 1.0]$ | Weight applied to fairness debt $F(i)$. Constraint: $w_U + w_A + w_F = 1.0$. |
| $S(i)$ | `finalScore` | `double` $[0.0, 1.0]$ | Composite AFAS score: $w_U U(i) + w_A A(i) + w_F F(i)$. |
| $T_{\text{sat}}$ | `agingSaturationSeconds` | `long` $\ge 1$ (default `300` or domain-specific) | Seconds of waiting after which $A(i)$ saturates at $1.0$. |
| — | `maxDebt` | `int` $\ge 1$ (default `5` or domain-specific) | Maximum raw fairness debt cap. |
| — | `debtIncrementStep` | `int` $\ge 1$ (default `1`) | Debt added to each bypassed eligible candidate per `allocateNext()`. |

### 3.2 Request & Resource Lifecycle Variables
| API / Java Field | Type / Values | Description |
| :--- | :--- | :--- |
| `requestId` | `String` | Unique request identifier (e.g., `PAT-001`, `REQ-001`). |
| `serviceCategory` | `String` | Domain service category (e.g., `EMERGENCY_DEPT`, `TRIAGE`, `GENERAL`). |
| `requiredCapabilities` | `Set<String>` | Capabilities a resource must possess to serve this request. |
| `status` (Request) | `WAITING`, `ASSIGNED`, `SERVING`, `COMPLETED`, `CANCELLED`, `EXPIRED` | Strict state machine enforced by `RequestStatus`. |
| `waitingSeconds` | `double` | Elapsed seconds since `arrivalTimestamp` (until assignment or terminal state). |
| `resourceId` | `String` | Unique service resource identifier (e.g., `MED-ER-01`, `RES-01`). |
| `capabilities` | `Set<String>` | Capabilities provided by the resource. |
| `status` (Resource) | `AVAILABLE`, `BUSY`, `OFFLINE` | `BUSY` is engine-managed only (manual `PUT` to `BUSY` returns `409 Conflict`). |
| `completedCount` | `long` | Total requests completed by this resource. |
| `totalBusyMillis` | `long` | Cumulative service time in milliseconds. |

### 3.3 AHP Variables
| API / Java Field | Type / Range | Description |
| :--- | :--- | :--- |
| `urgencyVsAging` | `double` $[1/9, 9]$ | Saaty pairwise preference of Urgency over Aging. |
| `urgencyVsFairnessDebt` | `double` $[1/9, 9]$ | Saaty pairwise preference of Urgency over Fairness Debt. |
| `agingVsFairnessDebt` | `double` $[1/9, 9]$ | Saaty pairwise preference of Aging over Fairness Debt. |
| `method` | `PRINCIPAL_EIGENVECTOR` \| `NORMALIZED_COLUMN_AVERAGE` | Eigenvector calculation method. |
| `lambdaMax` ($\lambda_{\max}$) | `double` | Principal eigenvalue of the $3\times 3$ pairwise matrix. |
| `consistencyIndex` ($CI$) | `double` | $(\lambda_{\max} - 3) / 2$. |
| `randomIndex` ($RI$) | `double` (`0.58` for $n=3$) | Saaty Random Index baseline. |
| `consistencyRatio` ($CR$) | `double` | $CI / RI$. |
| `warningTriggered` | `boolean` | `true` when $CR \ge 0.10$. |
| `acknowledgeInconsistency` | `boolean` | Must be `true` to save/apply weights when `warningTriggered == true`. |

### 3.4 Experiment & Parameter Sweep Variables
| API / Java Field | Type / Default | Description |
| :--- | :--- | :--- |
| `mode` | `DETERMINISTIC` \| `SEEDED_STOCHASTIC` | Simulation execution mode. |
| `repetitions` | `int` ($1\text{--}200$) | Number of simulation repetitions per policy. |
| `randomSeed` | `long` (default `42`) | Base seed for reproducible `SplitMix64` RNG. |
| `urgentThreshold` | `double` $[0.0, 1.0]$ (default `0.75`) | Cutoff defining "urgent" requests for `urgentResponseTimeSeconds`. |
| `starvationThresholdSeconds` | `long` (default `300`) | Wait duration beyond which a request counts toward `starvationCount`. |
| `arrivalVariationRatio` | `double` $[0.0, 0.90]$ | Relative jitter applied to request arrival times in stochastic mode. |
| `durationVariationRatio` | `double` $[0.0, 0.90]$ | Relative jitter applied to service durations in stochastic mode. |
| `sweepType` | `WEIGHT_SINGLE_VARIABLE`, `WEIGHT_GRID`, `ARRIVAL_LOAD`, `RESOURCE_CAPACITY`, `SERVICE_DURATION`, `COMBINED` | Parameter sweep dimension mode. |
| `maxCombinations` | `int` ($1\text{--}500$, default `120`) | Safety cap on expanded sweep combinations. |
| `includeThroughputInPareto` | `boolean` | Whether `throughputPerHour` is included as a Pareto objective. |

### 3.5 Output & Analytics Metrics
| API / Java Field | Unit | Description |
| :--- | :--- | :--- |
| `averageWaitingSeconds` | seconds | Mean waiting time across requests. |
| `medianWaitingSeconds` | seconds | 50th percentile waiting time. |
| `p95WaitingSeconds` | seconds | 95th percentile waiting time. |
| `maxWaitingSeconds` | seconds | Worst-case (maximum) waiting time observed. |
| `averageTurnaroundSeconds` | seconds | Mean total time from arrival to completion. |
| `throughputPerHour` | req/hr | Completed requests extrapolated per hour of simulation span. |
| `resourceUtilizationRatio` | $[0, 1]$ | Fraction of total resource-time spent `BUSY`. |
| `availableCapacityUtilizationRatio` | $[0, 1]$ | Fraction of non-offline (`AVAILABLE`/`BUSY`) capacity utilized. |
| `urgentResponseTimeSeconds` | seconds | Mean wait time for requests with $U(i) \ge \text{urgentThreshold}$. |
| `starvationCount` | count | Number of requests exceeding `starvationThresholdSeconds`. |
| `jainsFairnessIndex` | $[1/k, 1]$ | Fairness of waiting-time distribution across requests. |
| `totalBypasses` | count | Total times eligible requests were bypassed across all opportunities. |
| `totalDebtAccrued` | count | Cumulative fairness debt incremented across the run. |
| `compatibilityFailureCount` | count | Requests that could not match any resource capability. |

---

## 4. All 5 Demo Hubs & 11 Workspaces

| Hub | Workspace | Route | Purpose |
| :--- | :--- | :--- | :--- |
| **1. Live Demo** | Command Centre | `#/command-centre` | 1-click domain switcher, `Allocate Next`, modals for `+ Request` / `+ Resource`, tabbed Queue / Resources / Policy & Settings / Activity. |
| **2. Decision Audit** | Allocation Explorer | `#/allocation-explorer` | Inspect every `AllocationDecisionRecord`, candidate ranks, $U/A/F$ breakdown, bypassed debt updates, and ineligibility reasons. |
| **2. Decision Audit** | Fairness Timeline | `#/fairness-timeline` | Per-request chronological `QueueTimelineEvent` viewer. |
| **3. Domains & AHP** | Domain Explorer | `#/domain-explorer` | Switch Healthcare, Banking, Education, or Government profiles and persist domain parameter overrides. |
| **3. Domains & AHP** | AHP Policy Studio | `#/ahp-policy-studio` | Saaty $1\text{--}9$ pairwise comparisons, $3\times 3$ reciprocal matrix, $CR$ check, and weight profile CRUD. |
| **4. Benchmarks & Lab** | Policy Comparison | `#/policy-comparison` | Identical-workload side-by-side simulation across all 5 policies with ECharts comparison charts. |
| **4. Benchmarks & Lab** | Experiment Lab | `#/experiment-lab` | Run async deterministic/stochastic experiments with progress polling and cancellation. |
| **4. Benchmarks & Lab** | Experiment Reports | `#/experiment-reports` | Inspect saved or transient drill-down reports and export CSV / PDF 1.4. |
| **4. Benchmarks & Lab** | Scenario Builder | `#/scenario-builder` | Author, validate against Java domain rules, duplicate, and persist `CustomScenario`s. |
| **4. Benchmarks & Lab** | Advanced Research Lab | `#/advanced-research-lab` | Configure 6 parameter sweep types, inspect 2D heatmaps & Pareto frontiers, and drill into combinations. |
| **5. Concepts & Code** | Concept Explorer | `#/concept-explorer` | Search 13 FairQueue concepts, filter Java OOP syllabus modules, read live `.java` source excerpts, and test scores in the AFAS Sandbox. |

---

## 5. Architecture & Project Structure

### Multi-Module Maven Reactor (Java 24)
| Module | Role |
| :--- | :--- |
| `fairqueue-core` | Zero-dependency core engine (`DefaultQueueEngine` with `ReentrantLock`), policies, AHP math, `FairnessDebtManager`, `DomainRegistry`, operational metrics. |
| `fairqueue-simulation` | Discrete-event simulation (`SimulatedClock`, `WorkloadComparisonRunner`, `ExperimentRunner`, `ParameterSweepRunner`, `ParetoAnalyzer`), atomic JSON persistence (`FairQueueDataStore`), and dependency-free CSV & PDF 1.4 exporters. |
| `fairqueue-application` | UI-agnostic `FairQueueApplicationService`, domain adapters, `PolicyCatalog`, `ConceptCatalog`, `WebComponentRegistry`, and `SourceExcerptReader`. |
| `fairqueue-api` | **Spring Boot 3.5.16** REST API (`/api/v1/**`), bounded `AsyncJobService`, `IdempotencyCache`, `GlobalExceptionHandler`, CORS, and binary CSV/PDF streaming. |
| `fairqueue-demo` | Legacy JavaFX 24 desktop shell (kept intact during migration). |
| `fairqueue-tests` | Cross-module integration & workflow test suites. |

### Frontend Directory Structure (`fairqueue-frontend`)
```text
fairqueue-frontend/
├── index.html                  # 5-hub sidebar, single-row topbar, companion pill & tour modal
├── package.json                # Vite 6 + ECharts 5
├── vite.config.js              # Dev server (:5173) + /api proxy to :8080
└── src/
    ├── main.js                 # Hash router, global bootstrap, topbar & tour wiring
    ├── api/client.js           # Typed fetch wrapper + binary CSV/PDF download helper
    ├── state/store.js          # Global reactive state & topbar telemetry sync
    ├── styles/main.css         # Responsive SaaS design system, tabs, tour & companion CSS
    ├── components/
    │   ├── charts.js           # Apache ECharts lifecycle & ResizeObserver wrapper
    │   ├── companion.js        # Collapsible/draggable Java Concept Companion + Inspect Target
    │   ├── subnav.js           # Shared hub tab navigation bars
    │   ├── tour.js             # Per-page interactive guided tour for all 11 workspaces
    │   └── ui.js               # Toast pills, modal dialog, formatters, XSS escaping
    └── workspaces/             # 11 modular ES workspace views
```

---

## 6. Running, Building & Testing

### Prerequisites
- **Java 24** (`JAVA_HOME` configured)
- **Node.js 20+** and **npm**

### 1. Run Full Maven Test Suite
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

## 7. REST API Reference
See [API_CONTRACT.md](API_CONTRACT.md) for the complete `/api/v1` endpoint specification, request/response DTOs, and error envelope (`ApiError`) details.
