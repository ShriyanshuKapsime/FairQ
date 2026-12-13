package com.fairqueue.core.algorithm;

import com.fairqueue.core.engine.SchedulingContext;
import com.fairqueue.core.model.QueueRequest;

/**
 * Pure Static Priority policy ranking eligible requests strictly by normalized urgency.
 *
 * <p>Formula: {@code S(i) = U(i)} where {@code U(i)} is resolved via the profile's {@code UrgencyPolicy}.
 * Aging and fairness debt are excluded ({@code A(i) = 0}, {@code F(i) = 0}).
 */
public final class StaticPriorityPolicy extends AbstractScoringPolicy {

    @Override
    public String getName() {
        return "Static Priority (Urgency Only)";
    }

    @Override
    protected CandidateEvaluation evaluateCandidate(QueueRequest candidate, SchedulingContext context) {
        double urgency = context.getProfile().getUrgencyPolicy().resolveUrgency(candidate);
        return new CandidateEvaluation(candidate, urgency, 0.0, 0.0, 1.0, 0.0, 0.0, urgency);
    }

    @Override
    protected String buildSelectionReason(CandidateEvaluation winner, SchedulingContext context) {
        return String.format(
                "Highest static urgency U=%.4f with %s tie-breaking",
                winner.urgency(),
                context.getProfile().getTieBreakingPolicy().name());
    }
}
