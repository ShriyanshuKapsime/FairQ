package com.fairqueue.core.config;

import com.fairqueue.core.model.QueueRequest;

import java.util.Comparator;

/**
 * Deterministic tie-breaking strategies applied when candidate requests have equal primary score.
 */
public enum TieBreakingPolicy {

    /**
     * Default deterministic tie-breaker: earlier arrival timestamp, then lexicographical request ID.
     */
    ARRIVAL_THEN_ID {
        @Override
        public Comparator<QueueRequest> requestTieComparator() {
            return Comparator.comparing(QueueRequest::getArrivalTimestamp)
                    .thenComparing(QueueRequest::getRequestId);
        }
    },

    /**
     * Breaks equal scores by higher normalized urgency, then earlier arrival timestamp, then request ID.
     */
    URGENCY_THEN_ARRIVAL_THEN_ID {
        @Override
        public Comparator<QueueRequest> requestTieComparator() {
            return Comparator.comparingDouble(QueueRequest::getNormalizedUrgency).reversed()
                    .thenComparing(QueueRequest::getArrivalTimestamp)
                    .thenComparing(QueueRequest::getRequestId);
        }
    },

    /**
     * Breaks equal scores by higher fairness debt, then earlier arrival timestamp, then request ID.
     */
    DEBT_THEN_ARRIVAL_THEN_ID {
        @Override
        public Comparator<QueueRequest> requestTieComparator() {
            return Comparator.comparingInt(QueueRequest::getFairnessDebt).reversed()
                    .thenComparing(QueueRequest::getArrivalTimestamp)
                    .thenComparing(QueueRequest::getRequestId);
        }
    };

    public abstract Comparator<QueueRequest> requestTieComparator();
}
