package com.fairqueue.simulation;

import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.engine.DefaultQueueEngine;
import com.fairqueue.core.engine.OperationalMetrics;
import com.fairqueue.core.engine.OperationalMetricsCalculator;
import com.fairqueue.core.engine.QueueEngine;
import com.fairqueue.core.model.AllocationDecisionRecord;
import com.fairqueue.core.model.AllocationResult;
import com.fairqueue.core.model.BypassedDebtUpdate;
import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.QueueSnapshot;
import com.fairqueue.core.model.ResourceStatus;
import com.fairqueue.core.model.ServiceResource;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Deterministic discrete-event workload runner executing identical {@link SimulationWorkload}
 * scenarios across multiple {@link PolicyComparisonTarget} configurations using {@link SimulatedClock}.
 */
public final class WorkloadComparisonRunner {

    private static final Instant SIMULATION_START = Instant.parse("2026-01-01T09:00:00Z");

    private enum EventKind {
        SERVICE_COMPLETED(0),
        REQUEST_ARRIVED(1);

        final int priorityOrder;

        EventKind(int priorityOrder) {
            this.priorityOrder = priorityOrder;
        }
    }

    private record SimEvent(
            Instant time,
            EventKind kind,
            long sequence,
            SimulationRequestSpec requestSpec) {
    }

    public List<PolicyComparisonMetrics> comparePolicies(
            SimulationWorkload workload,
            List<PolicyComparisonTarget> targets) {
        Objects.requireNonNull(workload, "workload must not be null");
        Objects.requireNonNull(targets, "targets must not be null");
        List<PolicyComparisonMetrics> results = new ArrayList<>(targets.size());
        for (PolicyComparisonTarget target : targets) {
            results.add(runSingle(workload, target));
        }
        return List.copyOf(results);
    }

    public PolicyComparisonMetrics runSingle(
            SimulationWorkload workload,
            PolicyComparisonTarget target) {
        Objects.requireNonNull(workload, "workload must not be null");
        Objects.requireNonNull(target, "target must not be null");

        SimulatedClock clock = new SimulatedClock(SIMULATION_START);
        QueueProfile effectiveProfile = target.resolveProfile(workload.getBaseProfile());
        QueueEngine engine = new DefaultQueueEngine(effectiveProfile, target.getSchedulingPolicy(), clock);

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
                        .thenComparingInt(e -> e.kind().priorityOrder)
                        .thenComparingLong(SimEvent::sequence));

        long sequenceCounter = 0L;
        for (SimulationRequestSpec spec : workload.getRequests()) {
            specById.put(spec.requestId(), spec);
            eventQueue.add(new SimEvent(
                    SIMULATION_START.plusSeconds(spec.arrivalOffsetSeconds()),
                    EventKind.REQUEST_ARRIVED,
                    sequenceCounter++,
                    spec));
        }

        while (!eventQueue.isEmpty()) {
            Instant currentTime = eventQueue.peek().time();
            clock.advanceTo(currentTime);

            while (!eventQueue.isEmpty() && eventQueue.peek().time().equals(currentTime)) {
                SimEvent event = eventQueue.poll();
                if (event.kind() == EventKind.SERVICE_COMPLETED) {
                    engine.complete(event.requestSpec().requestId());
                } else if (event.kind() == EventKind.REQUEST_ARRIVED) {
                    engine.register(event.requestSpec().toQueueRequest());
                }
            }

            // Allocate as many compatible waiting requests as available resources permit at currentTime.
            while (true) {
                AllocationResult allocation = engine.allocateNext();
                if (!allocation.isAllocated()) {
                    break;
                }
                String selectedId = allocation.getDecisionRecord().orElseThrow().getSelectedRequestId();
                engine.startService(selectedId);
                SimulationRequestSpec spec = specById.get(selectedId);
                eventQueue.add(new SimEvent(
                        currentTime.plusSeconds(spec.serviceDurationSeconds()),
                        EventKind.SERVICE_COMPLETED,
                        sequenceCounter++,
                        spec));
            }
        }

        QueueSnapshot finalSnapshot = engine.getSnapshot();
        OperationalMetrics opMetrics = new OperationalMetricsCalculator().calculate(finalSnapshot);
        return buildComparisonMetrics(target, effectiveProfile.getWeightProfile(), finalSnapshot, opMetrics);
    }

    private static PolicyComparisonMetrics buildComparisonMetrics(
            PolicyComparisonTarget target,
            WeightProfile weights,
            QueueSnapshot snapshot,
            OperationalMetrics opMetrics) {
        long totalBypasses = 0L;
        long totalDebtAccrued = 0L;
        int maxDebtObserved = 0;
        Set<String> requestsWithDebt = new HashSet<>();

        Map<String, String> categoryById = new HashMap<>();
        for (QueueRequest r : snapshot.getRequests()) {
            categoryById.put(r.getRequestId(), r.getServiceCategory());
            if (r.getFairnessDebt() > maxDebtObserved) {
                maxDebtObserved = r.getFairnessDebt();
            }
            if (r.getFairnessDebt() > 0) {
                requestsWithDebt.add(r.getRequestId());
            }
        }

        Map<String, Long> categoryDist = new LinkedHashMap<>();
        Map<String, Long> resourceDist = new LinkedHashMap<>();
        for (AllocationDecisionRecord rec : snapshot.getDecisionHistory()) {
            totalBypasses += rec.getBypassedEligibleRequestIds().size();
            for (BypassedDebtUpdate update : rec.getBypassedDebtUpdates()) {
                int delta = Math.max(0, update.getDebtAfter() - update.getDebtBefore());
                totalDebtAccrued += delta;
                if (update.getDebtAfter() > maxDebtObserved) {
                    maxDebtObserved = update.getDebtAfter();
                }
                if (update.getDebtAfter() > 0) {
                    requestsWithDebt.add(update.getRequestId());
                }
            }
            String category = categoryById.getOrDefault(rec.getSelectedRequestId(), "Unknown");
            categoryDist.merge(category, 1L, Long::sum);
            resourceDist.merge(rec.getSelectedResourceId(), 1L, Long::sum);
        }

        String weightSummary = String.format("wU=%.2f, wA=%.2f, wF=%.2f",
                weights.getUrgencyWeight(), weights.getAgingWeight(), weights.getFairnessDebtWeight());
        Duration span = Duration.between(snapshot.getEngineStartedAt(), snapshot.getCapturedAt());

        return new PolicyComparisonMetrics(
                target.getTargetName(),
                target.getSchedulingPolicy().getName(),
                weightSummary,
                snapshot.getTotalRequestCount(),
                snapshot.getCompletedCount(),
                snapshot.getWaitingCount(),
                opMetrics.getAverageWaitingDuration().orElse(null),
                opMetrics.getMaxWaitingDuration().orElse(null),
                opMetrics.getResourceUtilizationRatio().orElse(null),
                span.isNegative() ? Duration.ZERO : span,
                totalBypasses,
                totalDebtAccrued,
                maxDebtObserved,
                requestsWithDebt.size(),
                categoryDist,
                resourceDist,
                snapshot.getDecisionHistory()
        );
    }
}
