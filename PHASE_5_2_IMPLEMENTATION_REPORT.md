# FairQueue — Phase 5.2: Simulation Metrics, Reproducibility & Persistence Hardening Report

**Date:** 2026-12-07  
**Scope:** Implementation of Phase 5.2 on top of Phases 1–5.1 (`fairqueue-core`, `fairqueue-simulation`, `fairqueue-demo`, `fairqueue-tests`)

---

## 1. Features Implemented

1. **Extended Experiment Metrics (`fairqueue-simulation`):**
   - Added **Median Waiting Time**, **95th Percentile (p95) Waiting Time**, **Urgent-Request Response Time** (configurable `urgentThreshold`), **Starvation Count** (configurable `starvationThresholdSeconds`), **Jain's Fairness Index**, and **Available-Capacity Utilization** alongside Total-Fleet Utilization to `PolicyExperimentMetrics` and `ExperimentRunner`.
2. **Explicit Experiment Modes & Seeded Stochastic Execution (`fairqueue-simulation`):**
   - Added `ExperimentMode` (`DETERMINISTIC`, `SEEDED_STOCHASTIC`), `StochasticWorkloadGenerator`, `PolicyRepetitionMetrics`, `PolicyAggregateMetrics`, and `MetricAggregateStats`.
   - Retained every repetition outcome per policy and computed descriptive `mean`, `min`, `max`, and `stdDev` aggregates across repetitions without overwriting earlier runs.
3. **Persistence & Backward Compatibility (`fairqueue-simulation`):**
   - Updated `ExperimentStorage` to schema `fairqueue-experiment-v2` persisting mode, thresholds, methodology definitions, repetition rows, and aggregates while continuing to load legacy `fairqueue-experiment-v1` JSON cleanly.
4. **Startup State Restoration & Safe Fallback (`fairqueue-demo`):**
   - Updated `ApplicationSession.loadPersistedState()` with `restoreStartupDomainAndWeights()` and `getRecoveryWarnings()` to restore the last active domain, domain config override, and weight profile on startup, falling back safely to built-in defaults on missing/deleted profiles without loading previous requests or resources.
5. **Domain Config Reset (`fairqueue-demo`):**
   - Added `ApplicationSession.resetDomainConfiguration(String domainId)` and a confirmation-guarded `"Reset to Built-in Default"` action in `DomainExplorerController` (`domain-explorer.fxml`).
6. **Core Comparator & Operational Utilization Hardening (`fairqueue-core`):**
   - Replaced pairwise epsilon comparison in `AbstractScoringPolicy.selectCandidate()` with transitive fixed-precision quantization (`SCORE_QUANTIZATION_SCALE = 100_000_000_000.0`).
   - Updated `OperationalMetricsCalculator` & `OperationalMetrics` to return `0.0` (rather than `null`) for zero busy time over positive observation windows, and separated total-fleet utilization (`getResourceUtilizationRatio()`) from non-offline available-capacity utilization (`getAvailableCapacityUtilizationRatio()`).
7. **Extended CSV, PDF & UI Integration (`fairqueue-simulation` & `fairqueue-demo`):**
   - Extended `CsvReportExporter`, `PdfReportExporter`, `ExperimentLabController` (`experiment-lab.fxml`), and `ExperimentReportsController` (`experiment-reports.fxml`) with all new metrics, threshold/mode controls, repetition breakdowns, aggregate summaries, distributions, and explanatory tooltips.

---

## 2. Exact Mathematical Definitions & Metric Populations

Let $R$ be the full set of $N$ requests present at simulation completion time $T_{\text{end}}$ (`snapshot.getCapturedAt()`), and for each request $i \in R$, let $w_i$ be `request.getWaitingDuration(T_end)` converted to fractional seconds:
- For `WAITING`: $T_{\text{end}} - T_{\text{arr},i}$.
- For `ASSIGNED`, `SERVING`, `COMPLETED`: $T_{\text{assign},i} - T_{\text{arr},i}$.
- For `CANCELLED`, `EXPIRED`: $T_{\text{assign},i} - T_{\text{arr},i}$ if previously assigned, else $T_{\text{term},i} - T_{\text{arr},i}$.

1. **Median Waiting Time:** Sorted ascending list $w_{(1)} \le \dots \le w_{(N)}$:
   - Odd $N$: $w_{((N+1)/2)}$.
   - Even $N$: $(w_{(N/2)} + w_{(N/2 + 1)}) / 2$.
   - Empty ($N=0$): `Optional.empty()` (Unavailable).
2. **95th Percentile (p95) Waiting Time (Nearest-Rank):**
   - $\text{rank} = \lceil 0.95 \times N \rceil$; value is $w_{(\text{rank})}$ at 0-based index `rank - 1`.
   - Empty ($N=0$): `Optional.empty()`.
3. **Urgent-Request Response Time:**
   - Qualifying population $U = \{ i \in R : \text{normalizedUrgency}(i) \ge \text{urgentThreshold} \land \text{assignedTimestamp}(i)\text{ present} \}$.
   - Value: $\frac{1}{|U|} \sum_{i \in U} (T_{\text{assign},i} - T_{\text{arr},i})$ seconds. Unassigned urgent requests do not contribute to the response time mean (they remain tracked in `urgentRequestCount` vs `assignedUrgentCount`); if $|U| = 0$, returns `Optional.empty()` (never `0.0`).
4. **Starvation Count:**
   - Population: **all** requests $i \in R$ (completed, cancelled/expired, assigned/serving, and still-waiting at $T_{\text{end}}$).
   - Counts requests with $w_i \ge \text{starvationThresholdSeconds}$ (default `300s`). Requests assigned prior to the threshold have frozen wait $< \text{threshold}$ and are not counted.
5. **Jain's Fairness Index:**
   - Computed over the **same** full waiting population $i \in R$:
     $$x_i = \frac{1}{1 + w_i}, \qquad J = \frac{(\sum_{i=1}^{N} x_i)^2}{N \sum_{i=1}^{N} x_i^2}$$
   - Bounded in $(0, 1]$ for $N > 0$ ($J = 1.0$ when all requests wait equally); returns `Optional.empty()` for $N = 0$. Always presented alongside Average, Median, and p95 waiting time because $J$ measures **equality** of waiting outcomes, not low absolute latency.
6. **Total-Fleet vs. Available-Capacity Utilization:**
   - **Total-Fleet (`getResourceUtilizationRatio()`):** $\min\big(1.0, \text{totalBusyMillis} / (\text{elapsedMillis} \times \text{totalResources})\big)$ including `OFFLINE` units in the fleet denominator.
   - **Available-Capacity (`getAvailableCapacityUtilizationRatio()`):** $\min\big(1.0, \text{totalBusyMillis} / (\text{elapsedMillis} \times (\text{availableResources} + \text{busyResources}))\big)$ excluding `OFFLINE` units from the denominator.
   - Returns `0.0` when `elapsedMillis > 0` and applicable resources exist with zero busy time; returns `Optional.empty()` only when `elapsedMillis <= 0` or applicable resources $= 0$.

---

## 3. Deterministic vs. Seeded Stochastic Mode, Seed Strategy & Aggregation

- **Deterministic Mode (`ExperimentMode.DETERMINISTIC`):**
  - Evaluates the exact unmodified workload (`arrivalVariationRatio = 0`, `durationVariationRatio = 0`).
  - Defaults to `1` repetition. If `repetitions > 1` is selected, `ExperimentRunner` executes identical-workload reproducibility checks and explicitly notes in observations that runs are deterministic reproducibility checks, not independent stochastic samples.
- **Seeded Stochastic Mode (`ExperimentMode.SEEDED_STOCHASTIC`):**
  - `StochasticWorkloadGenerator` derives an independent 64-bit repetition seed via SplitMix64 mixing from `(baseSeed, repetitionIndex)` and instantiates `java.util.Random(repetitionSeed)`.
  - For each request $i$:
    - `arrivalOffsetSeconds`: scaled uniformly by multiplier $[1 - \text{arrivalVar}, 1 + \text{arrivalVar}]$ when base $> 0$, or shifted in $[0, \text{round}(15 \times \text{arrivalVar})]$ when base $= 0$, always clamped $\ge 0$.
    - `serviceDurationSeconds`: scaled uniformly by $[1 - \text{durationVar}, 1 + \text{durationVar}]$, always clamped $\ge 1$.
    - Both ratios are validated within $[0.0, 0.90]$ (default `0.25`).
    - All request IDs, labels, categories, capabilities, urgency values, and resources remain unchanged.
  - **Cross-Policy Fairness Within Each Repetition:** For each repetition $r \in \{1 \dots R\}$, `ExperimentRunner` generates **one** `SimulationWorkload` and runs **every** selected policy against that exact workload before advancing to $r + 1$.
  - **Aggregation:** Every `(policy, repetition)` run is stored in `PolicyExperimentMetrics.getRepetitionResults()`. `MetricAggregateStats.fromValues(...)` computes `mean`, `min`, `max`, and population standard deviation $\sigma = \sqrt{\frac{1}{n}\sum (x_k - \bar{x})^2}$ (well-defined `0.0` for $n=1$).

---

## 4. Persistence Migration & Backward Compatibility

- `ExperimentStorage` writes `"schema": "fairqueue-experiment-v2"` and preserves full compatibility when reading legacy `"fairqueue-experiment-v1"` JSON:
  - Missing `mode` defaults to `ExperimentMode.DETERMINISTIC`.
  - Missing `urgentThreshold` defaults to `0.75`; missing `starvationThresholdSeconds` defaults to `300`.
  - Missing `arrivalVariationRatio` / `durationVariationRatio` default to `0.0`.
  - Missing extended optional metrics (`medianWaitingSeconds`, `p95WaitingSeconds`, `urgentResponseTimeSeconds`, `jainsFairnessIndex`, `availableCapacityUtilizationRatio`, `aggregateMetrics`) remain `null` / `Optional.empty()` rather than being fabricated.
- `ApplicationSession.loadPersistedState()` restores `appSettings.activeDomainId()`, domain overrides from `DomainConfigRecord`, and `appSettings.activeWeightProfileId()`. Missing or deleted profile/domain references record explicit entries in `getRecoveryWarnings()` and fall back cleanly to built-in defaults.

---

## 5. UI, Reporting & Verification Summary

- **Updated Workspaces:**
  - `DomainExplorerController` + `domain-explorer.fxml`: added confirmation-guarded `"Reset to Built-in Default"` button (`resetDomainConfigBtn`).
  - `ExperimentLabController` + `experiment-lab.fxml`: added Execution Mode selector, Seed, Repetitions, Arrival/Duration Variation ratios, Urgent Threshold, Starvation Threshold, extended operational/fairness table columns, Jain's index explanatory tooltip, aggregate summary banner, and per-repetition table.
  - `ExperimentReportsController` + `experiment-reports.fxml`: added mode/threshold metadata, P95 & Jain definitions, extended columns, aggregate summary, and per-repetition table.
  - `CommandCentreController`: displays both available-capacity and total-fleet utilization when offline resources exist.
- **CSV & PDF Exports:** `CsvReportExporter` exports metadata, thresholds, methodology definitions, policy summary metrics, aggregate statistics (`mean/min/max/stdDev`), repetition breakdown rows, waiting-time/fairness-debt/category distributions, resource analytics, and observations. `PdfReportExporter` formats all extended metrics, aggregates, and multi-repetition breakdowns across clean paginated PDF 1.4 pages.

---

## 6. Test Coverage & Verification Results

- **Full Maven Reactor (`$env:JAVA_HOME = "C:\Program Files\Java\jdk-24"; .\mvnw.cmd clean test`):**
  - **0 compiler warnings**, **BUILD SUCCESS**, **53/53 tests passed** (0 failures, 0 errors, 0 skipped):
    - `fairqueue-core`: **32 tests** (`SchedulingPoliciesTest` comparator transitivity across 40 near-equal candidates & 3-item transitivity triad; `OperationalMetricsAndTimelineTest` 0.0 idle utilization, offline exclusion in available capacity, and all-offline empty check).
    - `fairqueue-simulation`: **8 tests** (including `Phase52MetricsAndReproducibilityTest` covering odd/even/empty median, nearest-rank p95, urgent response time & empty urgent unavailability, starvation threshold boundary + still-waiting end requests, Jain's index equal/unequal/empty, stochastic seed determinism, repetition retention, manual aggregate validation, v1 backward compatibility, and CSV/PDF export parity).
    - `fairqueue-tests`: **13 tests** (including `Phase52PersistenceResetAndUiTest` covering restart domain/weight restoration, missing-profile fallback recovery warnings, Domain Explorer cancel/confirm reset, and Stochastic Experiment Lab -> Experiment Reports UI workflow).
- **Clean Workspace & Desktop App Check:**
  - Verified `DataDirCreatedByTests=False` (automated tests remain completely isolated under `@TempDir`).
  - Verified live desktop launch (`.\mvnw.cmd -pl fairqueue-demo javafx:run`) stayed alive cleanly for 8 seconds with exit code 0.

---

## 7. Known Limitations & Deferred Work (Phase 6 Candidates)

- `WorkloadComparisonRunner` (`Policy Comparison` workspace) retains its original deterministic single-run `PolicyComparisonMetrics` API; users seeking stochastic seeded benchmarking, p95/median wait, starvation counts, or Jain's fairness index use `Experiment Lab` and `Experiment Reports`.
- `StochasticWorkloadGenerator` varies arrival offsets and service durations around a scenario baseline rather than generating unbounded open-ended Poisson arrival streams with custom arrival rates (suitable for Phase 6 parameter-sweep extensions).
- `PdfReportExporter` emits structured ASCII text tables and analytics rather than vector bar charts.
