package com.fairqueue.app.concepts;

import java.util.List;
import java.util.Optional;

/**
 * Authoritative registry mapping interactive web UI controls across all 11 FairQueue workspaces
 * to their REST endpoints, authentic Java execution flows, classes/methods, syllabus modules,
 * and repository source-code references.
 */
public final class WebComponentRegistry {

    private static final List<WebComponentDescriptor> DESCRIPTORS = List.of(
            new WebComponentDescriptor(
                    "cc-allocate-next",
                    "cc-allocate-next-btn",
                    "allocateNextBtn",
                    "command-centre",
                    "Command Centre",
                    "POST /api/v1/allocations/next",
                    "Allocate Next Action (Command Centre)",
                    "Triggers one atomic allocation opportunity in Java on DefaultQueueEngine, scoring compatible WAITING requests and locking a single AVAILABLE compatible resource.",
                    List.of(
                            "1. Frontend issues POST /api/v1/allocations/next with duplicate-submit guard.",
                            "2. FairQueueApplicationService.allocateNext() delegates to DefaultQueueEngine.allocateNext().",
                            "3. AllocationCoordinator filters compatibility via CompatibilityEvaluator and delegates scoring to SchedulingPolicy.",
                            "4. ResourceSelectionPolicy picks a compatible resource; FairnessDebtManager.incrementOnBypass() updates bypassed eligible requests.",
                            "5. API returns the AllocationResultDto and updated QueueSnapshot."),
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
                            new JavaConcept("Thread Safety & ReentrantLock", SyllabusModule.MODULE_5,
                                    "DefaultQueueEngine protects queue/resource state with ReentrantLock while notifying listeners outside the lock.",
                                    "Guarantees concurrent REST requests cannot double-allocate a resource.", null),
                            new JavaConcept("Exceptions & Guard Clauses", SyllabusModule.MODULE_4,
                                    "Throws InvalidRequestException / ResourceUnavailableException on illegal state transitions.",
                                    "Mapped cleanly to HTTP 400/409 responses by the REST API.", null)),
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
                                    "The JavaScript frontend updates debt before rendering the table"),
                            1,
                            "FairQueue enforces centralized debt ownership in the Java core engine via FairnessDebtManager so policies stay pure and stateless.")),

            new WebComponentDescriptor(
                    "cc-queue-table",
                    "cc-queue-table",
                    "queueTable",
                    "command-centre",
                    "Command Centre",
                    "GET /api/v1/queue/requests & POST /api/v1/queue/requests/{id}/{start|complete|cancel|expire}",
                    "Live Queue Table (Command Centre)",
                    "Displays every registered QueueRequest with live status badges (WAITING, ASSIGNED, SERVING, COMPLETED), waiting duration, Java-computed aging preview, and accrued fairness debt.",
                    List.of(
                            "1. Table renders immutable QueueSnapshot entries fetched from Java.",
                            "2. Row actions trigger explicit lifecycle transitions: Start Service, Complete, Cancel, Expire.",
                            "3. DefaultQueueEngine enforces strict WAITING -> ASSIGNED -> SERVING -> COMPLETED transitions."),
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
                                    "Frontend and API layers cannot mutate QueueRequest fields directly.", null),
                            new JavaConcept("Enums & State Machine Validation", SyllabusModule.MODULE_4,
                                    "RequestStatus.requireValidTransition() enforces legal lifecycle edges.",
                                    "Prevents skipping ASSIGNED -> COMPLETED without startService().", null)),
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

            new WebComponentDescriptor(
                    "cc-policy-selector",
                    "cc-policy-selector",
                    "policySelector",
                    "command-centre",
                    "Command Centre",
                    "PUT /api/v1/application/policies",
                    "Scheduling Policy Selector (Command Centre)",
                    "Switches the active SchedulingPolicy implementation in DefaultQueueEngine without resetting registered requests or resources.",
                    List.of(
                            "1. Selecting a policy issues PUT /api/v1/application/policies.",
                            "2. PolicyCatalog.SchedulingPolicyOption instantiates the matching SchedulingPolicy supplier.",
                            "3. DefaultQueueEngine.setSchedulingPolicy() swaps the strategy object safely under lock."),
                    List.of(
                            new JavaClassReference(
                                    "com.fairqueue.core.algorithm.AbstractScoringPolicy",
                                    "Template abstract base class normalizing scores, tie-breaking, and score quantization.",
                                    List.of("selectCandidate"),
                                    "fairqueue-core/src/main/java/com/fairqueue/core/algorithm/AbstractScoringPolicy.java"),
                            new JavaClassReference(
                                    "com.fairqueue.app.service.PolicyCatalog$SchedulingPolicyOption",
                                    "Maps enum options to concrete SchedulingPolicy factories.",
                                    List.of("createPolicy", "fromPolicyName", "getDisplayName"),
                                    "fairqueue-application/src/main/java/com/fairqueue/app/service/PolicyCatalog.java")),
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

            new WebComponentDescriptor(
                    "cc-resource-table",
                    "cc-resource-table",
                    "resourceTable",
                    "command-centre",
                    "Command Centre",
                    "GET /api/v1/resources & PUT /api/v1/resources/{id}/status",
                    "Service Resources Table (Command Centre)",
                    "Lists all service desks/servers with capability tags, availability state (AVAILABLE, BUSY, OFFLINE), served count, and busy time.",
                    List.of(
                            "1. CompatibilityEvaluator validates res.status == AVAILABLE and res.capabilities.containsAll(req.requiredCapabilities).",
                            "2. ResourceSelectionPolicy selects among compatible resources (Capability Specificity, Least Utilized, First Available).",
                            "3. Toggling Available/Offline invokes PUT /api/v1/resources/{id}/status -> DefaultQueueEngine.setResourceStatus()."),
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
                                    "Provides deterministic capability compatibility checks.", null),
                            new JavaConcept("Control Loops & Filtering", SyllabusModule.MODULE_1,
                                    "Loops over resource lists filter AVAILABLE and capability-compatible candidates.",
                                    "Core decision loop in CompatibilityEvaluator.", null)),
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

            new WebComponentDescriptor(
                    "ae-candidate-table",
                    "ae-candidate-table",
                    "candidateTable",
                    "allocation-explorer",
                    "Allocation Explorer",
                    "GET /api/v1/allocations/history",
                    "Candidate Score Breakdown Table (Allocation Explorer)",
                    "Inspects immutable decision-time U(i), wU, A(i), wA, F(i), wF, final composite score S(i), and compatible resources recorded during an allocation.",
                    List.of(
                            "1. Selecting an AllocationDecisionRecord renders its CandidateScoreBreakdown rows.",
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
                            new JavaConcept("Immutable Value Objects", SyllabusModule.MODULE_2,
                                    "CandidateScoreBreakdown captures immutable decision-time terms and weights.",
                                    "Prevents post-decision tampering when weights change later.", null)),
                    List.of(
                            new SourceReference("PriorityCalculator.calculateAfasScore()",
                                    "fairqueue-core/src/main/java/com/fairqueue/core/algorithm/PriorityCalculator.java",
                                    "public double calculateAfasScore(")),
                    "afas-model",
                    new QuizQuestion(
                            "Why do historical AllocationDecisionRecords keep past decision-time weights?",
                            List.of("So later WeightProfile changes do not falsify past audit explanations",
                                    "Because HTML tables cannot render floats",
                                    "To reduce memory usage"),
                            0,
                            "Decision auditability requires immutable decision-time weight provenance.")),

            new WebComponentDescriptor(
                    "ft-timeline-table",
                    "ft-timeline-table",
                    "timelineTable",
                    "fairness-timeline",
                    "Fairness Timeline",
                    "GET /api/v1/timeline/events",
                    "Fairness & Lifecycle Timeline Table",
                    "Chronological event audit trail showing REQUEST_REGISTERED, ELIGIBLE_AT_OPPORTUNITY, REQUEST_BYPASSED_DEBT_UPDATED, REQUEST_ASSIGNED, SERVICE_STARTED, and SERVICE_COMPLETED events.",
                    List.of(
                            "1. AllocationCoordinator appends QueueTimelineEvent items atomically on every lifecycle or debt event.",
                            "2. FairnessTimeline filters events by selected requestId."),
                    List.of(
                            new JavaClassReference(
                                    "com.fairqueue.core.model.QueueTimelineEvent",
                                    "Immutable chronological trace entry capturing request ID, event type, and fairness debt.",
                                    List.of("getSequenceNumber", "getRequestId", "getEventType"),
                                    "fairqueue-core/src/main/java/com/fairqueue/core/model/QueueTimelineEvent.java")),
                    List.of(
                            new JavaConcept("Enums & Type-Safe Event Models", SyllabusModule.MODULE_1,
                                    "QueueEventType enum categorizes every lifecycle transition cleanly without magic strings.",
                                    "Enables type-safe filtering and badge formatting.", null)),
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

            new WebComponentDescriptor(
                    "de-domain-list",
                    "de-domain-list",
                    "domainListView",
                    "domain-explorer",
                    "Domain Explorer",
                    "GET /api/v1/domains & POST /api/v1/domains/activate",
                    "Domain Profile Registry List",
                    "Switches the framework cleanly between Healthcare / Hospital, Banking, Educational Institutions, and Government Services.",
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

            new WebComponentDescriptor(
                    "ahp-apply-btn",
                    "ahp-apply-btn",
                    "applyComputedBtn",
                    "ahp-policy-studio",
                    "AHP Policy Studio",
                    "POST /api/v1/ahp/calculate & POST /api/v1/weights/apply-ahp",
                    "Apply AHP Weights Action (AHP Policy Studio)",
                    "Computes Principal Eigenvector / Column-Average weights (wU, wA, wF) and Consistency Ratio CR in Java from Saaty 1-9 pairwise judgments, then updates QueueProfile.",
                    List.of(
                            "1. Frontend sends U-vs-A, U-vs-F, A-vs-F ratios to POST /api/v1/ahp/calculate.",
                            "2. PairwiseComparisonMatrix builds the 3x3 reciprocal matrix; AhpWeightCalculator + ConsistencyAnalyzer compute weights and CR.",
                            "3. If CR >= 0.10, explicit acknowledgement is required before saving or applying."),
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

            new WebComponentDescriptor(
                    "pc-run-btn",
                    "pc-run-btn",
                    "runComparisonBtn",
                    "policy-comparison",
                    "Policy Comparison",
                    "POST /api/v1/simulations/compare",
                    "Run Policy Comparison Action",
                    "Executes FCFS, Static Priority, Aging Only, Aging+Debt, and FairQueue AFAS against identical simulated workloads in Java using SimulatedClock.",
                    List.of(
                            "1. Frontend sends selected workload ID and policy IDs to POST /api/v1/simulations/compare.",
                            "2. WorkloadComparisonRunner instantiates a fresh DefaultQueueEngine + SimulatedClock per policy.",
                            "3. Returns comparable average wait, max wait, bypass count, and utilization metrics."),
                    List.of(
                            new JavaClassReference(
                                    "com.fairqueue.simulation.WorkloadComparisonRunner",
                                    "Drives discrete-event comparison across multiple policies with identical inputs.",
                                    List.of("comparePolicies", "runSingle"),
                                    "fairqueue-simulation/src/main/java/com/fairqueue/simulation/WorkloadComparisonRunner.java")),
                    List.of(
                            new JavaConcept("Clock Abstraction & Dependency Injection", SyllabusModule.MODULE_3,
                                    "DefaultQueueEngine accepts java.time.Clock, allowing Wall-Clock in live ops and SimulatedClock in experiments.",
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

            new WebComponentDescriptor(
                    "sb-validate-btn",
                    "sb-validate-btn",
                    "validateScenarioBtn",
                    "scenario-builder",
                    "Scenario Builder",
                    "POST /api/v1/scenarios/validate",
                    "Validate Scenario Action (Scenario Builder)",
                    "Validates custom scenarios in Java for unique IDs, non-negative arrivals, positive durations, domain urgency mapping, and capability feasibility.",
                    List.of(
                            "1. ScenarioValidator.validate(customScenario, domainProfile) checks every resource & request.",
                            "2. Rejects unmapped tiers or requests without any matching available resource.",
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

            new WebComponentDescriptor(
                    "el-run-btn",
                    "el-run-btn",
                    "runExperimentBtn",
                    "experiment-lab",
                    "Experiment Lab",
                    "POST /api/v1/experiments/jobs",
                    "Run Experiment Action (Async Deterministic & Seeded Stochastic)",
                    "Submits an async reproducible multi-policy, multi-repetition experiment with cancellation support, SplitMix64 seeded jitter, median/p95 wait, and Jain's Fairness Index.",
                    List.of(
                            "1. Frontend submits ExperimentConfig to POST /api/v1/experiments/jobs and receives a jobId.",
                            "2. Background ExecutorService runs ExperimentRunner.execute(...) across repetitions and policies.",
                            "3. Frontend polls GET /api/v1/jobs/{jobId} for live progress and final ExperimentReport."),
                    List.of(
                            new JavaClassReference(
                                    "com.fairqueue.simulation.ExperimentRunner",
                                    "Executes deterministic & seeded stochastic experiments and statistical metrics.",
                                    List.of("execute", "calculateMedian", "calculateNearestRankPercentile", "calculateJainsFairnessIndex"),
                                    "fairqueue-simulation/src/main/java/com/fairqueue/simulation/ExperimentRunner.java")),
                    List.of(
                            new JavaConcept("Concurrency, AtomicBoolean & Worker Executors", SyllabusModule.MODULE_5,
                                    "Bounded ExecutorService executes simulation loops while AtomicBoolean signals cooperative cancellation.",
                                    "Keeps HTTP threads responsive while supporting Cancel and live progress polling.", null)),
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
                            "Common random numbers ensure observed differences come strictly from policy logic.")),

            new WebComponentDescriptor(
                    "er-export-pdf",
                    "er-export-pdf-btn",
                    "exportPdfBtn",
                    "experiment-reports",
                    "Experiment Reports",
                    "GET /api/v1/experiments/{id}/export/pdf",
                    "Export PDF Report Action (Experiment Reports)",
                    "Downloads a dependency-free multi-page PDF 1.4 report generated in Java including methodology, statistical tables, and observations.",
                    List.of(
                            "1. Frontend triggers download from /api/v1/experiments/{id}/export/pdf.",
                            "2. FairQueueApplicationService.exportReportPdfBytes() delegates to PdfReportExporter.",
                            "3. Generates raw PDF content streams (%PDF-1.4, Helvetica text, xref table, %%EOF) with zero external libraries."),
                    List.of(
                            new JavaClassReference(
                                    "com.fairqueue.simulation.report.PdfReportExporter",
                                    "Builds valid PDF 1.4 byte streams directly in Java.",
                                    List.of("exportToFile", "toPdfBytes"),
                                    "fairqueue-simulation/src/main/java/com/fairqueue/simulation/report/PdfReportExporter.java")),
                    List.of(
                            new JavaConcept("Binary Output Streams & Byte Encoding", SyllabusModule.MODULE_5,
                                    "ByteArrayOutputStream and ISO-8859-1 PDF object byte-offset tables built natively in Java.",
                                    "Zero external PDF dependencies required.", null)),
                    List.of(
                            new SourceReference("PdfReportExporter.toPdfBytes()",
                                    "fairqueue-simulation/src/main/java/com/fairqueue/simulation/report/PdfReportExporter.java",
                                    "public byte[] toPdfBytes(")),
                    "persistence-atomic-io",
                    new QuizQuestion(
                            "How does FairQueue generate PDF reports without third-party dependencies?",
                            List.of("By generating compliant PDF 1.4 xref byte-offset objects natively in Java",
                                    "By printing HTML from the browser",
                                    "By renaming a CSV file to .pdf"),
                            0,
                            "PdfReportExporter and ResearchPdfExporter construct compliant PDF 1.4 documents with exact byte-offset cross-reference tables.")),

            new WebComponentDescriptor(
                    "arl-run-sweep",
                    "arl-run-sweep-btn",
                    "runSweepBtn",
                    "advanced-research-lab",
                    "Advanced Research Lab",
                    "POST /api/v1/research/sweeps/jobs",
                    "Run Research Sweep Action (Advanced Research Lab)",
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
                                    "Lets the API and UI display and save partial progress instead of discarding completed combinations.", null)),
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

            new WebComponentDescriptor(
                    "arl-heatmap-grid",
                    "arl-heatmap-chart",
                    "heatmapGrid",
                    "advanced-research-lab",
                    "Advanced Research Lab",
                    "POST /api/v1/research/sweeps/heatmap",
                    "Interactive Research Heatmap Matrix",
                    "Renders color-scaled 2D grids from Java HeatmapMatrixData (Weight Simplex wU vs wF, Load vs Capacity, or Combo vs Policy) with hover values and click-to-drill-down.",
                    List.of(
                            "1. HeatmapMatrixData.build() indexes completed combination metrics along 2 axes in Java.",
                            "2. Frontend ECharts heatmap renders the exact matrix returned by Java.",
                            "3. Clicking any cell selects that exact ParameterCombination in the Drill-Down view."),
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
                            List.of("Higher Jain's values map to favorable teal shading, opposite of Avg Wait",
                                    "Lower values always look better",
                                    "All cells are identical gray"),
                            0,
                            "The heatmap flips normalization direction when higherIsBetter is true.")),

            new WebComponentDescriptor(
                    "ce-calc-result",
                    "ce-calc-result",
                    "calcResultLabel",
                    "concept-explorer",
                    "Concept Explorer",
                    "POST /api/v1/concepts/sandbox/afas",
                    "Interactive AFAS Score Sandbox Result",
                    "Educational calculator invoking Java core PriorityCalculator.calculateAfasScore() on user U, A, F inputs without touching live DefaultQueueEngine state.",
                    List.of(
                            "1. Frontend sends U, A, F and weight inputs to POST /api/v1/concepts/sandbox/afas.",
                            "2. Java builds an ephemeral WeightProfile and calls PriorityCalculator.calculateAfasScore().",
                            "3. Renders term-by-term mathematical breakdown returned by Java."),
                    List.of(
                            new JavaClassReference(
                                    "com.fairqueue.core.algorithm.PriorityCalculator",
                                    "Stateless pure arithmetic evaluator for S(i) = wU*U + wA*A + wF*F.",
                                    List.of("calculateAfasScore", "calculateTwoCriterionScore"),
                                    "fairqueue-core/src/main/java/com/fairqueue/core/algorithm/PriorityCalculator.java")),
                    List.of(
                            new JavaConcept("Stateless Pure Functions", SyllabusModule.MODULE_2,
                                    "PriorityCalculator has zero mutable state and performs deterministic double calculations.",
                                    "Safe to share directly between Core Engine and Educational Sandbox.", null)),
                    List.of(
                            new SourceReference("ConceptCatalog.allConcepts()",
                                    "fairqueue-application/src/main/java/com/fairqueue/app/concepts/ConceptCatalog.java",
                                    "public static List<ConceptTopic> allConcepts()")),
                    "oop-companion-architecture",
                    new QuizQuestion(
                            "Does changing U, A, F in Concept Explorer's Sandbox alter the active engine's requests or fairness debt?",
                            List.of("No — it calls PriorityCalculator in Java on ephemeral values solely for learning",
                                    "Yes, it updates the top WAITING request",
                                    "Yes, it persists weights to disk"),
                            0,
                            "The Sandbox is strictly read-only relative to live engine operations."))
    );

    private WebComponentRegistry() {
    }

    public static List<WebComponentDescriptor> allDescriptors() {
        return DESCRIPTORS;
    }

    public static Optional<WebComponentDescriptor> findById(String componentId) {
        if (componentId == null) {
            return Optional.empty();
        }
        return DESCRIPTORS.stream()
                .filter(d -> d.componentId().equals(componentId))
                .findFirst();
    }

    public static List<WebComponentDescriptor> findByWorkspace(String workspaceNameOrSlug) {
        if (workspaceNameOrSlug == null || workspaceNameOrSlug.isBlank()) {
            return DESCRIPTORS;
        }
        return DESCRIPTORS.stream()
                .filter(d -> d.workspaceName().equalsIgnoreCase(workspaceNameOrSlug)
                        || d.workspaceSlug().equalsIgnoreCase(workspaceNameOrSlug))
                .toList();
    }
}
