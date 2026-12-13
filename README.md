# FairQueue — Adaptive Fair Allocation & Scheduling Platform

**FairQueue** is a multi-domain scheduling, resource allocation, and fairness research platform built on **Java 24**, **Spring Boot 3.5.x**, and a modern **HTML5 / CSS3 / Vanilla ES Modules** web interface powered by **Vite** and **Apache ECharts**.

It demonstrates how **Adaptive Fair Allocation & Scheduling (AFAS)** prevents starvation of lower-urgency requests under heavy contention while maintaining strict resource capability compatibility, reproducible discrete-event simulation, and transparent decision auditing.

---

## 1. Core Concepts & Mathematical Model

### Adaptive Fair Allocation & Scheduling (AFAS)
At each allocation opportunity, `DefaultQueueEngine` evaluates every eligible `WAITING` request $i$ that has at least one compatible `AVAILABLE` resource using the linear weighted AFAS score:

$$S(i) = w_U \cdot U(i) + w_A \cdot A(i) + w_F \cdot F(i)$$

Where:
- **$U(i) \in [0, 1]$ — Normalized Urgency**: Computed deterministically by domain-specific `DomainAdapter` rules (e.g., Healthcare triage tiers, Banking priority tiers, Education advising tiers, Government citizen services).
- **$A(i) \in [0, 1]$ — Normalized Aging**: Advances linearly with waiting duration $t_{\text{wait}}$ relative to the configured aging saturation window $T_{\text{sat}}$:
  $$A(i) = \min\left(1.0,\ \frac{t_{\text{wait}}(i)}{T_{\text{sat}}}\right)$$
- **$F(i) \in [0, 1]$ — Normalized Fairness Debt**: Centralized postponement compensation owned by `FairnessDebtManager` in `fairqueue-core`. Whenever an eligible `WAITING` request is bypassed in favor of another candidate, its integer debt increases by `incrementStep` (capped at `maxDebt`), and clears to `0` when service starts.
- **Weights ($w_U + w_A + w_F = 1.0$)**: Derived via **Analytic Hierarchy Process (AHP)** pairwise comparisons or selected from normalized presets.

### Supported Scheduling Policies
| Policy | Formula / Behavior | Purpose |
| :--- | :--- | :--- |
| **FairQueue AFAS** | $w_U U(i) + w_A A(i) + w_F F(i)$ | Balanced urgency, waiting-time aging, and anti-starvation debt |
| **FCFS** | Arrival timestamp order | Baseline first-come, first-served |
| **Static Priority** | $U(i)$ only | Pure urgency baseline (susceptible to low-urgency starvation) |
| **Aging Only** | $w_U U(i) + w_A A(i)$ | Urgency + time-based aging without bypass debt |
| **Aging + Fairness Debt** | $A(i)$ and $F(i)$ compensation | Starvation-resistant fair queue without static urgency dominance |

### Resource Selection Strategies
- **Capability Specificity First**: Prefers the compatible `AVAILABLE` resource with the fewest extra capabilities so specialized resources remain free for specialized requests.
- **Least Utilized Compatible**: Balances load across compatible resources by selecting the one with lowest cumulative busy time.
- **First Available Compatible**: Deterministic ID-ordered baseline.

### Analytic Hierarchy Process (AHP) & Consistency Ratio
In the **AHP Policy Studio**, users enter Saaty $1\text{--}9$ pairwise comparisons ($U$ vs $A$, $U$ vs $F$, $A$ vs $F$). The Java `AhpWeightCalculator` and `ConsistencyAnalyzer` compute:
- **Principal Eigenvector** (or Normalized Column Average) weights $(w_U, w_A, w_F)$
- **$\lambda_{\max}$**, **Consistency Index ($CI$)**, and **Consistency Ratio ($CR = CI / RI$)** where $RI = 0.58$ for $n = 3$
- A consistency warning is raised if $CR \ge 0.10$ (requiring explicit acknowledgement before saving or applying).

### Research Analytics & Pareto Frontier
- **Controlled Experiments**: Deterministic (`DETERMINISTIC`) and multi-repetition seeded stochastic (`SEEDED_STOCHASTIC` via `SplitMix64`) runs measuring Average/Median/P95/Max wait, **Jain's Fairness Index**, starvation count, throughput, and capacity utilization.
- **Multi-Dimensional Parameter Sweeps**: 6 sweep types (`WEIGHT_SINGLE_VARIABLE`, `WEIGHT_GRID`, `ARRIVAL_LOAD`, `RESOURCE_CAPACITY`, `SERVICE_DURATION`, `COMBINED`), 2D `HeatmapMatrixData`, and **Pareto Frontier** dominance analysis (`ParetoAnalyzer`).

---

## 2. Architecture & Tech Stack

### Multi-Module Maven Reactor (Java 24)
| Module | Role |
| :--- | :--- |
| `fairqueue-core` | Zero-dependency core engine (`DefaultQueueEngine` with `ReentrantLock`), policies, AHP math, `FairnessDebtManager`, `DomainRegistry`, operational metrics. |
| `fairqueue-simulation` | Discrete-event simulation (`SimulatedClock`, `WorkloadComparisonRunner`, `ExperimentRunner`, `ParameterSweepRunner`, `ParetoAnalyzer`), atomic JSON persistence (`FairQueueDataStore`), and dependency-free CSV & PDF 1.4 exporters. |
| `fairqueue-application` | UI-agnostic `FairQueueApplicationService`, domain adapters (`Healthcare`, `Banking`, `Education`, `Government`), `PolicyCatalog`, `ConceptCatalog`, `WebComponentRegistry`, and `SourceExcerptReader`. |
| `fairqueue-api` | **Spring Boot 3.5.16** REST API (`/api/v1/**`), bounded `AsyncJobService`, `IdempotencyCache` for `Allocate Next`, `GlobalExceptionHandler`, CORS, and binary CSV/PDF streaming. |
| `fairqueue-demo` | Legacy JavaFX 24 desktop shell (kept intact during migration). |
| `fairqueue-tests` | Cross-module integration & workflow test suites. |

### Web Frontend (`fairqueue-frontend`)
- **HTML5 + Modern CSS3 + Vanilla ES Modules** (no heavyweight framework lock-in)
- **Vite 6** dev server (`http://localhost:5173`) with `/api` proxy to `http://localhost:8080`
- **Apache ECharts 5** for interactive bar/line charts, 2D parameter sweep heatmaps, and Pareto scatter plots
- **Per-Page Guided Tours** (`? Page Tour` in the topbar on every page)
- **Collapsible Java Concept Companion**: Starts as a compact bottom-right `JAVA Concept Companion` pill; expands into a draggable inspector with `Inspect Target` mode (capture-phase DOM inspection) and live `.java` source-code excerpts from the repository.

---

## 3. All 11 Workspaces

1. **Command Centre** — Live queue & resource telemetry, 3-step Quick Start, policy/strategy switching, request/resource registration, `Allocate Next`, and lifecycle actions (`Start`, `Complete`, `Cancel`, `Expire`).
2. **Allocation Explorer** — Audit trail of every `AllocationDecisionRecord`, candidate score breakdowns ($w_U U + w_A A + w_F F$), bypassed debt updates, and ineligibility reasons.
3. **Fairness Timeline** — Per-request chronological `QueueTimelineEvent` viewer.
4. **Domain Explorer** — Inspect and switch between Healthcare, Banking, Education, and Government profiles, plus persistent configuration overrides.
5. **AHP Policy Studio** — Saaty $1\text{--}9$ pairwise matrix, $CR$ verification, custom weight creation, and profile CRUD.
6. **Policy Comparison** — Identical-workload side-by-side simulation across all 5 policies.
7. **Scenario Builder** — Author, validate, duplicate, and persist `CustomScenario` workloads.
8. **Experiment Lab** — Configure and run asynchronous deterministic/stochastic experiments with progress polling and cancellation.
9. **Experiment Reports** — View saved or transient drill-down reports and export CSV/PDF.
10. **Advanced Research Lab** — Configure 6 parameter sweep types, inspect 2D heatmaps & Pareto frontiers, and drill into combinations.
11. **Concept Explorer** — Searchable catalog of 13 FairQueue concepts, Java OOP syllabus modules, live `.java` source excerpts, and an interactive AFAS score sandbox.

---

## 4. Running & Testing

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

## 5. REST API Reference
See [API_CONTRACT.md](API_CONTRACT.md) for the complete `/api/v1` endpoint specification, request/response DTOs, and error envelope (`ApiError`) details.
