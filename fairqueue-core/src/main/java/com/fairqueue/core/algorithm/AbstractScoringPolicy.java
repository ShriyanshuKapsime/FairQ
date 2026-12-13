package com.fairqueue.core.algorithm;

import com.fairqueue.core.engine.SchedulingContext;
import com.fairqueue.core.exception.InvalidRequestException;
import com.fairqueue.core.model.CandidateScoreBreakdown;
import com.fairqueue.core.model.QueueRequest;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Base template for pure score-based {@link SchedulingPolicy} implementations.
 *
 * <p>Centralizes ranking, IEEE-754 tie-tolerance handling, deterministic tie-breaking via
 * {@code TieBreakingPolicy}, and full per-candidate {@link CandidateScoreBreakdown} construction
 * including decision-time criterion weights.
 */
public abstract class AbstractScoringPolicy implements SchedulingPolicy {

    /**
     * Fixed quantization precision ({@code 1e-11}) applied before comparing candidate scores.
     *
     * <p>Mapping scores onto discrete integer bins eliminates IEEE-754 rounding noise while
     * preserving a strict weak ordering (transitive and antisymmetric) required by
     * {@link List#sort(Comparator)}.
     */
    public static final double SCORE_QUANTIZATION_SCALE = 100_000_000_000.0;

    @Override
    public final PolicySelection selectCandidate(SchedulingContext context) {
        List<QueueRequest> eligible = context.getEligibleRequests();
        if (eligible.isEmpty()) {
            throw new InvalidRequestException(getName() + " requires at least one eligible request");
        }

        List<CandidateEvaluation> evaluations = new ArrayList<>(eligible.size());
        for (QueueRequest candidate : eligible) {
            evaluations.add(evaluateCandidate(candidate, context));
        }

        Comparator<QueueRequest> tieComparator =
                context.getProfile().getTieBreakingPolicy().requestTieComparator()
                        .thenComparing(QueueRequest::getRequestId);
        evaluations.sort((a, b) -> {
            int scoreCmp = Long.compare(quantizeScore(b.score()), quantizeScore(a.score()));
            if (scoreCmp != 0) {
                return scoreCmp;
            }
            return tieComparator.compare(a.request(), b.request());
        });

        List<CandidateScoreBreakdown> breakdowns = new ArrayList<>(evaluations.size());
        for (int index = 0; index < evaluations.size(); index++) {
            CandidateEvaluation eval = evaluations.get(index);
            breakdowns.add(new CandidateScoreBreakdown(
                    eval.request().getRequestId(),
                    index + 1,
                    eval.urgency(),
                    eval.aging(),
                    eval.fairnessDebt(),
                    eval.urgencyWeight(),
                    eval.agingWeight(),
                    eval.fairnessWeight(),
                    eval.score(),
                    eval.request().getFairnessDebt(),
                    index == 0,
                    context.getCompatibleResourceIds(eval.request().getRequestId())
            ));
        }

        CandidateEvaluation winner = evaluations.getFirst();
        String reason = buildSelectionReason(winner, context);
        return new PolicySelection(winner.request(), breakdowns, reason);
    }

    protected abstract CandidateEvaluation evaluateCandidate(QueueRequest candidate, SchedulingContext context);

    protected abstract String buildSelectionReason(CandidateEvaluation winner, SchedulingContext context);

    private static long quantizeScore(double score) {
        return Math.round(score * SCORE_QUANTIZATION_SCALE);
    }

    protected record CandidateEvaluation(
            QueueRequest request,
            double urgency,
            double aging,
            double fairnessDebt,
            double urgencyWeight,
            double agingWeight,
            double fairnessWeight,
            double score) {
    }
}
