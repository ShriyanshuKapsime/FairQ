package com.fairqueue.app.concepts;

import java.util.List;

/**
 * Curated catalog of all 13 FairQueue scheduling, fairness, resource-matching, AHP,
 * persistence, research-sweep, and architectural concepts mapped directly to repository classes.
 */
public final class ConceptCatalog {

    public record ConceptTopic(
            String id,
            String title,
            String category,
            String summary,
            String formula,
            String example,
            String fairQueueImplementation,
            String targetWorkspaceName) {
    }

    private ConceptCatalog() {
    }

    public static List<ConceptTopic> allConcepts() {
        return List.of(
                new ConceptTopic(
                        "queue-fundamentals",
                        "1. Queue Management Fundamentals & Lifecycle",
                        "Core Engine",
                        "FairQueue separates request arrival, scheduling selection, explicit service start, and completion. Every waiting request moves strictly along the explicit lifecycle WAITING -> ASSIGNED -> SERVING -> COMPLETED (or CANCELLED/EXPIRED) owned exclusively by DefaultQueueEngine.",
                        "Lifecycle: WAITING --(allocateNext)--> ASSIGNED --(startService)--> SERVING --(complete)--> COMPLETED",
                        "A triage request REQ-001 arrives as WAITING. allocateNext() assigns it to RES-01 (ASSIGNED) and locks RES-01 to BUSY. startService(\"REQ-001\") transitions it to SERVING, and complete(\"REQ-001\") releases RES-01 back to AVAILABLE.",
                        "DefaultQueueEngine, QueueEngine, AllocationCoordinator, QueueRequest, ServiceResource, RequestStatus, QueueSnapshot",
                        "Command Centre"
                ),
                new ConceptTopic(
                        "fcfs",
                        "2. FCFS (First Come First Served)",
                        "Baseline Policy",
                        "FCFS serves eligible waiting requests strictly in arrival order (enqueuedAt ascending, tie-broken deterministically by requestId). It guarantees zero indefinite postponement on compatible queues but ignores request urgency, risking delayed critical items.",
                        "Order by (enqueuedAt ASC, requestId ASC) over capability-compatible WAITING requests",
                        "If REQ-001 (Routine, U=0.20) arrives at t=0s and REQ-002 (Critical, U=0.95) arrives at t=5s for the same single desk, FCFS serves REQ-001 first regardless of urgency.",
                        "FcfsPolicy, TieBreakingPolicy",
                        "Policy Comparison"
                ),
                new ConceptTopic(
                        "static-priority",
                        "3. Static Priority Scheduling",
                        "Baseline Policy",
                        "Static Priority ranks candidates purely by normalized urgency U(i) in [0, 1]. While responsive to critical arrivals, sustained high-urgency load causes starvation (unbounded wait) for lower-urgency requests.",
                        "Score(i) = U(i), ignoring waiting duration and postponement history",
                        "Routine ticket U=0.15 can wait indefinitely behind bursts of Urgent tickets (U=0.90) whenever a single compatible agent frees up.",
                        "StaticPriorityPolicy, UrgencyPolicy",
                        "Policy Comparison"
                ),
                new ConceptTopic(
                        "waiting-time-aging",
                        "4. Waiting-Time Aging",
                        "Fairness Mechanism",
                        "Aging converts elapsed waiting duration into a bounded normalized boost A(i) in [0, 1] using a configured saturation horizon (agingSaturationTime). Longer waiting lifts neglected requests toward higher scheduling priority.",
                        "A(i) = min(1.0, (now - enqueuedAt) / agingSaturationTime)",
                        "With agingSaturationTime = 120s, a request waiting 60s has A(i) = 0.50; after 120s or more, A(i) saturates at A(i) = 1.00.",
                        "AgingCalculator, AgingPolicyConfig, AgingOnlyPolicy",
                        "Domain Explorer"
                ),
                new ConceptTopic(
                        "fairness-debt",
                        "5. Postponement-Based Fairness Debt",
                        "Fairness Mechanism",
                        "FairnessDebtManager centrally tracks how many allocation opportunities a waiting request missed while another eligible request was chosen ahead of it. On each successful allocateNext(), bypassed eligible waiting requests gain +debtIncrementStep capped at maxDebt.",
                        "F(i) = min(1.0, fairnessDebt(i) / maxDebt); each bypass adds +step up to Dmax",
                        "Suppose REQ-LOW was compatible with an available resource during 4 allocations where higher-scoring items won. Its debt becomes 4; if Dmax = 8, F(REQ-LOW) = 4 / 8 = 0.50.",
                        "FairnessDebtManager, FairnessPolicyConfig, BypassedDebtUpdate, AgingDebtPolicy",
                        "Fairness Timeline"
                ),
                new ConceptTopic(
                        "afas-model",
                        "6. FairQueue AFAS Scoring Model",
                        "Adaptive Core",
                        "Adaptive Fairness-Aware Scheduling (AFAS) combines domain urgency U(i), waiting-time aging A(i), and postponement-based fairness debt F(i) using nonnegative weights summing to 1.0. Candidate ranking, score breakdowns, and winning reasons are recorded deterministically.",
                        "S(i) = wU * U(i) + wA * A(i) + wF * F(i), where wU, wA, wF >= 0 and wU + wA + wF = 1.0",
                        "If wU=0.50, wA=0.30, wF=0.20, and a long-bypassed routine request has U=0.20, A=1.00, F=0.75, then S(i) = 0.50(0.20) + 0.30(1.00) + 0.20(0.75) = 0.55.",
                        "FairQueuePolicy, PriorityCalculator.calculateAfasScore, AllocationDecisionRecord, CandidateScoreBreakdown",
                        "Allocation Explorer"
                ),
                new ConceptTopic(
                        "ahp-pairwise",
                        "7. Analytic Hierarchy Process (AHP) & Pairwise Weights",
                        "Policy Tuning",
                        "AHP converts Saaty 1-9 pairwise importance comparisons (U vs A, U vs F, A vs F) into normalized weights (wU, wA, wF) via Principal Eigenvector or Column-Average normalization. Consistency Ratio (CR = CI / RI, RI=0.58 for n=3) detects contradictory judgments when CR >= 0.10.",
                        "A[j][i] = 1 / A[i][j];  CI = (lambda_max - n) / (n - 1);  CR = CI / 0.58",
                        "Setting U vs A = 3:1, U vs F = 5:1, A vs F = 2:1 yields CR ~= 0.0036 (< 0.10 consistent) and Priority Weights heavily favoring Urgency while preserving Aging & Debt.",
                        "PairwiseComparisonMatrix, AhpWeightCalculator, ConsistencyAnalyzer, WeightProfile",
                        "AHP Policy Studio"
                ),
                new ConceptTopic(
                        "resource-compatibility",
                        "8. Hard Resource Capability Compatibility",
                        "Constraints",
                        "Before any urgency, aging, or debt scoring runs, FairQueue enforces hard capability filtering: a resource can only serve a request if it is AVAILABLE and possesses every required capability.",
                        "compatible(req, res) <=> res.status == AVAILABLE && res.capabilities.containsAll(req.requiredCapabilities)",
                        "A cardiac emergency requiring [CARDIOLOGIST] cannot be assigned to a General Desk having only [GENERAL_PHYSICIAN], even if that desk is idle.",
                        "CompatibilityEvaluator, AllocationCoordinator",
                        "Command Centre"
                ),
                new ConceptTopic(
                        "resource-selection",
                        "9. Resource-Selection Strategies",
                        "Optimization",
                        "When multiple available resources are compatible with a selected request, ResourceSelectionPolicy picks which resource gets locked. Capability Specificity First preserves generalist/multi-skilled resources for harder future requests; Least Utilized balances load; First Available uses deterministic ID order.",
                        "BestResource = argmin/argmax Strategy(compatibleResources)",
                        "If REQ needs [GENERAL] and both Desk A ([GENERAL]) and Desk B ([GENERAL, SPECIALIST]) are idle, Capability Specificity First assigns Desk A (excess=0) so Desk B stays free for specialists.",
                        "CapabilitySpecificityFirstPolicy, LeastUtilizedCompatiblePolicy, FirstAvailableResourcePolicy, ResourceSelectionPolicy",
                        "Domain Explorer"
                ),
                new ConceptTopic(
                        "multi-domain",
                        "10. Multi-Domain Adapter Architecture",
                        "Extensibility",
                        "Domain adapters isolate industry-specific priority tiers, capability taxonomies, and urgency mappings from the generic core engine. Switching domains resets state cleanly so Healthcare, Banking, Education, and Government domains share one identical FairQueue core.",
                        "DomainRequestSpec -> DomainAdapter.evaluateUrgency() -> normalized U(i) in [0, 1] -> Core QueueRequest",
                        "Healthcare maps Emergency patient to U=0.98, while Banking maps Senior citizen assistance to U=0.85 — both scheduled by the exact same FairQueuePolicy.",
                        "DomainAdapter, AbstractDomainAdapter, DomainProfile, DomainRegistry",
                        "Scenario Builder"
                ),
                new ConceptTopic(
                        "persistence-atomic-io",
                        "11. Dependency-Free Persistence & Atomic File I/O",
                        "Systems & I/O",
                        "FairQueue persists custom weight profiles, domain configs, custom scenarios, experiments, and research sweeps as dependency-free UTF-8 JSON documents written atomically via temp-file + move/replace.",
                        "AtomicFileStore.writeAtomicUtf8(target, JsonCodec.stringify(map)) -> survive crash without partial corruption",
                        "If a JSON file inside data/experiments/ is manually corrupted, ExperimentStorage isolates it as a non-fatal recoveryWarning while preserving all intact experiment archives.",
                        "AtomicFileStore, JsonCodec, FairQueueDataStore, ExperimentStorage, ParameterSweepStorage",
                        "Experiment Reports"
                ),
                new ConceptTopic(
                        "parameter-sweeps-pareto",
                        "12. Parameter Sweeps & Pareto Trade-Off Frontier",
                        "Research Analytics",
                        "Parameter sweeps systematically vary simplex weights (wU+wA+wF=1), arrival load multipliers, resource capacities, and service duration scaling across policies, identifying non-dominated Pareto frontier configurations across latency, starvation, and fairness.",
                        "Dominance: A dominates B iff all objectives non-worse (AvgWait, p95, Starv <=; Jain, Thru >=) and at least one strictly better",
                        "Decreasing arrival load or tuning wF upward can eliminate starvation; Pareto analysis highlights balanced AFAS weights where latency and equity are jointly optimal.",
                        "ParameterSweepRunner, ParameterSweepValidator, WorkloadTransformer, ParetoAnalyzer, HeatmapMatrixData",
                        "Advanced Research Lab"
                ),
                new ConceptTopic(
                        "oop-companion-architecture",
                        "13. OOP Polymorphism, Reflection & Interactive Inspection",
                        "Java Curriculum",
                        "FairQueue demonstrates Semester III Java principles directly in production: interface polymorphism (SchedulingPolicy, ResourceSelectionPolicy, DomainAdapter), abstract templates (AbstractScoringPolicy), custom unchecked exceptions (FairQueueException hierarchy), generics/collections, and UI-to-Java inspection.",
                        "QueueEngine -> SchedulingPolicy (Strategy Pattern) | Web UI Control -> data-fq-component -> WebComponentRegistry",
                        "Switching between FCFS and FairQueue AFAS swaps the SchedulingPolicy implementation at runtime without altering DefaultQueueEngine.",
                        "SchedulingPolicy, AbstractScoringPolicy, FairQueueException, WebComponentRegistry, SourceExcerptReader",
                        "Concept Explorer"
                )
        );
    }

    public static ConceptTopic findById(String topicId) {
        if (topicId == null) {
            return null;
        }
        return allConcepts().stream()
                .filter(t -> t.id().equals(topicId))
                .findFirst()
                .orElse(null);
    }
}
