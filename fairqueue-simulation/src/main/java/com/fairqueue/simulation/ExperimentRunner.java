package com.fairqueue.simulation;

import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.algorithm.SchedulingPolicy;
import com.fairqueue.core.config.AgingPolicyConfig;
import com.fairqueue.core.config.FairnessPolicyConfig;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.config.ResourceSelectionPolicy;
import com.fairqueue.core.engine.DefaultQueueEngine;
import com.fairqueue.core.engine.OperationalMetrics;
import com.fairqueue.core.engine.OperationalMetricsCalculator;
import com.fairqueue.core.engine.QueueEngine;
import com.fairqueue.core.model.AllocationDecisionRecord;
import com.fairqueue.core.model.AllocationOutcome;
import com.fairqueue.core.model.AllocationResult;
import com.fairqueue.core.model.BypassedDebtUpdate;
import com.fairqueue.core.model.QueueEventType;
import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.QueueSnapshot;
import com.fairqueue.core.model.QueueTimelineEvent;
import com.fairqueue.core.model.RequestStatus;
import com.fairqueue.core.model.ResourceStatus;
import com.fairqueue.core.model.ServiceResource;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Deterministic discrete-event experiment runner supporting both {@link ExperimentMode#DETERMINISTIC}
 * and {@link ExperimentMode#SEEDED_STOCHASTIC} execution modes, full per-repetition retention,
 * and min/max/mean/stdDev aggregation across repetitions.
 */
public final class ExperimentRunner {

    private static final Instant SIMULATION_START = Instant.parse("2026-01-01T09:00:00Z");

    private final StochasticWorkloadGenerator stochasticGenerator = new StochasticWorkloadGenerator();

    public record PolicyEntry(String policyId, Supplier<SchedulingPolicy> factory) {
    }

    private enum EventKind {
        SERVICE_COMPLETED(0),
        REQUEST_ARRIVED(1);

        final int priority;

        EventKind(int priority) {
            this.priority = priority;
        }
    }

    private record SimEvent(
            Instant time,
            EventKind kind,
            long sequence,
            SimulationRequestSpec requestSpec) {
    }

    private record SingleRunResult(
            String policyId,
            String policyName,
            PolicyRepetitionMetrics repMetrics,
            Map<String, Integer> debtBuckets,
            Map<String, Integer> waitBuckets,
            Map<String, Long> categoryDist,
            List<ResourceAnalytics> resourceStats) {
    }

    public ExperimentReport execute(
            ExperimentConfig config,
            SimulationWorkload workload,
            List<PolicyEntry> policies,
            ResourceSelectionPolicy resourceSelectionPolicy,
            WeightProfile weightProfile,
            AtomicBoolean cancelFlag,
            BiConsumer<Double, String> progressCallback) {
        Objects.requireNonNull(config, "config must not be null");
        Objects.requireNonNull(workload, "workload must not be null");
        Objects.requireNonNull(policies, "policies must not be null");
        Objects.requireNonNull(resourceSelectionPolicy, "resourceSelectionPolicy must not be null");
        Objects.requireNonNull(weightProfile, "weightProfile must not be null");

        AtomicBoolean cancelled = cancelFlag != null ? cancelFlag : new AtomicBoolean(false);
        int totalRuns = policies.size() * config.repetitions();
        int completedRuns = 0;

        QueueProfile base = workload.getBaseProfile();
        QueueProfile configuredProfile = QueueProfile.builder(
                        base.getProfileId(),
                        base.getVersion(),
                        base.getDomainName())
                .urgencyPolicy(base.getUrgencyPolicy())
                .agingPolicyConfig(new AgingPolicyConfig(Duration.ofSeconds(config.agingSaturationSeconds()), false))
                .fairnessPolicyConfig(new FairnessPolicyConfig(config.maxDebt(), 1, false))
                .weightProfile(weightProfile)
                .resourceSelectionPolicy(resourceSelectionPolicy)
                .tieBreakingPolicy(base.getTieBreakingPolicy())
                .illustrativeDefault(weightProfile.isIllustrativeDefault())
                .build();

        Map<String, List<SingleRunResult>> runsByPolicyId = new LinkedHashMap<>();
        for (PolicyEntry entry : policies) {
            runsByPolicyId.put(entry.policyId(), new ArrayList<>(config.repetitions()));
        }

        // For each repetition: build ONE workload (exact or seeded stochastic), clone & run across EVERY policy.
        for (int rep = 1; rep <= config.repetitions(); rep++) {
            if (cancelled.get()) {
                throw new CancellationException("Experiment cancelled by user.");
            }
            long repSeed = config.mode() == ExperimentMode.SEEDED_STOCHASTIC
                    ? StochasticWorkloadGenerator.deriveRepetitionSeed(config.randomSeed(), rep)
                    : config.randomSeed();
            SimulationWorkload repWorkload = config.mode() == ExperimentMode.SEEDED_STOCHASTIC
                    ? stochasticGenerator.generate(
                    workload,
                    config.randomSeed(),
                    rep,
                    config.arrivalVariationRatio(),
                    config.durationVariationRatio())
                    : workload;

            for (PolicyEntry entry : policies) {
                if (cancelled.get()) {
                    throw new CancellationException("Experiment cancelled by user.");
                }
                if (progressCallback != null) {
                    progressCallback.accept(
                            (double) completedRuns / totalRuns,
                            "Running " + entry.policyId() + " (" + config.mode().name()
                                    + " rep " + rep + "/" + config.repetitions() + ")...");
                }
                SingleRunResult result = executeSingleRun(
                        entry.policyId(),
                        entry.factory().get(),
                        configuredProfile,
                        repWorkload,
                        config,
                        rep,
                        repSeed,
                        cancelled);
                runsByPolicyId.get(entry.policyId()).add(result);
                completedRuns++;
                if (progressCallback != null) {
                    progressCallback.accept(
                            (double) completedRuns / totalRuns,
                            "Completed " + entry.policyId() + " rep " + rep + " (" + completedRuns + "/" + totalRuns + ")");
                }
            }
        }

        List<PolicyExperimentMetrics> policyResults = new ArrayList<>(policies.size());
        for (PolicyEntry entry : policies) {
            policyResults.add(aggregatePolicyRuns(
                    entry.policyId(),
                    weightProfile,
                    runsByPolicyId.get(entry.policyId())));
        }

        String modeDesc = config.mode() == ExperimentMode.SEEDED_STOCHASTIC
                ? String.format("SEEDED_STOCHASTIC (seed=%d, reps=%d, arrivalVar=%.0f%%, durVar=%.0f%%)",
                config.randomSeed(), config.repetitions(),
                config.arrivalVariationRatio() * 100.0, config.durationVariationRatio() * 100.0)
                : String.format("DETERMINISTIC (reps=%d%s)",
                config.repetitions(),
                config.repetitions() > 1 ? " reproducibility checks" : "");

        String workloadSummary = String.format(
                "%s | %d requests, %d resources (%d offline), aging=%ds, Dmax=%d, urgent>=%.2f, starvation>=%ds",
                modeDesc,
                workload.getRequests().size(),
                workload.getResources().size(),
                workload.getOfflineResourceIds().size(),
                config.agingSaturationSeconds(),
                config.maxDebt(),
                config.urgentThreshold(),
                config.starvationThresholdSeconds());

        List<String> observations = generateFactualObservations(config, policyResults);
        return new ExperimentReport(
                config.experimentId(),
                config.experimentName(),
                Instant.now(),
                config,
                workloadSummary,
                policyResults,
                observations,
                ExperimentReport.STANDARD_PERCENTILE_METHODOLOGY,
                ExperimentReport.STANDARD_JAINS_DEFINITION);
    }

    private SingleRunResult executeSingleRun(
            String policyId,
            SchedulingPolicy schedulingPolicy,
            QueueProfile profile,
            SimulationWorkload workload,
            ExperimentConfig config,
            int repetitionIndex,
            long repetitionSeed,
            AtomicBoolean cancelled) {
        SimulatedClock clock = new SimulatedClock(SIMULATION_START);
        QueueEngine engine = new DefaultQueueEngine(profile, schedulingPolicy, clock);

        for (ServiceResource resource : workload.getResources()) {
            engine.registerResource(ServiceResource.create(
                    resource.getResourceId(),
                    resource.getDisplayName(),
                    resource.getCapabilities()));
            if (workload.getOfflineResourceIds().contains(resource.getResourceId())) {
                engine.setResourceStatus(resource.getResourceId(), ResourceStatus.OFFLINE);
            }
        }

        Map<String, SimulationRequestSpec> specById = new HashMap<>();
        PriorityQueue<SimEvent> eventQueue = new PriorityQueue<>(
                Comparator.comparing(SimEvent::time)
                        .thenComparingInt(e -> e.kind().priority)
                        .thenComparingLong(SimEvent::sequence));

        long sequence = 0L;
        for (SimulationRequestSpec spec : workload.getRequests()) {
            specById.put(spec.requestId(), spec);
            eventQueue.add(new SimEvent(
                    SIMULATION_START.plusSeconds(spec.arrivalOffsetSeconds()),
                    EventKind.REQUEST_ARRIVED,
                    sequence++,
                    spec));
        }

        int compatibilityFailures = 0;

        while (!eventQueue.isEmpty()) {
            if (cancelled.get()) {
                throw new CancellationException("Experiment cancelled during simulation.");
            }
            Instant currentTime = eventQueue.peek().time();
            clock.advanceTo(currentTime);

            while (!eventQueue.isEmpty() && eventQueue.peek().time().equals(currentTime)) {
                SimEvent event = eventQueue.poll();
                if (event.kind() == EventKind.SERVICE_COMPLETED) {
                    engine.complete(event.requestSpec().requestId());
                } else {
                    engine.register(event.requestSpec().toQueueRequest());
                }
            }

            while (true) {
                AllocationResult allocation = engine.allocateNext();
                if (!allocation.isAllocated()) {
                    if (allocation.getOutcome() == AllocationOutcome.NO_COMPATIBLE_RESOURCE) {
                        compatibilityFailures++;
                    }
                    break;
                }
                String selectedId = allocation.getDecisionRecord().orElseThrow().getSelectedRequestId();
                engine.startService(selectedId);
                SimulationRequestSpec spec = specById.get(selectedId);
                eventQueue.add(new SimEvent(
                        currentTime.plusSeconds(spec.serviceDurationSeconds()),
                        EventKind.SERVICE_COMPLETED,
                        sequence++,
                        spec));
            }
        }

        QueueSnapshot snapshot = engine.getSnapshot();
        OperationalMetrics opMetrics = new OperationalMetricsCalculator().calculate(snapshot);
        return buildSingleRunResult(
                policyId,
                schedulingPolicy.getName(),
                config,
                repetitionIndex,
                repetitionSeed,
                snapshot,
                opMetrics,
                compatibilityFailures);
    }

    private static SingleRunResult buildSingleRunResult(
            String policyId,
            String policyName,
            ExperimentConfig config,
            int repetitionIndex,
            long repetitionSeed,
            QueueSnapshot snapshot,
            OperationalMetrics opMetrics,
            int compatibilityFailureCount) {
        Instant simEnd = snapshot.getCapturedAt();
        long spanMillis = Math.max(0L, Duration.between(snapshot.getEngineStartedAt(), simEnd).toMillis());
        long spanSeconds = spanMillis / 1000L;

        Double avgWaitSec = opMetrics.getAverageWaitingDuration()
                .map(d -> d.toMillis() / 1000.0)
                .orElse(null);
        Double maxWaitSec = opMetrics.getMaxWaitingDuration()
                .map(d -> d.toMillis() / 1000.0)
                .orElse(null);

        List<Double> waitingSecondsList = new ArrayList<>(snapshot.getRequests().size());
        double turnaroundSumSec = 0.0;
        int completedForTurnaround = 0;

        int urgentCount = 0;
        int assignedUrgentCount = 0;
        double urgentResponseSumSec = 0.0;
        int starvationCount = 0;

        Map<String, Integer> peakDebtByRequest = new LinkedHashMap<>();
        Map<String, Integer> waitBuckets = new LinkedHashMap<>();
        waitBuckets.put("0-60s", 0);
        waitBuckets.put("60-180s", 0);
        waitBuckets.put("180-300s", 0);
        waitBuckets.put("300s+", 0);

        Map<String, String> categoryById = new HashMap<>();
        for (QueueRequest r : snapshot.getRequests()) {
            categoryById.put(r.getRequestId(), r.getServiceCategory());
            peakDebtByRequest.put(r.getRequestId(), r.getFairnessDebt());

            double waitSec = r.getWaitingDuration(simEnd).toMillis() / 1000.0;
            waitingSecondsList.add(waitSec);
            if (waitSec >= config.starvationThresholdSeconds()) {
                starvationCount++;
            }

            if (waitSec < 60.0) {
                waitBuckets.merge("0-60s", 1, Integer::sum);
            } else if (waitSec < 180.0) {
                waitBuckets.merge("60-180s", 1, Integer::sum);
            } else if (waitSec < 300.0) {
                waitBuckets.merge("180-300s", 1, Integer::sum);
            } else {
                waitBuckets.merge("300s+", 1, Integer::sum);
            }

            if (r.getNormalizedUrgency() >= config.urgentThreshold()) {
                urgentCount++;
                if (r.getAssignedTimestamp().isPresent() && r.getArrivalTimestamp() != null) {
                    double responseSec = Duration.between(
                            r.getArrivalTimestamp(), r.getAssignedTimestamp().get()).toMillis() / 1000.0;
                    urgentResponseSumSec += Math.max(0.0, responseSec);
                    assignedUrgentCount++;
                }
            }

            if (r.getStatus() == RequestStatus.COMPLETED && r.getTerminalTimestamp().isPresent()) {
                double turnaround = Duration.between(r.getArrivalTimestamp(), r.getTerminalTimestamp().get()).toMillis() / 1000.0;
                turnaroundSumSec += Math.max(0.0, turnaround);
                completedForTurnaround++;
            }
        }

        List<Double> sortedWaits = new ArrayList<>(waitingSecondsList);
        Collections.sort(sortedWaits);
        Double medianWaitSec = calculateMedian(sortedWaits);
        Double p95WaitSec = calculateNearestRankPercentile(sortedWaits, 0.95);
        Double jainsIndex = calculateJainsFairnessIndex(waitingSecondsList);
        Double urgentResponseSec = assignedUrgentCount == 0 ? null : urgentResponseSumSec / assignedUrgentCount;
        Double avgTurnaroundSec = completedForTurnaround == 0 ? null : turnaroundSumSec / completedForTurnaround;
        Double throughputPerHour = spanMillis <= 0L ? null : (snapshot.getCompletedCount() / (spanMillis / 3_600_000.0));

        long totalBypasses = 0L;
        long totalDebtAccrued = 0L;
        int maxDebtObserved = 0;
        Map<String, Long> categoryDist = new LinkedHashMap<>();
        Map<String, Long> allocCountByResource = new LinkedHashMap<>();

        for (AllocationDecisionRecord rec : snapshot.getDecisionHistory()) {
            totalBypasses += rec.getBypassedEligibleRequestIds().size();
            allocCountByResource.merge(rec.getSelectedResourceId(), 1L, Long::sum);
            categoryDist.merge(categoryById.getOrDefault(rec.getSelectedRequestId(), "Unknown"), 1L, Long::sum);
            for (BypassedDebtUpdate update : rec.getBypassedDebtUpdates()) {
                totalDebtAccrued += Math.max(0, update.getDebtAfter() - update.getDebtBefore());
                peakDebtByRequest.merge(update.getRequestId(), update.getDebtAfter(), Math::max);
            }
        }
        for (QueueTimelineEvent ev : snapshot.getTimelineEvents()) {
            if (ev.getEventType() == QueueEventType.SERVICE_STARTED && ev.getDebtBefore().isPresent()) {
                peakDebtByRequest.merge(ev.getRequestId(), ev.getDebtBefore().get(), Math::max);
            }
        }

        Map<String, Integer> debtBuckets = new LinkedHashMap<>();
        debtBuckets.put("0", 0);
        debtBuckets.put("1", 0);
        debtBuckets.put("2", 0);
        debtBuckets.put("3+", 0);
        double peakDebtSum = 0.0;
        for (int peak : peakDebtByRequest.values()) {
            maxDebtObserved = Math.max(maxDebtObserved, peak);
            peakDebtSum += peak;
            if (peak == 0) {
                debtBuckets.merge("0", 1, Integer::sum);
            } else if (peak == 1) {
                debtBuckets.merge("1", 1, Integer::sum);
            } else if (peak == 2) {
                debtBuckets.merge("2", 1, Integer::sum);
            } else {
                debtBuckets.merge("3+", 1, Integer::sum);
            }
        }
        double avgDebt = peakDebtByRequest.isEmpty() ? 0.0 : peakDebtSum / peakDebtByRequest.size();

        List<ResourceAnalytics> resourceStats = new ArrayList<>();
        for (ServiceResource res : snapshot.getResources()) {
            long busy = res.getTotalBusyMillis();
            long idle = Math.max(0L, spanMillis - busy);
            Double util = spanMillis <= 0L ? null : Math.min(1.0, (double) busy / spanMillis);
            resourceStats.add(new ResourceAnalytics(
                    res.getResourceId(),
                    res.getDisplayName(),
                    busy,
                    idle,
                    util,
                    allocCountByResource.getOrDefault(res.getResourceId(), 0L)));
        }

        PolicyRepetitionMetrics repMetrics = new PolicyRepetitionMetrics(
                repetitionIndex,
                repetitionSeed,
                snapshot.getTotalRequestCount(),
                snapshot.getCompletedCount(),
                snapshot.getWaitingCount(),
                avgWaitSec,
                medianWaitSec,
                p95WaitSec,
                maxWaitSec,
                avgTurnaroundSec,
                throughputPerHour,
                opMetrics.getResourceUtilizationRatio().orElse(null),
                opMetrics.getAvailableCapacityUtilizationRatio().orElse(null),
                urgentResponseSec,
                urgentCount,
                assignedUrgentCount,
                starvationCount,
                jainsIndex,
                spanSeconds,
                totalBypasses,
                totalDebtAccrued,
                avgDebt,
                maxDebtObserved,
                compatibilityFailureCount);

        return new SingleRunResult(
                policyId,
                policyName,
                repMetrics,
                debtBuckets,
                waitBuckets,
                categoryDist,
                resourceStats);
    }

    private static PolicyExperimentMetrics aggregatePolicyRuns(
            String policyId,
            WeightProfile weights,
            List<SingleRunResult> runs) {
        String policyName = runs.getFirst().policyName();
        List<PolicyRepetitionMetrics> repList = runs.stream().map(SingleRunResult::repMetrics).toList();

        MetricAggregateStats avgWaitAgg = aggregateOptional(repList, PolicyRepetitionMetrics::getAverageWaitingSeconds);
        MetricAggregateStats medWaitAgg = aggregateOptional(repList, PolicyRepetitionMetrics::getMedianWaitingSeconds);
        MetricAggregateStats p95WaitAgg = aggregateOptional(repList, PolicyRepetitionMetrics::getP95WaitingSeconds);
        MetricAggregateStats maxWaitAgg = aggregateOptional(repList, PolicyRepetitionMetrics::getMaxWaitingSeconds);
        MetricAggregateStats turnAgg = aggregateOptional(repList, PolicyRepetitionMetrics::getAverageTurnaroundSeconds);
        MetricAggregateStats thruAgg = aggregateOptional(repList, PolicyRepetitionMetrics::getThroughputPerHour);
        MetricAggregateStats totalUtilAgg = aggregateOptional(repList, PolicyRepetitionMetrics::getResourceUtilizationRatio);
        MetricAggregateStats availUtilAgg = aggregateOptional(repList, PolicyRepetitionMetrics::getAvailableCapacityUtilizationRatio);
        MetricAggregateStats urgentAgg = aggregateOptional(repList, PolicyRepetitionMetrics::getUrgentResponseTimeSeconds);
        MetricAggregateStats starvAgg = aggregateDouble(repList, r -> (double) r.starvationCount());
        MetricAggregateStats jainAgg = aggregateOptional(repList, PolicyRepetitionMetrics::getJainsFairnessIndex);
        MetricAggregateStats bypassAgg = aggregateDouble(repList, r -> (double) r.totalBypasses());
        MetricAggregateStats debtAgg = aggregateDouble(repList, r -> (double) r.totalDebtAccrued());

        PolicyAggregateMetrics aggregateMetrics = new PolicyAggregateMetrics(
                avgWaitAgg,
                medWaitAgg,
                p95WaitAgg,
                maxWaitAgg,
                turnAgg,
                thruAgg,
                totalUtilAgg,
                availUtilAgg,
                urgentAgg,
                starvAgg,
                jainAgg,
                bypassAgg,
                debtAgg);

        // Sum distributions and resource analytics cleanly across repetitions (averaging continuous counts where appropriate)
        Map<String, Integer> summedDebtBuckets = new LinkedHashMap<>();
        Map<String, Integer> summedWaitBuckets = new LinkedHashMap<>();
        Map<String, Long> summedCategoryDist = new LinkedHashMap<>();
        Map<String, ResourceAnalyticsAccumulator> resAccums = new LinkedHashMap<>();

        int totalReq = 0;
        int completedReq = 0;
        int waitingReq = 0;
        int urgentReq = 0;
        int assignedUrgent = 0;
        long spanSum = 0L;
        double avgDebtSum = 0.0;
        int maxDebtObserved = 0;
        int compatFailSum = 0;

        for (SingleRunResult run : runs) {
            PolicyRepetitionMetrics rm = run.repMetrics();
            totalReq += rm.totalRequests();
            completedReq += rm.completedRequests();
            waitingReq += rm.waitingRequests();
            urgentReq += rm.urgentRequestCount();
            assignedUrgent += rm.assignedUrgentCount();
            spanSum += rm.simulationSpanSeconds();
            avgDebtSum += rm.averageFairnessDebt();
            maxDebtObserved = Math.max(maxDebtObserved, rm.maxFairnessDebt());
            compatFailSum += rm.compatibilityFailureCount();

            run.debtBuckets().forEach((k, v) -> summedDebtBuckets.merge(k, v, Integer::sum));
            run.waitBuckets().forEach((k, v) -> summedWaitBuckets.merge(k, v, Integer::sum));
            run.categoryDist().forEach((k, v) -> summedCategoryDist.merge(k, v, Long::sum));
            for (ResourceAnalytics ra : run.resourceStats()) {
                resAccums.computeIfAbsent(ra.resourceId(), id -> new ResourceAnalyticsAccumulator(ra.resourceId(), ra.displayName()))
                        .add(ra);
            }
        }

        int n = runs.size();
        List<ResourceAnalytics> aggregatedResources = resAccums.values().stream()
                .map(acc -> acc.toResourceAnalytics(n))
                .toList();

        String weightSummary = String.format("wU=%.2f, wA=%.2f, wF=%.2f",
                weights.getUrgencyWeight(), weights.getAgingWeight(), weights.getFairnessDebtWeight());

        return new PolicyExperimentMetrics(
                policyId,
                policyName,
                weightSummary,
                Math.round((float) totalReq / n),
                Math.round((float) completedReq / n),
                Math.round((float) waitingReq / n),
                avgWaitAgg != null ? avgWaitAgg.mean() : null,
                medWaitAgg != null ? medWaitAgg.mean() : null,
                p95WaitAgg != null ? p95WaitAgg.mean() : null,
                maxWaitAgg != null ? maxWaitAgg.mean() : null,
                turnAgg != null ? turnAgg.mean() : null,
                thruAgg != null ? thruAgg.mean() : null,
                totalUtilAgg != null ? totalUtilAgg.mean() : null,
                availUtilAgg != null ? availUtilAgg.mean() : null,
                urgentAgg != null ? urgentAgg.mean() : null,
                Math.round((float) urgentReq / n),
                Math.round((float) assignedUrgent / n),
                starvAgg != null ? (int) Math.round(starvAgg.mean()) : 0,
                jainAgg != null ? jainAgg.mean() : null,
                Math.round((double) spanSum / n),
                bypassAgg != null ? Math.round(bypassAgg.mean()) : 0L,
                debtAgg != null ? Math.round(debtAgg.mean()) : 0L,
                avgDebtSum / n,
                maxDebtObserved,
                summedDebtBuckets,
                summedWaitBuckets,
                summedCategoryDist,
                aggregatedResources,
                Math.round((float) compatFailSum / n),
                repList,
                aggregateMetrics);
    }

    /**
     * Exact median of a pre-sorted list of finite waiting durations in seconds.
     */
    public static Double calculateMedian(List<Double> sortedValues) {
        if (sortedValues == null || sortedValues.isEmpty()) {
            return null;
        }
        int n = sortedValues.size();
        if ((n & 1) == 1) {
            return sortedValues.get(n / 2);
        }
        return (sortedValues.get((n / 2) - 1) + sortedValues.get(n / 2)) / 2.0;
    }

    /**
     * Nearest-rank percentile ({@code rank = ceil(percentile * N)}, index {@code rank - 1})
     * over a pre-sorted list of observations.
     */
    public static Double calculateNearestRankPercentile(List<Double> sortedValues, double percentile) {
        if (sortedValues == null || sortedValues.isEmpty()) {
            return null;
        }
        int n = sortedValues.size();
        int rank = (int) Math.ceil(percentile * n);
        int index = Math.max(0, Math.min(n - 1, rank - 1));
        return sortedValues.get(index);
    }

    /**
     * Jain's fairness index on transformed waiting outcomes {@code x_i = 1 / (1 + waitingSeconds_i)}:
     * {@code J = (sum x_i)^2 / (N * sum x_i^2)}. Returns {@code null} when empty.
     */
    public static Double calculateJainsFairnessIndex(List<Double> waitingSeconds) {
        if (waitingSeconds == null || waitingSeconds.isEmpty()) {
            return null;
        }
        int n = waitingSeconds.size();
        double sum = 0.0;
        double sumSq = 0.0;
        for (double w : waitingSeconds) {
            double safeWait = Math.max(0.0, w);
            double x = 1.0 / (1.0 + safeWait);
            sum += x;
            sumSq += x * x;
        }
        if (sumSq <= 0.0) {
            return null;
        }
        return (sum * sum) / (n * sumSq);
    }

    private static MetricAggregateStats aggregateOptional(
            List<PolicyRepetitionMetrics> runs,
            Function<PolicyRepetitionMetrics, java.util.Optional<Double>> extractor) {
        List<Double> values = new ArrayList<>();
        for (PolicyRepetitionMetrics r : runs) {
            extractor.apply(r).ifPresent(values::add);
        }
        return MetricAggregateStats.fromValues(values).orElse(null);
    }

    private static MetricAggregateStats aggregateDouble(
            List<PolicyRepetitionMetrics> runs,
            Function<PolicyRepetitionMetrics, Double> extractor) {
        List<Double> values = new ArrayList<>(runs.size());
        for (PolicyRepetitionMetrics r : runs) {
            values.add(extractor.apply(r));
        }
        return MetricAggregateStats.fromValues(values).orElse(null);
    }

    private static final class ResourceAnalyticsAccumulator {
        private final String resourceId;
        private final String displayName;
        private long busySum;
        private long idleSum;
        private double utilSum;
        private int utilCount;
        private long allocSum;

        private ResourceAnalyticsAccumulator(String resourceId, String displayName) {
            this.resourceId = resourceId;
            this.displayName = displayName;
        }

        private void add(ResourceAnalytics ra) {
            busySum += ra.busyMillis();
            idleSum += ra.idleMillis();
            if (ra.utilizationRatio() != null) {
                utilSum += ra.utilizationRatio();
                utilCount++;
            }
            allocSum += ra.allocationCount();
        }

        private ResourceAnalytics toResourceAnalytics(int repetitions) {
            Double avgUtil = utilCount == 0 ? null : utilSum / utilCount;
            return new ResourceAnalytics(
                    resourceId,
                    displayName,
                    Math.round((double) busySum / repetitions),
                    Math.round((double) idleSum / repetitions),
                    avgUtil,
                    Math.round((double) allocSum / repetitions));
        }
    }

    private static List<String> generateFactualObservations(
            ExperimentConfig config,
            List<PolicyExperimentMetrics> results) {
        if (results.isEmpty()) {
            return List.of("No policy results recorded.");
        }
        List<String> notes = new ArrayList<>();

        if (config.mode() == ExperimentMode.DETERMINISTIC && config.repetitions() > 1) {
            notes.add(String.format(
                    "Deterministic mode executed %d identical-workload repetitions as reproducibility checks (not independent stochastic samples).",
                    config.repetitions()));
        } else if (config.mode() == ExperimentMode.SEEDED_STOCHASTIC) {
            notes.add(String.format(
                    "Seeded stochastic mode executed %d repetitions per policy from base seed %d (arrival variation +/-%.0f%%, duration variation +/-%.0f%%).",
                    config.repetitions(), config.randomSeed(),
                    config.arrivalVariationRatio() * 100.0, config.durationVariationRatio() * 100.0));
        }

        results.stream()
                .filter(r -> r.getAverageWaitingSeconds().isPresent())
                .min(Comparator.comparingDouble(r -> r.getAverageWaitingSeconds().orElseThrow()))
                .ifPresent(best -> notes.add(String.format(
                        "Lowest mean waiting time observed: %s (avg=%.1fs, median=%s, p95=%s).",
                        best.getPolicyId(),
                        best.getAverageWaitingSeconds().orElseThrow(),
                        best.getMedianWaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("N/A"),
                        best.getP95WaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("N/A"))));

        results.stream()
                .filter(r -> r.getMaxWaitingSeconds().isPresent())
                .min(Comparator.comparingDouble(r -> r.getMaxWaitingSeconds().orElseThrow()))
                .ifPresent(bestMax -> notes.add(String.format(
                        "Lowest maximum waiting time observed: %s (max=%.1fs, starvationCount=%d at >=%ds threshold).",
                        bestMax.getPolicyId(),
                        bestMax.getMaxWaitingSeconds().orElseThrow(),
                        bestMax.getStarvationCount(),
                        config.starvationThresholdSeconds())));

        results.stream()
                .filter(r -> r.getJainsFairnessIndex().isPresent())
                .max(Comparator.comparingDouble(r -> r.getJainsFairnessIndex().orElseThrow()))
                .ifPresent(mostEqual -> notes.add(String.format(
                        "Highest Jain's waiting equality index J: %s (J=%.4f; measures equality of 1/(1+wait), alongside avg/p95 wait).",
                        mostEqual.getPolicyId(),
                        mostEqual.getJainsFairnessIndex().orElseThrow())));

        results.stream()
                .min(Comparator.comparingLong(PolicyExperimentMetrics::getTotalBypasses))
                .ifPresent(fewest -> notes.add(String.format(
                        "Fewest eligible bypasses recorded: %s (%d bypasses, max debt %d).",
                        fewest.getPolicyId(), fewest.getTotalBypasses(), fewest.getMaxFairnessDebt())));

        return notes;
    }
}
