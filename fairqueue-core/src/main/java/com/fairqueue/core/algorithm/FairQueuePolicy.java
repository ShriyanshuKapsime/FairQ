package com.fairqueue.core.algorithm;

import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.engine.SchedulingContext;
import com.fairqueue.core.model.QueueRequest;

/**
 * Full Adaptive Fairness-Aware Scheduling (AFAS) policy.
 *
 * <p>Formula: {@code S(i) = wU * U(i) + wA * A(i) + wF * F(i)}, where:
 * <ul>
 *   <li>{@code U(i)} is normalized domain urgency in {@code [0, 1]}</li>
 *   <li>{@code A(i)} is normalized waiting-time aging in {@code [0, 1]}</li>
 *   <li>{@code F(i)} is normalized postponement-based fairness debt in {@code [0, 1]}</li>
 *   <li>{@code wU + wA + wF = 1.0} from the profile's {@link WeightProfile}</li>
 * </ul>
 *
 * <p>This is a pure candidate selector; fairness debt updates remain centrally owned by the engine.
 */
public final class FairQueuePolicy extends AbstractScoringPolicy {

    private final AgingCalculator agingCalculator = new AgingCalculator();
    private final FairnessDebtManager debtManager = new FairnessDebtManager();
    private final PriorityCalculator priorityCalculator = new PriorityCalculator();

    @Override
    public String getName() {
        return "FairQueue AFAS (Urgency + Aging + Fairness Debt)";
    }

    @Override
    protected CandidateEvaluation evaluateCandidate(QueueRequest candidate, SchedulingContext context) {
        double urgency = context.getProfile().getUrgencyPolicy().resolveUrgency(candidate);
        double aging = agingCalculator.calculateAging(
                candidate,
                context.getEvaluationTime(),
                context.getProfile().getAgingPolicyConfig());
        double debt = debtManager.normalizeDebt(
                candidate.getFairnessDebt(),
                context.getProfile().getFairnessPolicyConfig());
        WeightProfile weights = context.getProfile().getWeightProfile();
        double score = priorityCalculator.calculateAfasScore(urgency, aging, debt, weights);
        return new CandidateEvaluation(
                candidate,
                urgency,
                aging,
                debt,
                weights.getUrgencyWeight(),
                weights.getAgingWeight(),
                weights.getFairnessDebtWeight(),
                score);
    }

    @Override
    protected String buildSelectionReason(CandidateEvaluation winner, SchedulingContext context) {
        return String.format(
                "AFAS score S=%.4f (%.3f*U[%.4f] + %.3f*A[%.4f] + %.3f*F[%.4f])",
                winner.score(),
                winner.urgencyWeight(), winner.urgency(),
                winner.agingWeight(), winner.aging(),
                winner.fairnessWeight(), winner.fairnessDebt());
    }
}
