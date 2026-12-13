package com.fairqueue.core.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable result of invoking {@code QueueEngine.allocateNext()}.
 */
public final class AllocationResult {

    private final AllocationOutcome outcome;
    private final Instant timestamp;
    private final String explanation;
    private final AllocationDecisionRecord decisionRecord;
    private final int waitingRequestCount;
    private final int availableResourceCount;
    private final int busyResourceCount;
    private final int offlineResourceCount;
    private final List<String> ineligibleWaitingRequestIds;
    private final QueueSnapshot snapshot;

    private AllocationResult(
            AllocationOutcome outcome,
            Instant timestamp,
            String explanation,
            AllocationDecisionRecord decisionRecord,
            int waitingRequestCount,
            int availableResourceCount,
            int busyResourceCount,
            int offlineResourceCount,
            List<String> ineligibleWaitingRequestIds,
            QueueSnapshot snapshot) {
        this.outcome = Objects.requireNonNull(outcome, "outcome must not be null");
        this.timestamp = Objects.requireNonNull(timestamp, "timestamp must not be null");
        this.explanation = Objects.requireNonNull(explanation, "explanation must not be null");
        this.decisionRecord = decisionRecord;
        this.waitingRequestCount = waitingRequestCount;
        this.availableResourceCount = availableResourceCount;
        this.busyResourceCount = busyResourceCount;
        this.offlineResourceCount = offlineResourceCount;
        this.ineligibleWaitingRequestIds = List.copyOf(ineligibleWaitingRequestIds);
        this.snapshot = Objects.requireNonNull(snapshot, "snapshot must not be null");
    }

    public static AllocationResult noWaitingRequests(Instant timestamp, QueueSnapshot snapshot) {
        String message = "No allocation performed: no requests are currently WAITING "
                + "(available resources=" + snapshot.getAvailableResourceCount()
                + ", busy=" + snapshot.getBusyResourceCount()
                + ", offline=" + snapshot.getOfflineResourceCount() + ").";
        return new AllocationResult(
                AllocationOutcome.NO_WAITING_REQUESTS,
                timestamp,
                message,
                null,
                0,
                snapshot.getAvailableResourceCount(),
                snapshot.getBusyResourceCount(),
                snapshot.getOfflineResourceCount(),
                List.of(),
                snapshot
        );
    }

    public static AllocationResult noCompatibleResource(
            Instant timestamp,
            List<String> waitingIds,
            QueueSnapshot snapshot) {
        String message = "No allocation performed: " + waitingIds.size()
                + " WAITING request(s) found, but none matched any currently AVAILABLE resource "
                + "(available resources=" + snapshot.getAvailableResourceCount()
                + ", busy=" + snapshot.getBusyResourceCount()
                + ", offline=" + snapshot.getOfflineResourceCount() + ").";
        return new AllocationResult(
                AllocationOutcome.NO_COMPATIBLE_RESOURCE,
                timestamp,
                message,
                null,
                waitingIds.size(),
                snapshot.getAvailableResourceCount(),
                snapshot.getBusyResourceCount(),
                snapshot.getOfflineResourceCount(),
                waitingIds,
                snapshot
        );
    }

    public static AllocationResult allocated(
            AllocationDecisionRecord record,
            QueueSnapshot snapshot) {
        Objects.requireNonNull(record, "record must not be null");
        String message = "Opportunity #" + record.getOpportunityNumber()
                + ": assigned request '" + record.getSelectedRequestId()
                + "' to resource '" + record.getSelectedResourceId()
                + "' via " + record.getSchedulingPolicyName()
                + " (" + record.getReason() + ").";
        return new AllocationResult(
                AllocationOutcome.ALLOCATED,
                record.getTimestamp(),
                message,
                record,
                snapshot.getWaitingCount(),
                snapshot.getAvailableResourceCount(),
                snapshot.getBusyResourceCount(),
                snapshot.getOfflineResourceCount(),
                record.getIneligibleRequestIds(),
                snapshot
        );
    }

    public AllocationOutcome getOutcome() {
        return outcome;
    }

    public boolean isAllocated() {
        return outcome == AllocationOutcome.ALLOCATED;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    public String getExplanation() {
        return explanation;
    }

    public Optional<AllocationDecisionRecord> getDecisionRecord() {
        return Optional.ofNullable(decisionRecord);
    }

    public int getWaitingRequestCount() {
        return waitingRequestCount;
    }

    public int getAvailableResourceCount() {
        return availableResourceCount;
    }

    public int getBusyResourceCount() {
        return busyResourceCount;
    }

    public int getOfflineResourceCount() {
        return offlineResourceCount;
    }

    public List<String> getIneligibleWaitingRequestIds() {
        return ineligibleWaitingRequestIds;
    }

    public QueueSnapshot getSnapshot() {
        return snapshot;
    }
}
