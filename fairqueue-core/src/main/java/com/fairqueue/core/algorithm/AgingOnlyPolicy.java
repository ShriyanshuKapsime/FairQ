package com.fairqueue.core.algorithm;

import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.engine.SchedulingContext;
import com.fairqueue.core.exception.InvalidProfileException;
import com.fairqueue.core.model.QueueRequest;

/**
 * Pure Aging-Only policy combining normalized urgency and waiting-time aging without fairness debt.
 *
 * <p>Formula: {@code S(i) = wU' * U(i) + wA' * A(i)}, where {@code F(i)} is excluded ({@code 0.0}).
 * When constructed without explicit weights, {@code wU'} and {@code wA'} are derived by renormalizing
 * the active {@link WeightProfile}'s urgency and aging weights to sum to {@code 1.0}
 * (defaulting to {@code 0.5 / 0.5} if both are {@code 0}).
 */
public final class AgingOnlyPolicy extends AbstractScoringPolicy {

    private final AgingCalculator agingCalculator = new AgingCalculator();
    private final PriorityCalculator priorityCalculator = new PriorityCalculator();
    private final Double explicitUrgencyWeight;
    private final Double explicitAgingWeight;

    public AgingOnlyPolicy() {
        this.explicitUrgencyWeight = null;
        this.explicitAgingWeight = null;
    }

    public AgingOnlyPolicy(double urgencyWeight, double agingWeight) {
        if (Double.isNaN(urgencyWeight) || Double.isInfinite(urgencyWeight) || urgencyWeight < 0.0
                || Double.isNaN(agingWeight) || Double.isInfinite(agingWeight) || agingWeight < 0.0
                || Math.abs((urgencyWeight + agingWeight) - 1.0) > 1e-6) {
            throw new InvalidProfileException(
                    "AgingOnlyPolicy weights must be non-negative and sum to 1.0, got: "
                            + urgencyWeight + " + " + agingWeight);
        }
        this.explicitUrgencyWeight = urgencyWeight;
        this.explicitAgingWeight = agingWeight;
    }

    @Override
    public String getName() {
        return "Aging Only (Urgency + Aging)";
    }

    @Override
    protected CandidateEvaluation evaluateCandidate(QueueRequest candidate, SchedulingContext context) {
        double urgency = context.getProfile().getUrgencyPolicy().resolveUrgency(candidate);
        double aging = agingCalculator.calculateAging(
                candidate,
                context.getEvaluationTime(),
                context.getProfile().getAgingPolicyConfig());

        double[] weights = resolveWeights(context.getProfile().getWeightProfile());
        double score = priorityCalculator.calculateTwoCriterionScore(
                weights[0], urgency, weights[1], aging);
        return new CandidateEvaluation(candidate, urgency, aging, 0.0, weights[0], weights[1], 0.0, score);
    }

    @Override
    protected String buildSelectionReason(CandidateEvaluation winner, SchedulingContext context) {
        return String.format(
                "Aging-Only score S=%.4f (wU'=%.3f*U=%.4f + wA'=%.3f*A=%.4f; debt excluded)",
                winner.score(),
                winner.urgencyWeight(), winner.urgency(),
                winner.agingWeight(), winner.aging());
    }

    private double[] resolveWeights(WeightProfile profile) {
        if (explicitUrgencyWeight != null) {
            return new double[]{explicitUrgencyWeight, explicitAgingWeight};
        }
        double sum = profile.getUrgencyWeight() + profile.getAgingWeight();
        if (sum <= 0.0) {
            return new double[]{0.5, 0.5};
        }
        return new double[]{profile.getUrgencyWeight() / sum, profile.getAgingWeight() / sum};
    }
}
