package com.fairqueue.core.model;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable engine-recorded timeline event for a specific {@link QueueRequest}.
 */
public final class QueueTimelineEvent {

    private final long sequenceNumber;
    private final Instant timestamp;
    private final String requestId;
    private final QueueEventType eventType;
    private final String resourceId;
    private final Integer debtBefore;
    private final Integer debtAfter;
    private final Long opportunityNumber;
    private final String explanation;

    public QueueTimelineEvent(
            long sequenceNumber,
            Instant timestamp,
            String requestId,
            QueueEventType eventType,
            String resourceId,
            Integer debtBefore,
            Integer debtAfter,
            Long opportunityNumber,
            String explanation) {
        this.sequenceNumber = sequenceNumber;
        this.timestamp = Objects.requireNonNull(timestamp, "timestamp must not be null");
        this.requestId = Objects.requireNonNull(requestId, "requestId must not be null");
        this.eventType = Objects.requireNonNull(eventType, "eventType must not be null");
        this.resourceId = resourceId;
        this.debtBefore = debtBefore;
        this.debtAfter = debtAfter;
        this.opportunityNumber = opportunityNumber;
        this.explanation = Objects.requireNonNull(explanation, "explanation must not be null");
    }

    public long getSequenceNumber() {
        return sequenceNumber;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    public String getRequestId() {
        return requestId;
    }

    public QueueEventType getEventType() {
        return eventType;
    }

    public Optional<String> getResourceId() {
        return Optional.ofNullable(resourceId);
    }

    public Optional<Integer> getDebtBefore() {
        return Optional.ofNullable(debtBefore);
    }

    public Optional<Integer> getDebtAfter() {
        return Optional.ofNullable(debtAfter);
    }

    public Optional<Long> getOpportunityNumber() {
        return Optional.ofNullable(opportunityNumber);
    }

    public String getExplanation() {
        return explanation;
    }
}
