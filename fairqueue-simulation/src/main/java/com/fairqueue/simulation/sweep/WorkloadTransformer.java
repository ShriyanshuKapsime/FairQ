package com.fairqueue.simulation.sweep;

import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.model.ServiceResource;
import com.fairqueue.simulation.SimulationRequestSpec;
import com.fairqueue.simulation.SimulationWorkload;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Pure deterministic transformer producing modified {@link SimulationWorkload} and immutable
 * {@link WeightProfile} instances for a {@link ParameterCombination}.
 *
 * <p>Transform semantics:
 * <ul>
 *   <li><b>Arrival load multiplier ({@code M_load}):</b> {@code nextArrival = round(baseArrival / M_load)}.
 *       Higher multipliers compress inter-arrival gaps (higher demand / congestion).</li>
 *   <li><b>Service duration multiplier ({@code M_dur}):</b> {@code nextDuration = max(1, round(baseDur * M_dur))}.</li>
 *   <li><b>Resource capacity ({@code K}):</b> Scales resources by prioritizing distinct capability coverage
 *       when reducing below baseline count, or round-robin cloning existing capability-specific resources
 *       when expanding above baseline count. Never fabricates universal wildcard capabilities.</li>
 * </ul>
 */
public final class WorkloadTransformer {

    public SimulationWorkload transform(SimulationWorkload base, ParameterCombination combo) {
        Objects.requireNonNull(base, "base must not be null");
        Objects.requireNonNull(combo, "combo must not be null");

        List<SimulationRequestSpec> transformedRequests = new ArrayList<>(base.getRequests().size());
        for (SimulationRequestSpec req : base.getRequests()) {
            long scaledArrival = Math.max(0L, Math.round(req.arrivalOffsetSeconds() / combo.arrivalLoadMultiplier()));
            long scaledDuration = Math.max(1L, Math.round(req.serviceDurationSeconds() * combo.durationMultiplier()));
            transformedRequests.add(new SimulationRequestSpec(
                    req.requestId(),
                    req.label(),
                    req.serviceCategory(),
                    req.requiredCapabilities(),
                    req.normalizedUrgency(),
                    scaledArrival,
                    scaledDuration));
        }

        List<ServiceResource> scaledResources = scaleResources(base.getResources(), combo.resourceCount());
        Set<String> offlineIds = resolveOfflineIds(scaledResources, base.getOfflineResourceIds(), combo.offlineResourceCount());

        return new SimulationWorkload(
                base.getWorkloadId() + "-combo-" + combo.combinationIndex(),
                base.getTitle() + " [" + combo.label() + "]",
                base.getDescription(),
                base.getBaseProfile(),
                scaledResources,
                transformedRequests,
                offlineIds);
    }

    public WeightProfile buildWeightProfile(ParameterCombination combo, String baseLabel) {
        return WeightProfile.of(
                "sweep-w-" + combo.combinationIndex(),
                "1.0-sweep",
                baseLabel + " [" + combo.label() + "]",
                combo.urgencyWeight(),
                combo.agingWeight(),
                combo.fairnessDebtWeight(),
                Instant.now(),
                false);
    }

    private static List<ServiceResource> scaleResources(List<ServiceResource> baseResources, int targetCount) {
        if (baseResources.isEmpty()) {
            throw new InvalidSweepConfigurationException("Base workload must define at least one resource.");
        }
        int baseSize = baseResources.size();
        if (targetCount == baseSize) {
            return baseResources.stream()
                    .map(r -> ServiceResource.create(r.getResourceId(), r.getDisplayName(), r.getCapabilities()))
                    .toList();
        }
        if (targetCount < baseSize) {
            // Order greedily by capability coverage diversity first so capability coverage degrades gracefully.
            List<ServiceResource> ordered = new ArrayList<>(baseResources);
            List<ServiceResource> selected = new ArrayList<>(targetCount);
            Set<String> coveredCaps = new LinkedHashSet<>();
            while (selected.size() < targetCount && !ordered.isEmpty()) {
                ServiceResource best = ordered.stream()
                        .max(Comparator
                                .comparingLong((ServiceResource r) -> r.getCapabilities().stream()
                                        .filter(c -> !coveredCaps.contains(c)).count())
                                .thenComparingInt(r -> r.getCapabilities().size()))
                        .orElseThrow();
                ordered.remove(best);
                coveredCaps.addAll(best.getCapabilities());
                selected.add(ServiceResource.create(best.getResourceId(), best.getDisplayName(), best.getCapabilities()));
            }
            return selected;
        }

        // Scale up by cloning existing capability-specific units round-robin (no fake universal resources).
        List<ServiceResource> expanded = new ArrayList<>(targetCount);
        for (int i = 0; i < targetCount; i++) {
            ServiceResource template = baseResources.get(i % baseSize);
            if (i < baseSize) {
                expanded.add(ServiceResource.create(
                        template.getResourceId(),
                        template.getDisplayName(),
                        template.getCapabilities()));
            } else {
                int replicaNum = (i / baseSize) + 1;
                expanded.add(ServiceResource.create(
                        template.getResourceId() + "-R" + replicaNum,
                        template.getDisplayName() + " (#" + replicaNum + ")",
                        template.getCapabilities()));
            }
        }
        return expanded;
    }

    private static Set<String> resolveOfflineIds(
            List<ServiceResource> resources,
            Set<String> baseOfflineIds,
            int targetOfflineCount) {
        Set<String> result = new LinkedHashSet<>();
        for (ServiceResource res : resources) {
            if (baseOfflineIds.contains(res.getResourceId()) && result.size() < resources.size() - 1) {
                result.add(res.getResourceId());
            }
        }
        int needed = Math.min(targetOfflineCount, Math.max(0, resources.size() - 1));
        for (int i = resources.size() - 1; i >= 0 && result.size() < needed; i--) {
            result.add(resources.get(i).getResourceId());
        }
        return result;
    }
}
