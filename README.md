# FairQueue — Adaptive Fair Allocation & Scheduling Platform

**FairQueue** is a multi-domain scheduling, resource allocation, and fairness research platform built on **Java 24**, **Spring Boot 3.5.x**, and a responsive **HTML5 / CSS3 / Vanilla ES Modules** web application powered by **Vite** and **Apache ECharts**.

It demonstrates how **Adaptive Fair Allocation & Scheduling (AFAS)** prevents starvation of lower-urgency requests under heavy contention while maintaining strict resource capability compatibility, reproducible discrete-event simulation, and transparent decision auditing.

---

## 1. Website Overview & User Experience

The FairQueue web application (`fairqueue-frontend`) is designed as an **operations-grade, responsive single-page application (SPA)** using hash-based routing (`#/command-centre`, `#/allocation-explorer`, etc.) and communicating exclusively with the Java REST API (`/api/v1/**`) so that all scheduling math, AHP calculations, simulations, and JSON persistence remain 100% authoritative in Java.

### Key Website Features
- **Responsive Shell & Collapsible Navigation**:
  - Desktop sticky sidebar (`248px`) grouped into **Operations**, **Policy & Domains**, **Research & Simulation**, and **Curriculum**, paired with a slide-over drawer (`#sidebar-toggle-btn`) for tablets and mobile screens (`<= 860px`).
  - Live **Java Engine Connected** status indicator in the sidebar footer polling `/api/v1/health` and `/api/v1/application/status`.
- **Sticky Telemetry Topbar**:
  - Displays live **Active Domain**, **Active Scheduling Policy**, and **AFAS Weights (`wU / wA / wF`)** in tabular monospace (`JetBrains Mono`).
  - Includes **`↻ Refresh`** (re-syncs live waiting times and aging previews with Java `Clock.systemUTC()`), **`? Page Tour`**, and **`⚙ Java Companion`**.
- **Per-Page Interactive Guided Tours (`src/components/tour.js`)**:
  - Available on **all 11 workspaces** via the **`? Page Tour`** button in the topbar.
  - Spotlights key controls on the active page, explains what each section does in plain language and how it connects to the Java engine, and supports `Back`, `Next`, `Finish`, and `Esc` keyboard dismissal.
- **3-Step Quick Start & Progressive Disclosure**:
  - When the operational queue is empty, **Command Centre** presents a non-intrusive 3-step Quick Start banner (`1. Load Domain Sample` → `2. Allocate Next` → `3. Open Allocation Explorer`).
  - Request and Resource registration forms collapse behind **`+ Add Request / Resource`** so the live queue and telemetry remain uncluttered.
- **Collapsible Java Concept Companion (`src/components/companion.js`)**:
  - Starts minimized as a compact floating **`JAVA Concept Companion`** pill in the bottom-right corner (`#companion-pill`) so it never obscures forms.
  - Expands into a draggable panel with **`Inspect Target`** (a document capture-phase inspector that highlights `[data-fq-component]` controls and explains their Java classes, execution flow, and live `.java` source-code excerpts without triggering API mutations) plus quick-check quizzes.
  - Includes **`−` (Minimize)** and **`×` (Close)** controls to collapse back to the pill at any time.
- **Interactive Data Visualizations (`src/components/charts.js`)**:
  - Powered by **Apache ECharts 5** with `ResizeObserver` auto-resizing for:
    - AHP weight breakdown donut charts
    - Policy comparison bar charts (Average Wait, Max Wait, Bypasses, Max Fairness Debt)
    - Experiment Lab multi-axis Wait vs. Jain's Fairness Index charts
    - 2D Parameter Sweep Heatmaps (`HeatmapMatrixData` computed in Java)
    - Pareto Frontier scatter plots (Pareto-efficient vs. dominated configurations)

---

## 2. Core Concepts & Mathematical Model

### Adaptive Fair Allocation & Scheduling (AFAS)
At each allocation opportunity, `DefaultQueueEngine` evaluates every eligible `WAITING` request $i$ that has at least one compatible `AVAILABLE` resource using the linear weighted AFAS score:

$$S(i) = w_U \cdot U(i) + w_A \cdot A(i) + w_F \cdot F(i)$$

Where:
- **$U(i) \in [0, 1]$ — Normalized Urgency**: Computed deterministically by domain-specific `DomainAdapter` rules (Healthcare triage tiers, Banking priority tiers, Education advising tiers, Government citizen services).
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

## 3. All 11 Website Workspaces

| # | Workspace | Route | What You Can Do |
| :-: | :--- | :--- | :--- |
| 1 | **Command Centre** | `#/command-centre` | View live KPIs, switch policies/strategies, load domain samples, register requests/resources, run `Allocate Next` (with `Idempotency-Key` protection), and step requests through `Start` → `Complete` / `Cancel` / `Expire`. |
| 2 | **Allocation Explorer** | `#/allocation-explorer` | Audit every `AllocationDecisionRecord`: candidate rank, $U(i)$, $A(i)$, $F(i)$, weights, final score, bypassed debt updates, and ineligibility reasons. |
| 3 | **Fairness Timeline** | `#/fairness-timeline` | Filter by request and inspect chronological `QueueTimelineEvent` records from arrival to terminal state. |
| 4 | **Domain Explorer** | `#/domain-explorer` | Inspect Healthcare, Banking, Education, and Government profiles, urgency mappings, default resources, and persist custom domain overrides. |
| 5 | **AHP Policy Studio** | `#/ahp-policy-studio` | Configure Saaty $1\text{--}9$ pairwise comparisons, inspect the $3\times 3$ reciprocal matrix and Consistency Ratio, and save/duplicate/rename/delete/apply weight profiles. |
| 6 | **Policy Comparison** | `#/policy-comparison` | Run identical-workload simulations across all 5 policies (plus an optional extra weight profile) with ECharts comparison charts. |
| 7 | **Scenario Builder** | `#/scenario-builder` | Author, validate against Java domain rules, duplicate, and persist `CustomScenario` workloads. |
| 8 | **Experiment Lab** | `#/experiment-lab` | Launch asynchronous deterministic or stochastic multi-repetition experiments with live progress polling, cancellation, and CSV/PDF export. |
| 9 | **Experiment Reports** | `#/experiment-reports` | Browse saved `ExperimentReport`s or transient drill-down reports from the Research Lab and download Java-generated CSV and PDF 1.4 files. |
| 10 | **Advanced Research Lab** | `#/advanced-research-lab` | Preview and run 6 parameter sweep types, inspect Java-computed 2D heatmaps and Pareto frontier scatter plots, and drill into any combination. |
| 11 | **Concept Explorer** | `#/concept-explorer` | Search all 13 FairQueue concepts, filter Java OOP syllabus modules, read live `.java` source excerpts, and test scores in the AFAS Sandbox. |

---

## 4. Architecture & Project Structure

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
├── index.html                  # App shell, sidebar, topbar, companion pill & tour modal
├── package.json                # Vite 6 + ECharts 5
├── vite.config.js              # Dev server (:5173) + /api proxy to :8080
└── src/
    ├── main.js                 # Hash router, global bootstrap, topbar & tour wiring
    ├── api/client.js           # Typed fetch wrapper + binary CSV/PDF download helper
    ├── state/store.js          # Global reactive state & topbar telemetry sync
    ├── styles/main.css         # Responsive SaaS design system, badges, tour & companion CSS
    ├── components/
    │   ├── charts.js           # Apache ECharts lifecycle & ResizeObserver wrapper
    │   ├── companion.js        # Collapsible/draggable Java Concept Companion + Inspect Target
    │   ├── tour.js             # Per-page interactive guided tour for all 11 workspaces
    │   └── ui.js               # Toast notifications, modal dialog, formatters, XSS escaping
    └── workspaces/             # 11 modular ES workspace views
```

---

## 5. Running & Testing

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

## 6. REST API Reference
See [API_CONTRACT.md](API_CONTRACT.md) for the complete `/api/v1` endpoint specification, request/response DTOs, and error envelope (`ApiError`) details.
