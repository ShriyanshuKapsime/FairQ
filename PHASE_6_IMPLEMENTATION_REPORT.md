# FairQueue — Phase 6 Implementation Report: Advanced Research Lab & Interactive Java Concept Companion

**Date:** 2026-12-07  
**Scope:** Implementation of Phase 6 across `fairqueue-simulation`, `fairqueue-demo`, and `fairqueue-tests` (preserving `fairqueue-core` domain-independence and all Phase 1–5.2 capabilities)

---

## A. Executive Summary

Phase 6 extends FairQueue from an operational simulator and controlled experiment runner into a complete **multi-dimensional research platform** and **source-backed interactive Java OOP educational companion**:

1. **Multi-Dimensional Parameter Sweep & Research Engine (`fairqueue-simulation`):**
   - Added validated parameter exploration across 6 sweep types (`WEIGHT_SINGLE_VARIABLE`, `WEIGHT_GRID`, `ARRIVAL_LOAD`, `RESOURCE_CAPACITY`, `SERVICE_DURATION`, `COMBINED`), deterministic workload scaling (`WorkloadTransformer`), seeded multi-repetition reproducibility, partial cancellation preservation (`SweepCancelledException`), Pareto dominance analysis (`ParetoAnalyzer`), deterministic rule-based conclusions (`ResearchInsightGenerator`), heatmap matrix construction (`HeatmapMatrixData`), atomic JSON persistence (`ParameterSweepStorage`), and standalone CSV/PDF research exports (`ResearchCsvExporter`, `ResearchPdfExporter`).
2. **Advanced Research Lab Workspace (`fairqueue-demo`, Workspace #11):**
   - Added `advanced-research-lab.fxml` and `AdvancedResearchLabController` with combination preview & combinatorial limit warnings, background execution + cooperative cancellation, multi-policy sensitivity `LineChart`, comparison `BarChart`, interactive click-to-drill-down color-scaled `GridPane` heatmaps, Pareto trade-off `TableView` + `ScatterChart`, combination drill-down linked directly to `Experiment Reports`, factual research insights list, saved sweep archive, and FileChooser CSV/PDF exports.
3. **Global Draggable Java Concept Companion & Extended Concept Explorer (`fairqueue-demo`):**
   - Integrated `concept-companion.fxml` and `ConceptCompanionController` globally across all 11 workspaces via a transparent root `StackPane` overlay in `main-shell.fxml`.
   - Supports repositioning the floating bubble/drawer anywhere inside window bounds, non-invasive drag-to-inspect scene coordinate hit-testing onto mapped controls without triggering button actions, graceful handling of unmapped UI nodes, internal execution flows, Semester III OOP Syllabus Modules 1–5 mapping, dynamic repository `.java` source excerpts (`SourceExcerptReader`), interactive conceptual quizzes, and direct deep-linking to `Concept Explorer` (`13` total topics + syllabus module & component source browser).

---

## B. Parameter Sweep Engine & Mathematical Definitions (`fairqueue-simulation`)

1. **Weight & Parameter Space Expansion (`ParameterSweepValidator`):**
   - `WEIGHT_SINGLE_VARIABLE`: varies the primary criterion $w_{\text{primary}} \in [0, 1]$ across configured values while preserving the relative ratio of the remaining two weights from the base `WeightProfile` so $w_U + w_A + w_F = 1.0$.
   - `WEIGHT_GRID`: constructs all simplex combinations with step size $\Delta w \mid 1.0$ (rejecting grid steps that do not divide $1.0$ cleanly).
   - `ARRIVAL_LOAD`, `RESOURCE_CAPACITY`, `SERVICE_DURATION`, `COMBINED`: expands Cartesian products of selected dimensions while validating $0 \le \text{offlineResourceCount} < \min(\text{resourceCapacities})$ and enforcing `maxCombinations` safety limits (default `120`, absolute max `500`).
2. **Workload Transformation (`WorkloadTransformer`):**
   - **Arrival Load Multiplier ($M_{\text{load}}$):** `scaledArrival = max(0, round(baseArrival / M_load))` — higher multipliers compress inter-arrival gaps to increase demand.
   - **Service Duration Multiplier ($M_{\text{dur}}$):** `scaledDuration = max(1, round(baseDuration * M_dur))`.
   - **Resource Capacity ($K$):** downsizing greedily selects existing resources to maximize distinct capability coverage; upsizing clones existing specialized resources round-robin without ever inventing universal wildcard capabilities.
3. **Pareto Dominance (`ParetoAnalyzer`):**
   - Candidate $A$ dominates $B$ iff $A$ is no worse than $B$ on all active objectives (Minimize `AvgWait`, `p95Wait`, `StarvationCount`; Maximize `Jain's Fairness Index` and optional `Throughput/hr`) and strictly better on at least one. Candidates missing required objective metrics (e.g., empty queue) are marked excluded rather than falsely efficient.
4. **Factual Insight Generation (`ResearchInsightGenerator`):**
   - Computes empirical scaling deltas, starvation/fairness trade-offs, and Pareto counts strictly from completed observations; outputs `"Inconclusive: ..."` when insufficient completed combinations exist.
5. **Persistence & Research Exports:**
   - Stored in `data/research/` under schema `"fairqueue-research-sweep-v1"` via `ParameterSweepStorage` (`FairQueueDataStore.research()`) with corruption recovery warnings.
   - `ResearchCsvExporter` and dependency-free PDF 1.4 `ResearchPdfExporter` export complete configuration metadata, combination & repetition tables, vector waiting-time bar comparisons, Pareto frontier candidates, insights, and scope limitations.

---

## C. UI Integration & Architecture (`fairqueue-demo`)

- **Workspace #11 Navigation:** Added `ADVANCED_RESEARCH_LAB` to `MainShellController.Workspace` (`navAdvancedResearchLabBtn`) preserving all 10 prior workspaces intact.
- **Session & Persistence Integration:** Extended `ApplicationSession` with `executeParameterSweep`, `runParameterSweepAsync`, `saveResearchSweep`, `deleteResearchSweep`, `getSavedResearchSweeps`, `exportResearchCsv`, `exportResearchPdf`, startup loading from `FairQueueDataStore.research()`, and `SessionObserver.onResearchSweepsChanged`.
- **Cross-Workspace Drill-Down:** Selecting a heatmap cell or Pareto row drills into `Drill-Down`, and clicking **"Inspect in Experiment Reports →"** opens that exact combination's `ExperimentReport` inside `Experiment Reports`.

---

## D. Interactive Java Concept Companion & Curriculum Mapping

- **Registered Interactive UI Coverage (`ComponentRegistry`):** 15 inspectable UI components mapped across all 11 workspaces:
  - Command Centre: `#allocateNextBtn`, `#queueTable`, `#policySelector`, `#resourceTable`
  - Allocation Explorer: `#candidateTable`
  - Fairness Timeline: `#timelineTable`
  - Domain Explorer: `#domainListView`
  - AHP Policy Studio: `#applyComputedBtn`
  - Policy Comparison: `#runComparisonBtn`
  - Scenario Builder: `#validateScenarioBtn`
  - Experiment Lab: `#runExperimentBtn`
  - Experiment Reports: `#exportPdfBtn`
  - Advanced Research Lab: `#runSweepBtn`, `#heatmapGrid`
  - Concept Explorer: `#calcResultLabel`
- **Reflection & Source Integrity:** Every descriptor ties real FXML IDs, FXML paths, controller classes, Java class names, declared method names, source paths resolved dynamically by `SourceExcerptReader`, Semester III OOP modules (`SyllabusModule.MODULE_1..MODULE_5`), and conceptual quizzes — keeping genuine production implementation strictly separate from any clearly labelled illustrative syllabus examples.

---

## E. Automated Verification & Launch Summary

Executed via `$env:JAVA_HOME = "C:\Program Files\Java\jdk-24"; .\mvnw.cmd clean test`:
- **Compiler Warnings:** `0` across all 4 modules (`fairqueue-core`, `fairqueue-simulation`, `fairqueue-demo`, `fairqueue-tests`).
- **Tests Passed:** **61 / 61** (0 failures, 0 errors, 0 skipped):
  - `fairqueue-core`: **32** tests passed.
  - `fairqueue-simulation`: **13** tests passed (`Phase61ParameterSweepTest`: 5 new tests + 8 existing).
  - `fairqueue-tests`: **16** tests passed (including `Phase6ResearchLabWorkflowTest` end-to-end JavaFX sweep/heatmap/Pareto/drill-down/restart persistence/export and `Phase6ConceptCompanionIntegrityTest` reflection/FXML/source/hit-test verification).
- **Workspace Isolation:** `DataDirCreatedByTests=False` (all file persistence tests use `@TempDir`).
- **Desktop Launch (`javafx:run`):** Confirmed desktop window process stays running cleanly over a 9-second liveness window without startup exceptions (`DesktopAppProcessAliveAfter9s=True`, `DataDirExistsAfterLaunch=False`).
