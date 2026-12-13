package com.fairqueue.core.model;

import java.util.List;
import java.util.Objects;

/**
 * Immutable per-candidate evaluation summary captured at decision time during an allocation opportunity.
 */
public final class CandidateScoreBreakdown {

    private final String requestId;
    private final int rank;
    private final double urgencyValue;
    private final double agingValue;
    private final double fairnessDebtValue;
    private final double urgencyWeight;
    private final double agingWeight;
    private final double fairnessWeight;
    private final double finalScore;
    private final int rawDebtAtDecision;
    private final boolean selected;
    private final List<String> compatibleResourceIds;

    public CandidateScoreBreakdown(
            String requestId,
            int rank,
            double urgencyValue,
            double agingValue,
            double fairnessDebtValue,
            double finalScore,
            List<String> compatibleResourceIds) {
        this(
                requestId,
                rank,
                urgencyValue,
                agingValue,
                fairnessDebtValue,
                0.0,
                0.0,
                0.0,
                finalScore,
                0,
                rank == 1,
                compatibleResourceIds
        );
    }

    public CandidateScoreBreakdown(
            String requestId,
            int rank,
            double urgencyValue,
            double agingValue,
            double fairnessDebtValue,
            double urgencyWeight,
            double agingWeight,
            double fairnessWeight,
            double finalScore,
            int rawDebtAtDecision,
            boolean selected,
            List<String> compatibleResourceIds) {
        this.requestId = Objects.requireNonNull(requestId, "requestId must not be null");
        this.rank = rank;
        this.urgencyValue = urgencyValue;
        this.agingValue = agingValue;
        this.fairnessDebtValue = fairnessDebtValue;
        this.urgencyWeight = urgencyWeight;
        this.agingWeight = agingWeight;
        this.fairnessWeight = fairnessWeight;
        this.finalScore = finalScore;
        this.rawDebtAtDecision = rawDebtAtDecision;
        this.selected = selected;
        this.compatibleResourceIds = List.copyOf(compatibleResourceIds);
    }

    public String getRequestId() {
        return requestId;
    }

    public int getRank() {
        return rank;
    }

    public double getUrgencyValue() {
        return urgencyValue;
    }

    public double getAgingValue() {
        return agingValue;
    }

    public double getFairnessDebtValue() {
        return fairnessDebtValue;
    }

    public double getUrgencyWeight() {
        return urgencyWeight;
    }

    public double getAgingWeight() {
        return agingWeight;
    }

    public double getFairnessWeight() {
        return fairnessWeight;
    }

    public double getFinalScore() {
        return finalScore;
    }

    public int getRawDebtAtDecision() {
        return rawDebtAtDecision;
    }

    public boolean isSelected() {
        return selected;
    }

    public List<String> getCompatibleResourceIds() {
        return compatibleResourceIds;
    }
}
