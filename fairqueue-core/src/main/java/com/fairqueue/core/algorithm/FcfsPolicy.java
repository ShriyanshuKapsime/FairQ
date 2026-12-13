package com.fairqueue.core.algorithm;

import com.fairqueue.core.engine.SchedulingContext;
import com.fairqueue.core.exception.InvalidRequestException;
import com.fairqueue.core.model.CandidateScoreBreakdown;
import com.fairqueue.core.model.QueueRequest;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Pure First Come First Served (FCFS) scheduling baseline.
 *
 * <p>Orders eligible requests strictly by earliest arrival timestamp, breaking exact ties
 * deterministically by lexicographical {@code requestId}. Ignores urgency, aging, and fairness debt.
 */
public final class FcfsPolicy implements SchedulingPolicy {

    private static final Comparator<QueueRequest> FCFS_COMPARATOR =
            Comparator.comparing(QueueRequest::getArrivalTimestamp)
                    .thenComparing(QueueRequest::getRequestId);

    @Override
    public String getName() {
        return "FCFS (First Come First Served)";
    }

    @Override
    public PolicySelection selectCandidate(SchedulingContext context) {
        List<QueueRequest> eligible = context.getEligibleRequests();
        if (eligible.isEmpty()) {
            throw new InvalidRequestException("FcfsPolicy requires at least one eligible request");
        }

        List<QueueRequest> ordered = new ArrayList<>(eligible);
        ordered.sort(FCFS_COMPARATOR);

        QueueRequest winner = ordered.getFirst();
        List<CandidateScoreBreakdown> breakdowns = new ArrayList<>(ordered.size());
        for (int index = 0; index < ordered.size(); index++) {
            QueueRequest candidate = ordered.get(index);
            breakdowns.add(new CandidateScoreBreakdown(
                    candidate.getRequestId(),
                    index + 1,
                    0.0,
                    0.0,
                    0.0,
                    0.0,
                    0.0,
                    0.0,
                    0.0,
                    candidate.getFairnessDebt(),
                    index == 0,
                    context.getCompatibleResourceIds(candidate.getRequestId())
            ));
        }

        String reason = "Earliest arrival timestamp (" + winner.getArrivalTimestamp()
                + ") with deterministic request ID tie-break";
        return new PolicySelection(winner, breakdowns, reason);
    }
}
