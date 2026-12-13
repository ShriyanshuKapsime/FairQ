package com.fairqueue.demo.concepts;

import java.util.List;
import java.util.Optional;

/**
 * Authoritative registry mapping interactive JavaFX UI controls across all 11 FairQueue workspaces
 * to their authentic execution flow, Java classes/methods, Semester III OOP syllabus modules, and
 * repository source-code references.
 */
public final class ComponentRegistry {

    private static final String FXML_BASE = "/com/fairqueue/demo/fxml/";

    private static final List<ComponentDescriptor> DESCRIPTORS = List.of(
            new ComponentDescriptor(
                    "cc-allocate-next",
                    "allocateNextBtn",
                    "Command Centre",
                    FXML_BASE + "command-centre.fxml",
                    "com.fairqueue.demo.controller.CommandCentreController",
                    "Allocate Next Button (Command Centre)",
                    "Triggers one atomic allocation opportunity on DefaultQueueEngine, scoring compatible WAITING requests and locking a single AVAILABLE compatible resource.",
                    List.of(
                            "1. CommandCentreController.handleAllocateNext() dispatches off the FX thread via ApplicationSession.allocateNextAsync().",
                            "2. DefaultQueueEngine.allocateNext() refreshes candidate eligibility via CompatibilityEvaluator.",
                            "3. SchedulingPolicy.selectCandidate(SchedulingContext) scores eligible requests (e.g. FairQueuePolicy).",
                            "4. ResourceSelectionPolicy picks a resource; FairnessDebtManager.incrementOnBypass() increments debt on bypassed compatible requests.",
                            "5. Engine emits QueueSnapshot updates back to UI observers via Platform.runLater()."),
                    List.of(
                            new JavaClassReference(
                                    "com.fairqueue.core.engine.DefaultQueueEngine",
                                    "Central thread-safe engine owning request/resource lifecycle and allocation opportunities.",
                                    List.of("allocateNext", "register", "startService", "complete"),
                                    "fairqueue-core/src/main/java/com/fairqueue/core/engine/DefaultQueueEngine.java"),
                            new JavaClassReference(
                                    "com.fairqueue.core.algorithm.FairQueuePolicy",
                                    "Full AFAS scoring implementation combining U(i), A(i), and F(i).",
                                    List.of("getName", "evaluateCandidate"),
                                    "fairqueue-core/src/main/java/com/fairqueue/core/algorithm/FairQueuePolicy.java"),
                            new JavaClassReference(
                                    "com.fairqueue.core.algorithm.FairnessDebtManager",
                                    "Centrally increments postponement debt for bypassed eligible requests.",
                                    List.of("incrementOnBypass", "normalizeDebt", "clearOnServiceStart"),
                                    "fairqueue-core/src/main/java/com/fairqueue/core/algorithm/FairnessDebtManager.java")),
                    List.of(
                            new JavaConcept("Polymorphism & Strategy Pattern", SyllabusModule.MODULE_3,
                                    "SchedulingPolicy interface implemented by FcfsPolicy, FairQueuePolicy, StaticPriorityPolicy, AgingOnlyPolicy.",
                                    "DefaultQueueEngine calls selectCandidate(context) without knowing concrete policy internals.", null),
                            new JavaConcept("Thread Safety & Background Offloading", SyllabusModule.MODULE_5,
                                    "ApplicationSession runs allocateNextAsync on a single-thread executor and returns snapshots via Platform.runLater.",
                                    "Prevents UI freeze while keeping DefaultQueueEngine synchronized.", null),
                            new JavaConcept("Exceptions & Guard Clauses", SyllabusModule.MODULE_4,
                                    "Throws InvalidRequestException / ResourceUnavailableException on illegal state transitions.",
                                    "Rejects empty queues or missing compatible resources fail-fast.", null)),
                    List.of(
                            new SourceReference("DefaultQueueEngine.allocateNext()",
                                    "fairqueue-core/src/main/java/com/fairqueue/core/engine/DefaultQueueEngine.java",
                                    "public AllocationResult allocateNext()"),
                            new SourceReference("FairQueuePolicy.evaluateCandidate()",
                                    "fairqueue-core/src/main/java/com/fairqueue/core/algorithm/FairQueuePolicy.java",
                                    "protected CandidateEvaluation evaluateCandidate(")),
                    "afas-model",
                    new QuizQuestion(
                            "In FairQueue, when a compatible WAITING request is bypassed during allocateNext(), which component updates its fairness debt?",
                            List.of("Each individual SchedulingPolicy updates debt locally",
                                    "Central FairnessDebtManager inside the core engine",
                                    "The JavaFX controller updates debt before painting the TableView"),
                            1,
                            "FairQueue enforces centralized debt ownership in the core engine via FairnessDebtManager so policies stay pure and stateless.")),

            new ComponentDescriptor(
                    "cc-queue-table",
                    "queueTable",
                    "Command Centre",
                    FXML_BASE + "command-centre.fxml",
                    "com.fairqueue.demo.controller.CommandCentreController",
                    "Live Queue TableView (Command Centre)",
                    "Displays every registered QueueRequest with live status badges (WAITING, ASSIGNED, SERVING, COMPLETED), waiting duration, aging score, and accrued fairness debt.",
                    List.of(
                            "1. TableView<QueueRequest> binds columns using cell-value factories over immutable QueueSnapshot views.",
                            "2. Selecting a row enables explicit lifecycle buttons: Start Service, Complete, Cancel, Expire.",
                            "3. Engine enforces strict WAITING -> ASSIGNED -> SERVING -> COMPLETED transitions."),
                    List.of(
                            new JavaClassReference(
                                    "com.fairqueue.core.model.QueueRequest",
                                    "Immutable domain model snapshot representing one queued service request.",
                                    List.of("getRequestId", "getStatus", "getFairnessDebt"),
                                    "fairqueue-core/src/main/java/com/fairqueue/core/model/QueueRequest.java"),
                            new JavaClassReference(
                                    "com.fairqueue.core.engine.DefaultQueueEngine",
                                    "Executes startService, complete, cancel, and expire transitions.",
                                    List.of("startService", "complete", "cancel", "expire"),
                                    "fairqueue-core/src/main/java/com/fairqueue/core/engine/DefaultQueueEngine.java")),
                    List.of(
                            new JavaConcept("Encapsulation & Immutability", SyllabusModule.MODULE_2,
                                    "QueueRequest fields are private final and defensive-copied; only engine coordinates state transitions.",
                                    "UI controllers cannot mutate QueueRequest fields directly.", null),
                            new JavaConcept("Generics & Observable Collections", SyllabusModule.MODULE_4,
                                    "ObservableList<QueueRequest> and TableView<QueueRequest> ensure compile-time type safety.",
                                    "Eliminates unchecked casts when filtering or sorting rows.", null)),
                    List.of(
                            new SourceReference("DefaultQueueEngine.startService()",
                                    "fairqueue-core/src/main/java/com/fairqueue/core/engine/DefaultQueueEngine.java",
                                    "public QueueRequest startService(")),
                    "queue-fundamentals",
                    new QuizQuestion(
                            "What state immediately follows allocateNext() before startService(requestId) is invoked?",
                            List.of("COMPLETED", "SERVING", "ASSIGNED"),
                            2,
                            "allocateNext() transitions the request to ASSIGNED while keeping startService() explicit.")),

            new ComponentDescriptor(
                    "cc-policy-selector",
                    "policySelector",
                    "Command Centre",
                    FXML_BASE + "command-centre.fxml",
                    "com.fairqueue.demo.controller.CommandCentreController",
                    "Scheduling Policy Selector (Command Centre)",
                    "Switches the active SchedulingPolicy implementation in DefaultQueueEngine without resetting registered requests or resources.",
                    List.of(
                            "1. ComboBox<PolicyCatalog.SchedulingPolicyOption> fires handlePolicyChanged().",
                            "2. PolicyCatalog.SchedulingPolicyOption instantiates the matching SchedulingPolicy supplier.",
                            "3. DefaultQueueEngine.setSchedulingPolicy() swaps the strategy object safely."),
                    List.of(
                            new JavaClassReference(
                                    "com.fairqueue.core.algorithm.AbstractScoringPolicy",
                                    "Template abstract base class normalizing scores, tie-breaking, and score quantization.",
                                    List.of("selectCandidate"),
                                    "fairqueue-core/src/main/java/com/fairqueue/core/algorithm/AbstractScoringPolicy.java"),
                            new JavaClassReference(
                                    "com.fairqueue.demo.state.PolicyCatalog$SchedulingPolicyOption",
                                    "Maps enum options to concrete SchedulingPolicy factories.",
                                    List.of("createPolicy", "fromPolicyName", "getDisplayName"),
                                    "fairqueue-demo/src/main/java/com/fairqueue/demo/state/PolicyCatalog.java")),
                    List.of(
                            new JavaConcept("Abstract Classes & Template Method", SyllabusModule.MODULE_3,
                                    "AbstractScoringPolicy implements selectCandidate() once while subclasses override evaluateCandidate().",
                                    "Avoids duplicating sorting and tie-breaking across FairQueuePolicy, AgingOnlyPolicy, and StaticPriorityPolicy.", null)),
                    List.of(
                            new SourceReference("AbstractScoringPolicy.selectCandidate()",
                                    "fairqueue-core/src/main/java/com/fairqueue/core/algorithm/AbstractScoringPolicy.java",
                                    "public final PolicySelection selectCandidate(")),
                    "fcfs",
                    new QuizQuestion(
                            "Why does AbstractScoringPolicy quantize double scores to 1e-11 precision before sorting?",
                            List.of("To avoid floating-point comparison noise breaking Comparator strict weak ordering",
                                    "To force FCFS to consider urgency scores",
                                    "To persist JSON faster"),
                            0,
                            "Quantization guarantees antisymmetric, transitive Comparator behavior during List.sort().")),

            new ComponentDescriptor(
                    "cc-resource-table",
                    "resourceTable",
                    "Command Centre",
                    FXML_BASE + "command-centre.fxml",
                    "com.fairqueue.demo.controller.CommandCentreController",
                    "Service Resources Table (Command Centre)",
                    "Lists all service desks/servers with their capability tags, availability state (AVAILABLE, BUSY, OFFLINE), served count, and busy time.",
                    List.of(
                            "1. CompatibilityEvaluator validates res.status == AVAILABLE and res.capabilities.containsAll(req.requiredCapabilities).",
                            "2. ResourceSelectionPolicy selects among compatible resources (Capability Specificity, Least Utilized, First Available).",
                            "3. Toggle Avail/Offline invokes DefaultQueueEngine.setResourceStatus()."),
                    List.of(
                            new JavaClassReference(
                                    "com.fairqueue.core.engine.CompatibilityEvaluator",
                                    "Evaluates hard capability matching before candidate scoring runs.",
                                    List.of("supportsCapabilities", "isEligible", "findCompatibleAvailableResources"),
                                    "fairqueue-core/src/main/java/com/fairqueue/core/engine/CompatibilityEvaluator.java"),
                            new JavaClassReference(
                                    "com.fairqueue.core.config.CapabilitySpecificityFirstPolicy",
                                    "Prefers specialists with minimal unused capability excess.",
                                    List.of("selectResource", "getName"),
                                    "fairqueue-core/src/main/java/com/fairqueue/core/config/CapabilitySpecificityFirstPolicy.java")),
                    List.of(
                            new JavaConcept("Sets & Set Inclusion Logic", SyllabusModule.MODULE_4,
                                    "Capabilities use immutable Set<String> checked via containsAll().",
                                    "Provides O(k) deterministic capability compatibility checks.", null),
                            new JavaConcept("Control Loops & Filtering", SyllabusModule.MODULE_1,
                                    "Loops over resource lists filter AVAILABLE and capability-compatible candidates.",
                                    "Core decision loop in CompatibilityEvaluator.",
                                    "Illustrative Educational Example (Not native here): while/do-while input retry menus are taught separately in Module 1 labs.")),
                    List.of(
                            new SourceReference("CompatibilityEvaluator.findCompatibleAvailableResources()",
                                    "fairqueue-core/src/main/java/com/fairqueue/core/engine/CompatibilityEvaluator.java",
                                    "public List<ServiceResource> findCompatibleAvailableResources(")),
                    "resource-compatibility",
                    new QuizQuestion(
                            "When will a resource with [GENERAL, CARDIAC] capabilities serve a [GENERAL] request under Capability Specificity First?",
                            List.of("Only when no pure [GENERAL] compatible desk is available",
                                    "Always before pure [GENERAL] desks",
                                    "Never, capability excess forbids matching"),
                            0,
                            "Capability Specificity First prefers minimum excess capabilities so specialists remain free for harder arrivals.")),

            new ComponentDescriptor(
                    "ae-candidate-table",
                    "candidateTable",
                    "Allocation Explorer",
                    FXML_BASE + "allocation-explorer.fxml",
                    "com.fairqueue.demo.controller.AllocationExplorerController",
                    "Candidate Score Breakdown Table (Allocation Explorer)",
                    "Inspects immutable decision-time U(i), wU, A(i), wA, F(i), wF, final composite score S(i), and compatible resources recorded during an allocation.",
                    List.of(
                            "1. Selecting an AllocationDecisionRecord populates TableView<CandidateScoreBreakdown>.",
                            "2. Each row shows exact weights used at that decision timestamp, preserving historical provenance even if engine weights change later."),
                    List.of(
                            new JavaClassReference(
                                    "com.fairqueue.core.model.CandidateScoreBreakdown",
                                    "Immutable value class capturing decision-time per-candidate scoring terms.",
                                    List.of("getRank", "getRequestId", "getFinalScore"),
                                    "fairqueue-core/src/main/java/com/fairqueue/core/model/CandidateScoreBreakdown.java"),
                            new JavaClassReference(
                                    "com.fairqueue.core.algorithm.PriorityCalculator",
                                    "Pure arithmetic evaluator for S(i) = wU*U + wA*A + wF*F.",
                                    List.of("calculateAfasScore"),
                                    "fairqueue-core/src/main/java/com/fairqueue/core/algorithm/PriorityCalculator.java")),
                    List.of(
                            new JavaConcept("Java Records & Value Objects", SyllabusModule.MODULE_2,
                                    "CandidateScoreBreakdown is an immutable Java record preserving decision history.",
                                    "Eliminates boilerplate constructors/equals/hashCode while preventing post-decision tampering.", null)),
                    List.of(
                            new SourceReference("PriorityCalculator.calculateAfasScore()",
                                    "fairqueue-core/src/main/java/com/fairqueue/core/algorithm/PriorityCalculator.java",
                                    "public double calculateAfasScore(")),
                    "afas-model",
                    new QuizQuestion(
                            "Why do historical AllocationDecisionRecords keep past decision-time weights?",
                            List.of("So later WeightProfile changes do not falsify past audit explanations",
                                    "Because TableView cannot bind live doubles",
                                    "To reduce memory usage"),
                            0,
                            "Decision auditability requires immutable decision-time weight provenance.")),

            new ComponentDescriptor(
                    "ft-timeline-table",
                    "timelineTable",
                    "Fairness Timeline",
                    FXML_BASE + "fairness-timeline.fxml",
                    "com.fairqueue.demo.controller.FairnessTimelineController",
                    "Fairness & Lifecycle Timeline Table",
                    "Chronological event audit trail showing ENQUEUED, ALLOCATED, BYPASSED_DEBT_INCREMENTED, SERVICE_STARTED, and COMPLETED events.",
                    List.of(
                            "1. AllocationCoordinator appends QueueTimelineEvent items atomically on every lifecycle or debt event.",
                            "2. FairnessTimelineController filters events by selected requestId or event type."),
                    List.of(
                            new JavaClassReference(
                                    "com.fairqueue.core.model.QueueTimelineEvent",
                                    "Immutable chronological trace entry capturing request ID, event type, and fairness debt.",
                                    List.of("getSequenceNumber", "getRequestId", "getEventType"),
                                    "fairqueue-core/src/main/java/com/fairqueue/core/model/QueueTimelineEvent.java")),
                    List.of(
                            new JavaConcept("Enums & Exhaustive Switch Expressions", SyllabusModule.MODULE_1,
                                    "QueueEventType enum categorizes every lifecycle transition cleanly without magic strings.",
                                    "Enables type-safe filtering and badge formatting in JavaFX.", null)),
                    List.of(
                            new SourceReference("FairnessDebtManager.normalizeDebt()",
                                    "fairqueue-core/src/main/java/com/fairqueue/core/algorithm/FairnessDebtManager.java",
                                    "public double normalizeDebt(")),
                    "fairness-debt",
                    new QuizQuestion(
                            "When is accumulated fairness debt reset for a request?",
                            List.of("Immediately when allocateNext() selects it",
                                    "Only when startService() transitions it to SERVING",
                                    "Never"),
                            1,
                            "Debt clears via FairnessDebtManager.clearOnServiceStart() when actual service starts.")),

            new ComponentDescriptor(
                    "de-domain-list",
                    "domainListView",
                    "Domain Explorer",
                    FXML_BASE + "domain-explorer.fxml",
                    "com.fairqueue.demo.controller.DomainExplorerController",
                    "Domain Profile Registry List",
                    "Switches the framework cleanly between Hospital Emergency Triage, Cloud IT Service Desk, Bank Branch Operations, and University IT Help Desk.",
                    List.of(
                            "1. DomainRegistry holds DomainAdapter implementations.",
                            "2. DomainAdapter.evaluateUrgency() maps domain severity categories into core normalized U(i) in [0, 1].",
                            "3. Saving domain configuration persists DomainConfigRecord via ProfileStorage."),
                    List.of(
                            new JavaClassReference(
                                    "com.fairqueue.core.integration.DomainAdapter",
                                    "Interface isolating domain priority logic from core scheduling.",
                                    List.of("getDomainId", "evaluateUrgency", "toQueueRequest"),
                                    "fairqueue-core/src/main/java/com/fairqueue/core/integration/DomainAdapter.java"),
                            new JavaClassReference(
                                    "com.fairqueue.core.integration.DomainRegistry",
                                    "Catalog container indexing registered domains by domainId.",
                                    List.of("listAll", "findById", "requireById"),
                                    "fairqueue-core/src/main/java/com/fairqueue/core/integration/DomainRegistry.java")),
                    List.of(
                            new JavaConcept("Adapter Pattern & Decoupled Architecture", SyllabusModule.MODULE_3,
                                    "AbstractDomainAdapter translates domain-specific requests into generic QueueRequest objects.",
                                    "Proves fairqueue-core stays 100% domain-independent.", null)),
                    List.of(
                            new SourceReference("DomainAdapter Interface",
                                    "fairqueue-core/src/main/java/com/fairqueue/core/integration/DomainAdapter.java",
                                    "public interface DomainAdapter")),
                    "multi-domain",
                    new QuizQuestion(
                            "Does fairqueue-core import any healthcare or banking classes directly?",
                            List.of("No — domains enter only through the DomainAdapter / DomainProfile SPI",
                                    "Yes, Emergency Department enums live in DefaultQueueEngine",
                                    "Only for AHP weights"),
                            0,
                            "Core scheduling depends solely on normalized numeric urgency U(i) and String capability tokens.")),

            new ComponentDescriptor(
                    "ahp-apply-btn",
                    "applyComputedBtn",
                    "AHP Policy Studio",
                    FXML_BASE + "ahp-policy-studio.fxml",
                    "com.fairqueue.demo.controller.AhpPolicyStudioController",
                    "Apply AHP Weights Button (AHP Policy Studio)",
                    "Computes Principal Eigenvector / Column-Average weights (wU, wA, wF) and Consistency Ratio CR from Saaty 1-9 pairwise judgments, then updates QueueProfile.",
                    List.of(
                            "1. PairwiseComparisonMatrix constructs reciprocal 3x3 matrix from U-vs-A, U-vs-F, A-vs-F sliders/combos.",
                            "2. AhpWeightCalculator.buildThreeCriterionProfile() derives weights and ConsistencyAnalyzer computes lambda_max, CI, and CR = CI / 0.58.",
                            "3. If CR >= 0.10, explicit acknowledgement is required before applying to engine."),
                    List.of(
                            new JavaClassReference(
                                    "com.fairqueue.core.ahp.AhpWeightCalculator",
                                    "Solves 3x3 AHP weight vector and validates sum == 1.0.",
                                    List.of("calculateWeights", "buildThreeCriterionProfile"),
                                    "fairqueue-core/src/main/java/com/fairqueue/core/ahp/AhpWeightCalculator.java"),
                            new JavaClassReference(
                                    "com.fairqueue.core.ahp.ConsistencyAnalyzer",
                                    "Computes eigenvalue consistency metrics (CI and CR).",
                                    List.of("analyze"),
                                    "fairqueue-core/src/main/java/com/fairqueue/core/ahp/ConsistencyAnalyzer.java")),
                    List.of(
                            new JavaConcept("2D Arrays & Numerical Iteration", SyllabusModule.MODULE_1,
                                    "PairwiseComparisonMatrix uses double[][] matrices and power-iteration loops for principal eigenvectors.",
                                    "Demonstrates multi-dimensional array algorithms in OOP Java.", null)),
                    List.of(
                            new SourceReference("AhpWeightCalculator.buildThreeCriterionProfile()",
                                    "fairqueue-core/src/main/java/com/fairqueue/core/ahp/AhpWeightCalculator.java",
                                    "public WeightProfile buildThreeCriterionProfile(")),
                    "ahp-pairwise",
                    new QuizQuestion(
                            "What Saaty threshold indicates that pairwise AHP judgments are inconsistent and require caution?",
                            List.of("CR < 0.01", "CR >= 0.10", "wU + wA + wF == 1.0"),
                            1,
                            "Saaty's AHP considers Consistency Ratio CR >= 0.10 inconsistent for n = 3 (RI = 0.58).")),

            new ComponentDescriptor(
                    "pc-run-btn",
                    "runComparisonBtn",
                    "Policy Comparison",
                    FXML_BASE + "policy-comparison.fxml",
                    "com.fairqueue.demo.controller.PolicyComparisonController",
                    "Run Policy Comparison Button",
                    "Executes FCFS, Static Priority, Aging Only, Aging+Debt, and FairQueue AFAS against identical simulated workloads using SimulatedClock.",
                    List.of(
                            "1. PolicyComparisonController delegates selected targets to ApplicationSession.runPolicyComparison().",
                            "2. WorkloadComparisonRunner instantiates a fresh DefaultQueueEngine + SimulatedClock per policy.",
                            "3. Returns comparable average wait, max wait, bypass count, and utilization charts."),
                    List.of(
                            new JavaClassReference(
                                    "com.fairqueue.simulation.WorkloadComparisonRunner",
                                    "Drives discrete-event comparison across multiple policies with identical inputs.",
                                    List.of("comparePolicies", "runSingle"),
                                    "fairqueue-simulation/src/main/java/com/fairqueue/simulation/WorkloadComparisonRunner.java")),
                    List.of(
                            new JavaConcept("Clock Abstraction & Dependency Injection", SyllabusModule.MODULE_3,
                                    "DefaultQueueEngine accepts java.time.Clock, allowing Wall-Clock in UI and SimulatedClock in experiments.",
                                    "Makes multi-hour discrete simulations execute deterministically in milliseconds.", null)),
                    List.of(
                            new SourceReference("WorkloadComparisonRunner.comparePolicies()",
                                    "fairqueue-simulation/src/main/java/com/fairqueue/simulation/WorkloadComparisonRunner.java",
                                    "public List<PolicyComparisonMetrics> comparePolicies(")),
                    "waiting-time-aging",
                    new QuizQuestion(
                            "How do experiments simulate hours of queue traffic within milliseconds?",
                            List.of("Thread.sleep() calls scaled down",
                                    "Injecting SimulatedClock into DefaultQueueEngine and advancing synthetic instants directly",
                                    "Modifying system OS time"),
                            1,
                            "Clock dependency injection lets simulations advance discrete event timestamps instantaneously and deterministically.")),

            new ComponentDescriptor(
                    "sb-validate-btn",
                    "validateScenarioBtn",
                    "Scenario Builder",
                    FXML_BASE + "scenario-builder.fxml",
                    "com.fairqueue.demo.controller.ScenarioBuilderController",
                    "Validate Scenario Button (Scenario Builder)",
                    "Validates custom scenarios for unique IDs, non-negative arrivals, positive durations, and capability feasibility against active resources.",
                    List.of(
                            "1. ScenarioValidator.validate(customScenario, domainProfile) checks every resource & request.",
                            "2. Distinguishes hard errors (blocking) from non-blocking advisories (e.g., intentionally unservable capabilities).",
                            "3. Saving writes atomic UTF-8 JSON to data/scenarios/ via AtomicFileStore."),
                    List.of(
                            new JavaClassReference(
                                    "com.fairqueue.simulation.ScenarioValidator",
                                    "Validates request/resource invariants and domain urgency mapping before save.",
                                    List.of("validate"),
                                    "fairqueue-simulation/src/main/java/com/fairqueue/simulation/ScenarioValidator.java"),
                            new JavaClassReference(
                                    "com.fairqueue.simulation.persistence.AtomicFileStore",
                                    "Performs crash-safe atomic temp-file writes to UTF-8 disk storage.",
                                    List.of("writeAtomicUtf8", "resolveDefaultDataRoot"),
                                    "fairqueue-simulation/src/main/java/com/fairqueue/simulation/persistence/AtomicFileStore.java")),
                    List.of(
                            new JavaConcept("NIO File I/O & Atomic Writes", SyllabusModule.MODULE_5,
                                    "AtomicFileStore writes temporary sibling files then invokes Files.move(..., ATOMIC_MOVE / REPLACE_EXISTING).",
                                    "Prevents half-written JSON files on unexpected termination.", null)),
                    List.of(
                            new SourceReference("AtomicFileStore.writeAtomicUtf8()",
                                    "fairqueue-simulation/src/main/java/com/fairqueue/simulation/persistence/AtomicFileStore.java",
                                    "public static void writeAtomicUtf8(")),
                    "persistence-atomic-io",
                    new QuizQuestion(
                            "Why does AtomicFileStore write to a temp file and call Files.move rather than overwriting directly?",
                            List.of("To prevent partial/corrupted JSON if the process crashes mid-write",
                                    "Because Java cannot overwrite .json files",
                                    "To compress JSON with ZIP"),
                            0,
                            "Temp-write + move guarantees readers see either the old valid file or the complete new file.")),

            new ComponentDescriptor(
                    "el-run-btn",
                    "runExperimentBtn",
                    "Experiment Lab",
                    FXML_BASE + "experiment-lab.fxml",
                    "com.fairqueue.demo.controller.ExperimentLabController",
                    "Run Experiment Button (Async Deterministic & Seeded Stochastic)",
                    "Runs reproducible multi-policy, multi-repetition experiments with cancellation support, SplitMix64 seeded jitter, median/p95 waiting times, and Jain's Fairness Index.",
                    List.of(
                            "1. ExperimentLabController builds ExperimentConfig and submits work via ApplicationSession.runExperimentAsync().",
                            "2. ExperimentRunner executes each repetition against identical generated workloads across policies.",
                            "3. Computes exact median, nearest-rank p95, urgent response time, starvation count, Jain's J, and min/max/mean/stdDev."),
                    List.of(
                            new JavaClassReference(
                                    "com.fairqueue.simulation.ExperimentRunner",
                                    "Executes deterministic & seeded stochastic experiments and statistical metrics.",
                                    List.of("execute", "calculateMedian", "calculateNearestRankPercentile", "calculateJainsFairnessIndex"),
                                    "fairqueue-simulation/src/main/java/com/fairqueue/simulation/ExperimentRunner.java")),
                    List.of(
                            new JavaConcept("Concurrency, AtomicBoolean & Worker Executors", SyllabusModule.MODULE_5,
                                    "Background ExecutorService executes simulation loops while AtomicBoolean signals cooperative cancellation.",
                                    "Keeps JavaFX Application Thread responsive for Cancel & live ProgressBar.", null)),
                    List.of(
                            new SourceReference("ExperimentRunner.calculateJainsFairnessIndex()",
                                    "fairqueue-simulation/src/main/java/com/fairqueue/simulation/ExperimentRunner.java",
                                    "public static Double calculateJainsFairnessIndex(")),
                    "parameter-sweeps-pareto",
                    new QuizQuestion(
                            "How does ExperimentRunner keep stochastic comparisons fair across competing scheduling policies?",
                            List.of("It uses the same repetition-derived seed per repetition across every policy so identical arrivals/durations are tested",
                                    "It resets the random seed randomly per policy",
                                    "It only runs stochastic mode for FCFS"),
                            0,
                            "Common random numbers (same per-repetition seed across policies) ensure observed differences come strictly from policy logic.")),

            new ComponentDescriptor(
                    "er-export-pdf",
                    "exportPdfBtn",
                    "Experiment Reports",
                    FXML_BASE + "experiment-reports.fxml",
                    "com.fairqueue.demo.controller.ExperimentReportsController",
                    "Export PDF Report Button (Experiment Reports)",
                    "Writes a dependency-free multi-page PDF 1.4 report including methodology, statistical tables, vector bar charts, and observations.",
                    List.of(
                            "1. Opens JavaFX FileChooser for destination .pdf path.",
                            "2. ApplicationSession.exportReportPdf() delegates to PdfReportExporter.",
                            "3. Generates raw PDF content streams (%PDF-1.4, Helvetica text, vector bars, %%EOF) with zero external libraries."),
                    List.of(
                            new JavaClassReference(
                                    "com.fairqueue.simulation.report.PdfReportExporter",
                                    "Builds valid PDF 1.4 byte streams and vector horizontal comparison charts directly in Java.",
                                    List.of("exportToFile", "toPdfBytes"),
                                    "fairqueue-simulation/src/main/java/com/fairqueue/simulation/report/PdfReportExporter.java")),
                    List.of(
                            new JavaConcept("Binary Output Streams & Byte Encoding", SyllabusModule.MODULE_5,
                                    "ByteArrayOutputStream and ISO-8859-1 PDF object byte-offset tables built cleanly via Files.write().",
                                    "Zero external PDF dependencies required.", null)),
                    List.of(
                            new SourceReference("PdfReportExporter.toPdfBytes()",
                                    "fairqueue-simulation/src/main/java/com/fairqueue/simulation/report/PdfReportExporter.java",
                                    "public byte[] toPdfBytes(")),
                    "persistence-atomic-io",
                    new QuizQuestion(
                            "How does FairQueue generate PDF reports without third-party dependencies?",
                            List.of("By generating compliant PDF 1.4 xref byte-offset objects and vector rectangle streams natively in Java",
                                    "By printing HTML to an external browser binary",
                                    "By renaming a CSV file to .pdf"),
                            0,
                            "PdfReportExporter and ResearchPdfExporter construct compliant PDF 1.4 documents with exact byte-offset cross-reference tables.")),

            new ComponentDescriptor(
                    "arl-run-sweep",
                    "runSweepBtn",
                    "Advanced Research Lab",
                    FXML_BASE + "advanced-research-lab.fxml",
                    "com.fairqueue.demo.controller.AdvancedResearchLabController",
                    "Run Research Sweep Button (Advanced Research Lab)",
                    "Executes validated multi-dimensional parameter sweeps across weight grids, load scaling, capacity shifts, and durations, retaining partial results on cancellation.",
                    List.of(
                            "1. ParameterSweepValidator expands dimensions and enforces safety combination limits.",
                            "2. ParameterSweepRunner invokes WorkloadTransformer per combination and delegates execution to ExperimentRunner.",
                            "3. ParetoAnalyzer + ResearchInsightGenerator derive non-dominated frontier points and factual conclusions."),
                    List.of(
                            new JavaClassReference(
                                    "com.fairqueue.simulation.sweep.ParameterSweepRunner",
                                    "Coordinates parameter expansion, workload transformation, cancellation handling, Pareto & insight generation.",
                                    List.of("execute"),
                                    "fairqueue-simulation/src/main/java/com/fairqueue/simulation/sweep/ParameterSweepRunner.java"),
                            new JavaClassReference(
                                    "com.fairqueue.simulation.sweep.ParameterSweepValidator",
                                    "Validates weight sums, grid step divisors, offline counts, and combination limits.",
                                    List.of("validateAndExpand"),
                                    "fairqueue-simulation/src/main/java/com/fairqueue/simulation/sweep/ParameterSweepValidator.java")),
                    List.of(
                            new JavaConcept("Custom Unchecked Exceptions for Partial Recovery", SyllabusModule.MODULE_4,
                                    "SweepCancelledException extends CancellationException and carries completed partial ParameterSweepReport results.",
                                    "Lets UI display and save partial progress instead of discarding completed combinations.", null)),
                    List.of(
                            new SourceReference("ParameterSweepRunner.execute()",
                                    "fairqueue-simulation/src/main/java/com/fairqueue/simulation/sweep/ParameterSweepRunner.java",
                                    "public ParameterSweepReport execute(")),
                    "parameter-sweeps-pareto",
                    new QuizQuestion(
                            "When Arrival Load Multiplier is set to 2.0x in WorkloadTransformer, what happens to request arrival offsets?",
                            List.of("Arrival offsets are halved (t / 2.0), compressing inter-arrival gaps to double arrival demand",
                                    "Arrival offsets double (t * 2.0)",
                                    "All capabilities are replaced with wildcard desks"),
                            0,
                            "Higher load multipliers compress arrival intervals while strictly preserving resource capability sets.")),

            new ComponentDescriptor(
                    "arl-heatmap-grid",
                    "heatmapGrid",
                    "Advanced Research Lab",
                    FXML_BASE + "advanced-research-lab.fxml",
                    "com.fairqueue.demo.controller.AdvancedResearchLabController",
                    "Interactive Research Heatmap Matrix",
                    "Renders color-scaled 2D grids from HeatmapMatrixData (Weight Simplex wU vs wF, Load vs Capacity, or Combo vs Policy) with hover values and click-to-drill-down.",
                    List.of(
                            "1. HeatmapMatrixData.build() indexes completed combination metrics along 2 axes.",
                            "2. AdvancedResearchLabController renders VBox cells shaded cleanly from poor (red/amber) to favorable (teal).",
                            "3. Clicking any cell selects that exact ParameterCombination in the Drill-Down tab."),
                    List.of(
                            new JavaClassReference(
                                    "com.fairqueue.simulation.sweep.HeatmapMatrixData",
                                    "Constructs typed 2D metric matrices without hardcoding fake values.",
                                    List.of("build"),
                                    "fairqueue-simulation/src/main/java/com/fairqueue/simulation/sweep/HeatmapMatrixData.java"),
                            new JavaClassReference(
                                    "com.fairqueue.simulation.sweep.ParetoAnalyzer",
                                    "Computes multi-objective non-dominated Pareto candidates.",
                                    List.of("analyze", "dominates"),
                                    "fairqueue-simulation/src/main/java/com/fairqueue/simulation/sweep/ParetoAnalyzer.java")),
                    List.of(
                            new JavaConcept("Functional Interfaces & Streams", SyllabusModule.MODULE_4,
                                    "Function<PolicyExperimentMetrics, Optional<Double>> passes metric extractors cleanly into HeatmapMatrixData.build().",
                                    "Decouples matrix building from any specific metric.", null)),
                    List.of(
                            new SourceReference("HeatmapMatrixData.build()",
                                    "fairqueue-simulation/src/main/java/com/fairqueue/simulation/sweep/HeatmapMatrixData.java",
                                    "public static HeatmapMatrixData build(")),
                    "parameter-sweeps-pareto",
                    new QuizQuestion(
                            "If a metric in HeatmapMatrixData is Jain's Fairness Index (where higher is better), how should colors scale?",
                            List.of("Higher Jain's values map to favorable green/teal shading, opposite of Avg Wait",
                                    "Lower values always look better",
                                    "All cells are identical gray"),
                            0,
                            "AdvancedResearchLabController flips normalization direction via ResearchMetric.isHigherIsBetter().")),

            new ComponentDescriptor(
                    "ce-calc-result",
                    "calcResultLabel",
                    "Concept Explorer",
                    FXML_BASE + "concept-explorer.fxml",
                    "com.fairqueue.demo.controller.ConceptExplorerController",
                    "Interactive AFAS Score Sandbox Result",
                    "Educational calculator invoking core PriorityCalculator.calculateAfasScore() on user U, A, F inputs without touching live DefaultQueueEngine state.",
                    List.of(
                            "1. Reads sanitized [0, 1] inputs from calcUField, calcAField, calcFField and weight fields.",
                            "2. Builds temporary WeightProfile and calls core PriorityCalculator.calculateAfasScore().",
                            "3. Renders term-by-term mathematical breakdown clearly in calcResultLabel."),
                    List.of(
                            new JavaClassReference(
                                    "com.fairqueue.demo.controller.ConceptExplorerController",
                                    "Drives concept catalog search, syllabus exploration, quizzes, and educational calculator.",
                                    List.of("initialize", "bind"),
                                    "fairqueue-demo/src/main/java/com/fairqueue/demo/controller/ConceptExplorerController.java")),
                    List.of(
                            new JavaConcept("Stateless Pure Functions", SyllabusModule.MODULE_2,
                                    "PriorityCalculator has zero mutable state and performs deterministic double calculations.",
                                    "Safe to share directly between Core Engine and Educational Sandbox.", null)),
                    List.of(
                            new SourceReference("ConceptCatalog.allConcepts()",
                                    "fairqueue-demo/src/main/java/com/fairqueue/demo/concepts/ConceptCatalog.java",
                                    "public static List<ConceptTopic> allConcepts()")),
                    "oop-companion-architecture",
                    new QuizQuestion(
                            "Does changing U, A, F in Concept Explorer's Sandbox alter the active engine's requests or fairness debt?",
                            List.of("No — it calls PriorityCalculator on ephemeral values solely for learning",
                                    "Yes, it updates the top WAITING request",
                                    "Yes, it persists weights to disk"),
                            0,
                            "The Sandbox is strictly read-only relative to live engine operations."))
    );

    private ComponentRegistry() {
    }

    public static List<ComponentDescriptor> allDescriptors() {
        return DESCRIPTORS;
    }

    public static Optional<ComponentDescriptor> findById(String componentId) {
        if (componentId == null) {
            return Optional.empty();
        }
        return DESCRIPTORS.stream()
                .filter(d -> d.componentId().equals(componentId))
                .findFirst();
    }

    public static Optional<ComponentDescriptor> findByFxIdAndWorkspace(String fxId, String workspaceName) {
        if (fxId == null || fxId.isBlank()) {
            return Optional.empty();
        }
        return DESCRIPTORS.stream()
                .filter(d -> d.fxId().equals(fxId)
                        && (workspaceName == null || workspaceName.isBlank()
                        || d.workspaceName().equalsIgnoreCase(workspaceName)))
                .findFirst();
    }

    public static List<ComponentDescriptor> findByWorkspace(String workspaceName) {
        if (workspaceName == null || workspaceName.isBlank()) {
            return DESCRIPTORS;
        }
        return DESCRIPTORS.stream()
                .filter(d -> d.workspaceName().equalsIgnoreCase(workspaceName))
                .toList();
    }
}
