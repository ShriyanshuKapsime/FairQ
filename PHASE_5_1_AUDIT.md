# FairQueue — Phase 5.1: End-to-End Product Verification & Quality Audit

**Audit Date:** 2026-12-07  
**Auditor:** Antigravity Engineering Audit  
**Baseline Audited:** FairQueue Phases 1–5 (`fairqueue-core`, `fairqueue-simulation`, `fairqueue-demo`, `fairqueue-tests`)  
**Runtime / Build Verified:** JDK 24 (`C:\Program Files\Java\jdk-24`), Maven 3.9.9 wrapper, JavaFX 24.0.1  

---

## 1. Executive Summary

FairQueue implements a working, domain-independent scheduling core (`fairqueue-core`), deterministic discrete-event simulation and JSON persistence (`fairqueue-simulation`), a 10-workspace JavaFX 24 desktop application (`fairqueue-demo`), and an automated cross-module test suite (`fairqueue-tests`). During this Phase 5.1 audit, the entire codebase, POMs, FXML views, stylesheet, exporters, mathematical models, and tests were inspected directly and executed interactively.

**Overall Readiness:** **Solid Phase 1–5 foundation; 4 safe defects fixed during audit; several simulation research metrics and persistence/experiment gaps require targeted completion before Phase 6.**

- **Post-Audit Build & Test Status:** Full Maven reactor (`$env:JAVA_HOME = "C:\Program Files\Java\jdk-24"; .\mvnw.cmd clean test`) builds with **0 compiler warnings** and passes **46/46 tests** (`fairqueue-core`: 30, `fairqueue-simulation`: 5, `fairqueue-tests`: 11).
- **Desktop Launch Check:** Live JavaFX desktop launch (`.\mvnw.cmd -pl fairqueue-demo javafx:run`) starts cleanly (`DesktopAppWindowAlive8s=True`) without unhandled exceptions.
- **Key Gaps Identified:**
  1. **Simulation Research Metrics (High):** `PolicyExperimentMetrics` / `ExperimentRunner` compute Average Wait, Max Wait, Turnaround Time, Throughput, Utilization, and Eligible Postponement Count, **but do not compute Median Wait, 95th Percentile (p95) Wait, Urgent-Request Response Time, Starvation Count (threshold-based), or Jain's Fairness Index**.
  2. **Experiment Repetition & Seed Semantics (High):** `ExperimentRunner.execute(...)` repeats the identical deterministic workload `repetitions` times, discards runs `1 .. N-1`, stores only the last run, and ignores `ExperimentConfig.randomSeed()` (no stochastic/seeded workload variation yet).
  3. **Application Restart State Restoration (High):** `ApplicationSession.loadPersistedState()` loads `AppSettingsRecord` (`app-settings.json`) and `DomainConfigRecord` overrides into memory, **but does not restore the last active domain or active weight profile into `DefaultQueueEngine` on startup**.
  4. **Safe Defects Fixed During Audit:** (a) `DefaultQueueEngine.register(...)` discarding `UrgencyPolicy`-resolved urgency when storing `QueueRequest`, (b) missing CSS style class `.btn-danger` on Phase 5 FXML buttons (corrected to `.btn-danger-outline`), (c) stale green validation banner when changing domain in `ScenarioBuilderController`, (d) Phase 4 integration tests polluting `FairQueue/data/`, and (e) unchecked varargs warning in `PolicyComparisonController`.

---

## 2. Verified Features

### 2.1 Core Scheduling Engine (`fairqueue-core`)
- **Explicit Lifecycle & Encapsulation:** Verified in `DefaultQueueEngine`, `RequestStatus`, `QueueRequest`, and `QueueSnapshot`. Requests follow `WAITING -> ASSIGNED -> SERVING -> COMPLETED` (plus `CANCELLED` from `WAITING`/`ASSIGNED`/`SERVING` and `EXPIRED` from `WAITING`). `allocateNext()` stops at `ASSIGNED`; `startService()` is explicit. All snapshots and lists are unmodifiable.
- **Scheduling Policies:**
  - `FcfsPolicy`: Earliest `arrivalTimestamp`, deterministic `requestId` tie-break (`U=A=F=0`).
  - `StaticPriorityPolicy`: Pure `UrgencyPolicy.resolveUrgency(candidate)` (`A=F=0`).
  - `AgingOnlyPolicy`: Re-normalizes `(wU, wA)` to sum to `1.0` (fallback `0.5/0.5`), strictly excludes fairness debt (`F=0`).
  - `AgingDebtPolicy`: Re-normalizes `(wA, wF)` to sum to `1.0` (fallback `0.5/0.5`), strictly excludes urgency (`U=0`).
  - `FairQueuePolicy`: Full AFAS `S(i) = wU * U(i) + wA * A(i) + wF * F(i)` in `[0.0, 1.0]`.
- **Centralized Fairness Debt:** `AllocationCoordinator` + `FairnessDebtManager` exclusively own debt updates. Every successful `allocateNext()` increments debt by `incrementStep` (capped at `maxDebt`) **only** for `eligibleRequests` not selected. Ineligible waiting requests retain `0` / prior debt; blocked `allocateNext()` calls do not increment debt; `startService()` clears debt to `0`.
- **Hard Resource Compatibility & Selection Strategies:** `CompatibilityEvaluator` requires `ResourceStatus.AVAILABLE` and `resource.capabilities().containsAll(request.requiredCapabilities())`. `CapabilitySpecificityFirstPolicy`, `LeastUtilizedCompatiblePolicy`, and `FirstAvailableResourcePolicy` select resources independently of request priority.
- **Thread Safety:** Verified `DefaultQueueEngine` guards mutations and snapshot generation with a single `ReentrantLock`, notifying `EngineEventListener` outside the lock. Confirmed via `ConcurrencyTest`.

### 2.2 Multi-Domain Architecture (`fairqueue-core` & `fairqueue-demo`)
- Verified `fairqueue-core` has **zero JavaFX dependencies** and zero domain-specific imports.
- Verified all four domain adapters (`HospitalDomainAdapter`, `BankingDomainAdapter`, `EducationDomainAdapter`, `GovernmentDomainAdapter`) and `DomainProfileCatalog` execute on the shared `DefaultQueueEngine`:
  - `HospitalDomainAdapter` cleanly disclaims clinical triage and treats tiers (`Emergency patient` 0.98, `Critical patient` 0.85, `Regular consultation` 0.45, `Follow-up appointment` 0.25) as illustrative external classifications.
  - `ApplicationSession.switchDomain(...)` resets `DefaultQueueEngine` (`engine.reset()`) and clears counters before applying the target domain's `QueueProfile` overrides and sample workload, preventing cross-domain state leakage.

### 2.3 AHP Policy Studio
- Verified `PairwiseComparisonMatrix` enforces square dimensions `>= 2`, diagonal `1.0`, positive finite entries, and reciprocal symmetry `A[i][j] * A[j][i] = 1.0` within `1e-6`.
- Verified both `AhpWeightCalculator.CalculationMethod.PRINCIPAL_EIGENVECTOR` (power iteration, `CONVERGENCE_EPSILON = 1e-12`, max 500 iterations) and `NORMALIZED_COLUMN_AVERAGE`.
- Verified `ConsistencyAnalyzer` computes $\lambda_{\max}$, $\text{CI} = (\lambda_{\max} - n)/(n - 1)$, Saaty RI table ($n = 1..10$, $\text{RI}_3 = 0.58$), and $\text{CR} = \text{CI}/\text{RI}$ with warning threshold `0.10`.
- Verified `AhpPolicyStudioController` blocks saving/applying matrices when `CR >= 0.10` unless `acknowledgeWarningCheck` is checked, separates `BUILTIN_PRESET`, `AHP_GENERATED`, and `USER_CUSTOM` origins, disables Delete/Rename on built-in presets, and persists custom/duplicate/renamed profiles cleanly.

---

## 3. Failed Tests and Defects

All **46 tests** pass after Phase 5.1 fixes. Below are defects uncovered during code inspection and interactive auditing, separated into **already fixed in Phase 5.1** vs **remaining defects requiring approval/next step**.

### 3.1 Defects Fixed Safely During Phase 5.1 Audit
1. **Urgency Mapping Dropped on Request Snapshot Registration**
   - *Location:* `DefaultQueueEngine.register(QueueRequest)` (`fairqueue-core/.../engine/DefaultQueueEngine.java`)
   - *Defect:* Line 76 resolved `double resolvedUrgency = profile.getUrgencyPolicy().resolveUrgency(request);` and logged `resolvedUrgency` in `REQUEST_REGISTERED`, but stored raw `request.getNormalizedUrgency()` into `QueueRequest.snapshot(...)`. Consequently, `TieBreakingPolicy.URGENCY_THEN_ARRIVAL_THEN_ID` and the Command Centre queue table showed stale input urgency rather than the `UrgencyPolicy`-mapped score.
   - *Fix Applied:* Stored `resolvedUrgency` in `QueueRequest.snapshot(...)` and added regression test `UrgencyAndAgingTest.engineRegisterPersistsUrgencyPolicyResolvedScoreOnQueueRequest()`.
2. **Broken CSS Style Class on Phase 5 Danger/Delete/Cancel Buttons**
   - *Locations:* `ahp-policy-studio.fxml`, `scenario-builder.fxml`, `experiment-lab.fxml`, `experiment-reports.fxml`
   - *Defect:* Referenced non-existent `.btn-danger` instead of `.btn-danger-outline` defined in `fairqueue-light.css`, causing those buttons to render with default unstyled JavaFX chrome.
   - *Fix Applied:* Updated all 7 occurrences across the 4 FXML files to `btn-danger-outline` and added an automated CSS-class assertion in `Phase51InteractiveAuditTest`.
3. **Stale Validation Banner on Domain Switch in Scenario Builder**
   - *Location:* `ScenarioBuilderController.refreshDomainCategories()` (`fairqueue-demo/.../ScenarioBuilderController.java`)
   - *Defect:* Changing `domainCombo` updated request rows to `"Invalid: Unconfigured urgency..."`, while `validationBannerLabel` retained the prior domain's green `"Valid scenario..."` banner until Save/Validate was clicked.
   - *Fix Applied:* Triggered `validateCurrentDraft(domain)` in `refreshDomainCategories()` when an active draft exists; verified in `Phase51InteractiveAuditTest`.
4. **Automated Tests Polluting Workspace `FairQueue/data/` & Compiler Warning**
   - *Locations:* `DomainAdaptersAndSwitchingTest.java`, `AhpAndPolicyComparisonWorkflowTest.java`, `PolicyComparisonController.java`
   - *Defect:* Integration tests instantiated `new ApplicationSession()` without `@TempDir`, writing `app-settings.json` and `weight-ahp-fairness-test.json` into the workspace `data/` folder. `PolicyComparisonController.renderCharts()` emitted unchecked varargs compiler warnings.
   - *Fix Applied:* Injected `@TempDir FairQueueDataStore` in tests, cleaned `data/`, and replaced `.getData().addAll(s1, s2)` with `.add(s1); .add(s2)`.

### 3.2 Remaining Defects Requiring Approval / Prioritized Resolution
1. **Last Active Domain & Weight Profile Not Restored on App Startup (High)**
   - *Location:* `ApplicationSession.loadPersistedState()` (`fairqueue-demo/.../state/ApplicationSession.java`)
   - *Defect:* Loads `AppSettingsRecord` (`activeDomainId`, `activeWeightProfileId`) and `DomainConfigRecord` overrides into fields, yet leaves the engine initialized to `"Generic Queue (Illustrative Baseline)"` on startup instead of applying persisted domain configuration or weight selection.
2. **Domain Config Reset Missing & Policy ID Resolution Fragility in `ExperimentLabController` (Medium)**
   - *Location:* `DomainExplorerController.java` / `ExperimentLabController.handleRerunSelectedExperiment()`
   - *Defect:* (a) `DomainExplorerController` allows saving persistent domain overrides (`DomainConfigRecord`), but provides no `"Reset Domain Config to Built-in Default"` action in UI despite `ProfileStorage.deleteDomainConfig(domainId)` existing. (b) In `ExperimentLabController.handleRunExperiment()`, `config.policyIds()` stores enum names (`FAIRQUEUE_AFAS`), whereas saved reports from CLI/API containing display policy names or unknown IDs rely on `PolicyCatalog.SchedulingPolicyOption.fromPolicyName(...).orElseGet(() -> valueOf(id))`.
3. **Operational Utilization Returns `null` ("Unavailable") When Utilization Is Truly 0% (Medium)**
   - *Location:* `OperationalMetricsCalculator.calculateUtilization(QueueSnapshot, Instant)` (`fairqueue-core/.../engine/OperationalMetricsCalculator.java#L90`)
   - *Defect:* Condition `if (totalCapacityMillis <= 0L || (totalBusyMillis == 0L && snapshot.getServingCount() == 0)) return null;` masks genuine `0.0%` idle utilization over non-zero elapsed time (`elapsedWindowMillis > 0`) as `"Unavailable"`.
   - *Also Note:* `totalCapacityMillis` multiplies `elapsedWindowMillis * snapshot.getTotalResourceCount()`, counting `OFFLINE` resources in the denominator rather than tracking `AVAILABLE + BUSY` capacity separately.
4. **AHP Reciprocal & Floating-Point Ordering Risks (Low / Mathematical Edge Cases)**
   - *Location:* `AbstractScoringPolicy.java#L41-L47` and `PairwiseComparisonMatrix.java#L112-L122`
   - *Details in Section 4 below.*

---

## 4. Mathematical Correctness Findings

1. **AFAS Weighted Linear Model (`PriorityCalculator` & `FairQueuePolicy`):**
   - Verified $S(i) = w_U U(i) + w_A A(i) + w_F F(i)$ enforces $U(i), A(i), F(i) \in [0, 1]$, $w_U, w_A, w_F \ge 0$, $\sum w = 1.0$, and output clamped to $[0.0, 1.0]$.
2. **Reduced Policies (`AgingOnlyPolicy`, `AgingDebtPolicy`, `StaticPriorityPolicy`, `FcfsPolicy`):**
   - Verified criterion isolation and weight renormalization: `AgingOnlyPolicy` uses $w_U' = w_U / (w_U + w_A)$, $w_A' = w_A / (w_U + w_A)$; `AgingDebtPolicy` uses $w_A' = w_A / (w_A + w_F)$, $w_F' = w_F / (w_A + w_F)$. Safe fallback `0.5/0.5` when the denominator is `0.0`.
3. **Waiting-Time Aging (`AgingCalculator`):**
   - Verified linear ramp $A(i) = \min\big(1.0, (t_{\text{eval}} - t_{\text{arr}}) / T_{\text{sat}}\big)$ with sub-second nanosecond precision (`getSeconds() + getNano()/1e9`) and guard `waitingSeconds <= 0.0 -> 0.0`.
4. **Fairness Debt Normalization (`FairnessDebtManager`):**
   - Verified $F(i) = \min\big(1.0, D(i) / D_{\max}\big)$ with `Dmax >= 1`.
5. **AHP Calculation (`AhpWeightCalculator` & `ConsistencyAnalyzer`):**
   - Principal Eigenvector power iteration converges to $\max_i |w_i^{(t+1)} - w_i^{(t)}| < 10^{-12}$. Normalized Column Average matches standard row-mean of normalized columns.
   - `ConsistencyAnalyzer` correctly computes $\lambda_{\max} = \frac{1}{n}\sum_i \frac{(Aw)_i}{w_i}$, $\text{CI} = \max(0, (\lambda_{\max} - n)/(n - 1))$, $\text{CR} = \text{CI}/\text{RI}_n$ with $\text{RI}_3 = 0.58$ and review warning for `n >= 3 && CR >= 0.10`.
   - **Edge Case 1 (`ConsistencyAnalyzer.computeLambdaMax` when $w_i = 0$):** Although positive pairwise entries prevent exact zero weights mathematically, adding an explicit positive-weight check avoids division by zero if called directly in unit tests.
   - **Edge Case 2 (`PairwiseComparisonMatrix` Saaty Scale Validation):** `of(...)` and `forThreeCriteria(...)` validate positivity and reciprocity ($a_{ij} a_{ji} \approx 1$), but do **not** require values to lie in Saaty's discrete fundamental scale $\{1/9 \dots 1 \dots 9\}$. `isStandardSaatyScaleValue` is exposed only as a utility boolean; the UI `ComboBox` enforces discrete values, while direct API callers may supply arbitrary positive floats like `2.5` or `15.0`.
6. **Comparator Strict Weak Ordering Risk (`AbstractScoringPolicy`):**
   - **Finding (`AbstractScoringPolicy.java#L41-L47`):** Sorting with an epsilon band `if (Math.abs(b.score() - a.score()) > 1e-12)` inside `List.sort` violates transitivity when three scores fall at e.g. `0.5000000000000`, `0.5000000000008`, `0.5000000000016` ($A \sim B$, $B \sim C$, yet $C > A$ by `1.6e-12`). Java's `TimSort` can throw `IllegalArgumentException: Comparison method violates its general contract` on certain candidate permutations.
   - *Recommendation (for approval before Phase 6):* Quantize scores to a fixed key (e.g., `Math.round(score * 1e9)`) before comparing instead of pairwise epsilon subtraction, preserving strict weak ordering.

---

## 5. Simulation and Metric Validation

Inspected `WorkloadComparisonRunner` (`fairqueue-simulation`), `ExperimentRunner`, `PolicyExperimentMetrics`, `ResourceAnalytics`, and `OperationalMetricsCalculator` (`fairqueue-core`).

### 5.1 Determinism & Event Semantics
- **Identical Cloned Workloads & Clean State:** Verified both `WorkloadComparisonRunner` and `ExperimentRunner` instantiate a fresh `SimulatedClock(2026-01-01T09:00:00Z)` and fresh `DefaultQueueEngine` per policy run, re-registering fresh `ServiceResource` instances and converting `SimulationRequestSpec` into fresh `QueueRequest` submissions.
- **Event Ordering:** Priority queue sorts strictly by `(time, EventKind.priority, sequence)` where `SERVICE_COMPLETED` (`0`) precedes `REQUEST_ARRIVED` (`1`), ensuring departing completions release resources before equal-timestamp arrivals compete.
- **Offline Resources:** Resources listed in `workload.getOfflineResourceIds()` are explicitly transitioned to `ResourceStatus.OFFLINE` before simulation events run and remain unavailable throughout.
- **Cancellation:** `ExperimentRunner` checks `AtomicBoolean cancelFlag` at repetition boundaries and before each discrete event timestamp, throwing `CancellationException` safely.
- **Reproducibility Gap (`randomSeed` and `repetitions`):**
  - `ExperimentRunner.execute(...)` accepts `repetitions` and `randomSeed` via `ExperimentConfig`, yet runs the same deterministic fixed-offset workload without using `randomSeed`, and overwrites `latestRunMetrics` each repetition rather than averaging/aggregating across seeded stochastic variations.

### 5.2 Metric-by-Metric Validation Table

| Metric Requested in Audit | Status | Implementation Location / Exact Formula | Assessment & Recommendation |
| :--- | :--- | :--- | :--- |
| **Average waiting time** | **Implemented** | `OperationalMetricsCalculator.calculate` (`totalWait / waitCount`) | Accurate across all requests (waiting duration frozen at assignment or terminal timestamp; live waiting computed at snapshot `capturedAt`). |
| **Median waiting time** | **Missing** | Not present in `PolicyExperimentMetrics` or `ExperimentRunner` | Recommend computing exact median over sorted waiting durations (seconds): middle element for odd $N$, mean of two middle elements for even $N$. |
| **Maximum waiting time** | **Implemented** | `OperationalMetricsCalculator.calculate` -> `PolicyExperimentMetrics.maxWaitingSeconds` | Accurate. |
| **95th percentile (p95) waiting time** | **Missing** | Not present in `PolicyExperimentMetrics` | Recommend nearest-rank or linear interpolation percentile over sorted `waitingSeconds` (document method explicitly, e.g., nearest-rank $\lceil 0.95 N \rceil - 1$). |
| **Turnaround time** | **Implemented** | `ExperimentRunner.buildExperimentMetrics` lines 278–285 (`Duration.between(arrivalTimestamp, terminalTimestamp)` over `COMPLETED` requests) | Accurate (`Optional` / `null` when 0 requests completed). |
| **Throughput** | **Implemented** | `ExperimentRunner` line 286 (`completedCount / (spanMillis / 3_600_000.0)`) | Accurate requests/hour over simulated span (`null` if `spanMillis <= 0`). |
| **Resource utilization** | **Implemented (with caveat)** | `OperationalMetricsCalculator.calculateUtilization` (`totalBusyMillis / (spanMillis * totalResourceCount)`) + `ResourceAnalytics` (`busy / spanMillis`) | Note: `totalResourceCount` denominator includes `OFFLINE` resources (returns `0%` capacity weight for offline units rather than available-resource utilization), and live `OperationalMetricsCalculator` returns `null` when `totalBusyMillis == 0`. |
| **Urgent-request response time** | **Missing** | Not present in `PolicyExperimentMetrics` | Recommend explicitly configuring urgency threshold (e.g., $U(i) \ge 0.75$) in `ExperimentConfig` and reporting mean wait-to-assign (`assignedTimestamp - arrivalTimestamp`) over urgent requests (`Optional` if none). |
| **Eligible postponement count** | **Implemented** | `ExperimentRunner` line 295 (`sum(rec.getBypassedEligibleRequestIds().size())`) | Accurate count of bypassed eligible allocations from `AllocationDecisionRecord`s. |
| **Starvation count (explicit threshold)** | **Missing** | Not present (`waitingTimeDistribution` uses fixed buckets `0-60s`, `60-180s`, `180-300s`, `300s+`) | Recommend adding `starvationThresholdSeconds` to `ExperimentConfig` (e.g., default `300s` or domain-configured) and counting requests whose waiting duration $\ge$ threshold. |
| **Jain's fairness index** | **Missing** | Not present in core or simulation | Recommend $J(x) = \frac{(\sum_{i=1}^n x_i)^2}{n \sum_{i=1}^n x_i^2}$ with documented input variable $x_i$ — specifically $x_i = \text{waitingSeconds}(i)$ (or normalized wait/service ratio $w_i / d_i$); if all $x_i = 0$, define $J = 1.0$ (perfect equality) and document `x_i = totalWaitingSeconds(i)`. |

---

## 6. UI Verification Findings

Verified both via **automated interactive UI testing** (`Phase51InteractiveAuditTest` & `JavaFxShellSmokeTest`, exercising button clicks, text fields, combos, tables, charts, async workers, and CSS classes across all 10 workspaces) and **live desktop launch** (`javafx:run` staying alive 8s+ cleanly).

- **Navigation Shell (`main-shell.fxml`, `MainShellController`):** All 10 sidebar items (`Command Centre`, `Allocation Explorer`, `Fairness Timeline`, `Domain Explorer`, `AHP Policy Studio`, `Policy Comparison`, `Scenario Builder`, `Experiment Lab`, `Experiment Reports`, `Concept Explorer`) switch cleanly and update active nav styling and top meta pills.
- **Command Centre:** Manual registration, status filter, sort, search, `Refresh Clock`, `Load Illustrative Sample`, `Reset`, `Allocate Next`, `Start Service`, `Complete`, `Cancel`, `Expire`, and resource `AVAILABLE`/`OFFLINE` toggling update snapshot telemetry and tables cleanly without freezing the FX thread.
- **Allocation Explorer & Fairness Timeline:** Decision breakdowns accurately reflect decision-time weights (`CandidateScoreBreakdown`) and bypass updates; timeline events show sequential debt `before -> after` transitions and service-start clearing.
- **AHP Policy Studio:** Matrix updates live; `CR >= 0.10` disables `Save` and `Apply` until acknowledged; `User Custom`, `AHP Generated`, and `Built-in Preset` origins render clearly; `Delete` and `Rename` correctly stay disabled on built-in presets.
- **Scenario Builder:** Resource/request CRUD, `DomainAdapter` live urgency preview, `ScenarioValidator` error display, Duplicate/Rename/Delete/Reset work cleanly; post-fix, switching `domainCombo` re-validates immediately.
- **Experiment Lab & Reports:** Background execution (`experimentExecutor`) updates `ProgressBar` and status via `Platform.runLater` without freezing UI; Save, Rerun, Delete, Charts, and CSV/PDF export match underlying `ExperimentReport` values.
- **UI Gap Noted (Low/Medium):**
  1. **No In-UI Chart Rendering in PDF Export:** `PdfReportExporter` outputs clean multi-page text tables & analytics; graphical bar charts remain desktop-UI-only unless rasterized/drawn as PDF vector bars later.
  2. **Policy Comparison vs Experiment Lab Redundancy / Divergence:** `Policy Comparison` (`PolicyComparisonController`) shows `Contention Stress Workload` + the 4 built-in domain samples, whereas saved `CustomScenario`s appear only in `Experiment Lab` (`ExperimentLabController`). Also, `ExperimentLabController` saves results only when the user clicks `Save Result` (manual save), whereas `handleRunExperiment` does not auto-save.

---

## 7. Persistence and Export Verification

- **Storage Layout & Atomic Writes (`fairqueue-simulation/.../persistence/`):** Confirmed `FairQueueDataStore` stores files under `FairQueue/data/{profiles,scenarios,experiments,settings}` via `AtomicFileStore.writeAtomicUtf8` (sibling `.tmp` + `ATOMIC_MOVE` with `REPLACE_EXISTING` fallback).
- **Schema Roundtrips & Corruption Recovery:** Verified in `PersistenceScenarioExperimentReportTest` and `Phase5WorkflowIntegrationTest`:
  - Weight profiles preserve `WeightProfileOrigin`, `CalculationMethod`, `PairwiseComparisonMatrix`, and `ConsistencyReport` across restarts.
  - Domain configs, scenarios, experiments, and settings survive simulated restart on a fresh `ApplicationSession`.
  - Corrupted JSON files (`weight-broken.json`, corrupted `app-settings.json`, etc.) produce `recoveryWarnings` rather than crashing startup.
- **Export Verification (`CsvReportExporter` & `PdfReportExporter`):**
  - **CSV:** Matches `ExperimentReport` policy IDs, completed/total counts, waiting/turnaround/utilization/throughput values, bypasses, debt stats, and per-resource `BusyMillis`/`IdleMillis`/`Utilization`/`Allocations`. *Gap noted:* CSV does not currently export `report.observations()`, `fairnessDebtDistribution`, `waitingTimeDistribution`, or `allocationDistributionByCategory`.
  - **PDF:** Valid `%PDF-1.4` header, Type1 Helvetica/Courier fonts, proper `xref` byte offsets, `%%EOF` trailer, automatic multi-page pagination (`paginate(lines)` with footer `FairQueue Report - Page X of Y`), ASCII sanitization, and exact agreement with report metadata/tables.

---

## 8. Missing Original Requirements

Cross-check against original FairQueue requirements:

| Original Requirement | Classification | Evidence / Notes |
| :--- | :--- | :--- |
| Domain-independent scheduling engine | **Implemented** | `fairqueue-core` has zero domain/JavaFX code; passes 30 unit tests. |
| Multiple concurrent service resources | **Implemented** | Supported in `DefaultQueueEngine`, `CompatibilityEvaluator`, and simulations. |
| Urgency, aging & postponement-based fairness debt | **Implemented** | `UrgencyPolicy`, `AgingCalculator`, `FairnessDebtManager`, `FairQueuePolicy`. |
| AHP-derived configurable weights | **Implemented** | Full Saaty pairwise matrix, two methods, `CR` check, persistent custom profiles. |
| Hard resource compatibility | **Implemented** | Enforced prior to candidate scoring; offline resources excluded. |
| Multiple scheduling algorithms | **Implemented** | FCFS, Static Priority, Aging Only, Aging + Debt, FairQueue AFAS. |
| Explainable allocation decisions | **Implemented** | `AllocationDecisionRecord`, `CandidateScoreBreakdown`, Allocation Explorer. |
| Fairness Timeline | **Implemented** | Sequential `QueueTimelineEvent` audit log + Fairness Timeline UI. |
| Deterministic simulation & comparative experiments | **Partially Implemented** | Deterministic discrete-event clock & identical cloned workloads work accurately; however **5 key metrics** (Median Wait, p95 Wait, Urgent Response Time, Starvation Count, Jain's Fairness Index), **seeded workload generation**, and **multi-repetition statistical aggregation** are not yet implemented. |
| Multi-domain profiles (Hospital, Banking, Education, Gov) | **Implemented** | All 4 adapters implemented, domain-isolated, configurable, persistent (`DomainConfigRecord`). Missing only startup restoration of `app-settings.json` active domain/profile. |
| Java Concept Companion explaining real app components | **Implemented** | `ConceptCatalog` (10 topics mapped to actual FairQueue classes) + `ConceptExplorerController` + interactive educational `PriorityCalculator` sandbox. *(Note: it is a structured interactive catalog & sandbox, not a conversational LLM/NLP chatbot.)* |

---

## 9. Prioritized Fixes

| Priority | Issue | Exact Class / Method / File | Recommended Action |
| :--- | :--- | :--- | :--- |
| **High** | Missing 5 research metrics (Median Wait, p95 Wait, Urgent Response Time, Starvation Count w/ threshold, Jain's Fairness Index) | `ExperimentConfig`, `PolicyExperimentMetrics`, `ExperimentRunner.buildExperimentMetrics`, `ExperimentStorage`, `CsvReportExporter`, `PdfReportExporter`, `ExperimentLabController`, `ExperimentReportsController` | Add `urgentThreshold` & `starvationThresholdSeconds` to `ExperimentConfig`; compute all 5 metrics from real simulation events (using `Optional` when empty); display in UI tables & exports. |
| **High** | `repetitions` & `randomSeed` unused in `ExperimentRunner` | `ExperimentRunner.execute(...)`, new `StochasticWorkloadGenerator` (seeded) | Either make `repetitions` drive seeded arrival/service jitter (computing mean/SD across runs when stochastic mode is enabled) or label deterministic runs as `1 repetition` until stochastic mode is added. |
| **High** | Last active domain & weight profile not restored on startup | `ApplicationSession.loadPersistedState()`, `ApplicationSession(...)` | Restore `appSettings.activeDomainId()` and `activeWeightProfileId` on startup when persisted settings exist (respecting `DomainConfigRecord`). |
| **Medium** | `AbstractScoringPolicy` epsilon tie comparator violates strict weak ordering | `AbstractScoringPolicy.selectCandidate(...)` | Quantize priority scores (e.g., `1e-9` rounding key) before `Comparator` comparison instead of pairwise tolerance checks. |
| **Medium** | Zero-utilization rendered as `null` ("Unavailable") & offline resources in denominator | `OperationalMetricsCalculator.calculateUtilization(...)` | Return `0.0` when `elapsedWindowMillis > 0` and resources exist (`null` only when `elapsedWindowMillis <= 0` or `totalResourceCount == 0`); clarify or separate available-capacity vs total-fleet utilization. |
| **Medium** | `CsvReportExporter` omits observations & distributions present in PDF | `CsvReportExporter.toCsv(ExperimentReport)` | Append observations, wait buckets, debt buckets, and category distributions to CSV export. |
| **Low** | No UI button to reset a domain's persisted override back to built-in defaults | `DomainExplorerController`, `domain-explorer.fxml`, `ApplicationSession` | Wire `ProfileStorage.deleteDomainConfig(domainId)` to a `"Reset to Default"` button in Domain Explorer. |
| **Low** | `PairwiseComparisonMatrix` accepts non-integer continuous floats via API | `PairwiseComparisonMatrix.of(...)` | Keep or add strict Saaty validation flag `strictSaatyScale` if needed for formal strictness; document current continuous behavior. |

*(Note: All Critical/Safe UI-blocking & urgency bugs identified during audit — `DefaultQueueEngine.register` urgency persistence, Phase 5 `.btn-danger-outline` CSS, `ScenarioBuilderController` domain-switch revalidation, and `@TempDir` test isolation — have already been fixed and verified.)*

---

## 10. Recommended Next Implementation Sequence

1. **Step A (Approve Audit Findings & Math Definitions):** Confirm definitions for the 5 missing simulation metrics (Jain's Fairness Index input variable $x_i$, urgent request threshold $U(i) \ge 0.75$, starvation threshold default, percentile interpolation vs nearest-rank), startup persistence restoration policy, and `OperationalMetricsCalculator` 0% utilization semantics.
2. **Step B (Phase 5.2 — Simulation Metrics & Reproducibility Hardening):**
   - Extend `ExperimentConfig`, `PolicyExperimentMetrics`, `ExperimentRunner`, `ExperimentStorage`, `CsvReportExporter`, `PdfReportExporter`, `ExperimentLabController`, and `ExperimentReportsController` with Median Wait, p95 Wait, Urgent-Request Response Time, Starvation Count, Jain's Fairness Index, and CSV distribution/observation rows.
   - Fix `AbstractScoringPolicy` tie quantization and `ApplicationSession` startup restoration + `DomainExplorerController` reset-to-defaults button.
3. **Step C (Phase 6 — Seeded Stochastic Arrivals/Durations, Batch Sweeps & Concept Enhancements):**
   - Implement a seeded deterministic stochastic workload generator consuming `ExperimentConfig.randomSeed()` and aggregating metrics across `repetitions > 1` (mean, min, max, std-dev).
   - Add parameter sweep experiments (e.g., varying $w_U/w_A/w_F$ or arrival load) and optional PDF vector bar-chart summaries.
