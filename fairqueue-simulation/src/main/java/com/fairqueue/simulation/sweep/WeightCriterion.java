package com.fairqueue.simulation.sweep;

/**
 * Target AFAS criterion varied during {@link ParameterSweepType#WEIGHT_SINGLE_VARIABLE}.
 */
public enum WeightCriterion {
    URGENCY("Urgency Weight (wU)"),
    AGING("Aging Weight (wA)"),
    FAIRNESS_DEBT("Fairness Debt Weight (wF)");

    private final String displayName;

    WeightCriterion(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    @Override
    public String toString() {
        return displayName;
    }
}
