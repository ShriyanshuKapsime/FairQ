package com.fairqueue.core.algorithm;

import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.engine.SchedulingContext;
import com.fairqueue.core.exception.InvalidProfileException;
import com.fairqueue.core.model.QueueRequest;

/**
 * Pure Aging + Fairness Debt policy excluding static urgency.
 *
 * <p>Formula: {@code S(i) = wA' * A(i) + wF' * F(i)}, where {@code U(i)} is excluded ({@code 0.0}).
 * When constructed without explicit weights, {@code wA'} and {@code wF'} are derived by renormalizing
 * the active {@link WeightProfile}'s aging and fairness-debt weights to sum to {@code 1.0}
 * (defaulting to {@code 0.5 / 0.5} if both are {@code 0}).
 */
public final class AgingDebtPolicy extends AbstractScoringPolicy {

    private final AgingCalculator agingCalculator = new AgingCalculator();
    private final FairnessDebtManager debtManager = new FairnessDebtManager();
    private final PriorityCalculator priorityCalculator = new PriorityCalculator();
    private final Double explicitAgingWeight;
    private final Double explicitDebtWeight;

    public AgingDebtPolicy() {
        this.explicitAgingWeight = null;
        this.explicitDebtWeight = null;
    }

    public AgingDebtPolicy(double agingWeight, double debtWeight) {
        if (Double.isNaN(agingWeight) || Double.isInfinite(agingWeight) || agingWeight < 0.0
                || Double.isNaN(debtWeight) || Double.isInfinite(debtWeight) || debtWeight < 0.0
                || Math.abs((agingWeight + debtWeight) - 1.0) > 1e-6) {
            throw new InvalidProfileException(
                    "AgingDebtPolicy weights must be non-negative and sum to 1.0, got: "
                            + agingWeight + " + " + debtWeight);
        }
        this.explicitAgingWeight = agingWeight;
        this.explicitDebtWeight = debtWeight;
    }

    @Override
    public String getName() {
        return "Aging + Fairness Debt";
    }

    @Override
    protected CandidateEvaluation evaluateCandidate(QueueRequest candidate, SchedulingContext context) {
        double aging = agingCalculator.calculateAging(
                candidate,
                context.getEvaluationTime(),
                context.getProfile().getAgingPolicyConfig());
        double debt = debtManager.normalizeDebt(
                candidate.getFairnessDebt(),
                context.getProfile().getFairnessPolicyConfig());

        double[] weights = resolveWeights(context.getProfile().getWeightProfile());
        double score = priorityCalculator.calculateTwoCriterionScore(
                weights[0], aging, weights[1], debt);
        return new CandidateEvaluation(candidate, 0.0, aging, debt, 0.0, weights[0], weights[1], score);
    }

    @Override
    protected String buildSelectionReason(CandidateEvaluation winner, SchedulingContext context) {
        return String.format(
                "Aging+Debt score S=%.4f (wA'=%.3f*A=%.4f + wF'=%.3f*F=%.4f; urgency excluded)",
                winner.score(),
                winner.agingWeight(), winner.aging(),
                winner.fairnessWeight(), winner.fairnessDebt());
    }

    private double[] resolveWeights(WeightProfile profile) {
        if (explicitAgingWeight != null) {
            return new double[]{explicitAgingWeight, explicitDebtWeight};
        }
        double sum = profile.getAgingWeight() + profile.getFairnessDebtWeight();
        if (sum <= 0.0) {
            return new double[]{0.5, 0.5};
        }
        return new double[]{profile.getAgingWeight() / sum, profile.getFairnessDebtWeight() / sum};
    }
}
