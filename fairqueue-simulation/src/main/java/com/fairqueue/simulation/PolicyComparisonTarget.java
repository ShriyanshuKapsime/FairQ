package com.fairqueue.simulation;

import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.algorithm.SchedulingPolicy;
import com.fairqueue.core.config.QueueProfile;

import java.util.Objects;
import java.util.Optional;

/**
 * Policy configuration entry to execute in {@link WorkloadComparisonRunner}.
 */
public final class PolicyComparisonTarget {

    private final String targetName;
    private final SchedulingPolicy schedulingPolicy;
    private final WeightProfile overrideWeights;

    public PolicyComparisonTarget(String targetName, SchedulingPolicy schedulingPolicy) {
        this(targetName, schedulingPolicy, null);
    }

    public PolicyComparisonTarget(
            String targetName,
            SchedulingPolicy schedulingPolicy,
            WeightProfile overrideWeights) {
        this.targetName = Objects.requireNonNull(targetName, "targetName must not be null");
        this.schedulingPolicy = Objects.requireNonNull(schedulingPolicy, "schedulingPolicy must not be null");
        this.overrideWeights = overrideWeights;
    }

    public String getTargetName() {
        return targetName;
    }

    public SchedulingPolicy getSchedulingPolicy() {
        return schedulingPolicy;
    }

    public Optional<WeightProfile> getOverrideWeights() {
        return Optional.ofNullable(overrideWeights);
    }

    public QueueProfile resolveProfile(QueueProfile baseProfile) {
        if (overrideWeights == null) {
            return baseProfile;
        }
        return QueueProfile.builder(baseProfile.getProfileId(), baseProfile.getVersion(), baseProfile.getDomainName())
                .urgencyPolicy(baseProfile.getUrgencyPolicy())
                .agingPolicyConfig(baseProfile.getAgingPolicyConfig())
                .fairnessPolicyConfig(baseProfile.getFairnessPolicyConfig())
                .weightProfile(overrideWeights)
                .resourceSelectionPolicy(baseProfile.getResourceSelectionPolicy())
                .tieBreakingPolicy(baseProfile.getTieBreakingPolicy())
                .illustrativeDefault(overrideWeights.isIllustrativeDefault())
                .build();
    }
}
