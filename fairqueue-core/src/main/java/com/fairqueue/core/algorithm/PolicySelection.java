package com.fairqueue.core.algorithm;

import com.fairqueue.core.model.CandidateScoreBreakdown;
import com.fairqueue.core.model.QueueRequest;

import java.util.List;
import java.util.Objects;

/**
 * Pure, side-effect-free output produced by a {@link SchedulingPolicy}.
 */
public final class PolicySelection {

    private final QueueRequest selectedRequest;
    private final List<CandidateScoreBreakdown> candidateBreakdowns;
    private final String reason;

    public PolicySelection(
            QueueRequest selectedRequest,
            List<CandidateScoreBreakdown> candidateBreakdowns,
            String reason) {
        this.selectedRequest = Objects.requireNonNull(selectedRequest, "selectedRequest must not be null");
        this.candidateBreakdowns = List.copyOf(candidateBreakdowns);
        this.reason = Objects.requireNonNull(reason, "reason must not be null");
    }

    public QueueRequest getSelectedRequest() {
        return selectedRequest;
    }

    public List<CandidateScoreBreakdown> getCandidateBreakdowns() {
        return candidateBreakdowns;
    }

    public String getReason() {
        return reason;
    }
}
