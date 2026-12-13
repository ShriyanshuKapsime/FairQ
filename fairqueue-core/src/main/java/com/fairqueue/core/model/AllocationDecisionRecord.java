package com.fairqueue.core.model;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable audit record explaining a single successful allocation opportunity using
 * decision-time state preserved at allocation.
 */
public final class AllocationDecisionRecord {

    private final long opportunityNumber;
    private final Instant timestamp;
    private final String schedulingPolicyName;
    private final String resourceSelectionPolicyName;
    private final String selectedRequestId;
    private final String selectedResourceId;
    private final List<String> eligibleRequestIds;
    private final List<String> ineligibleRequestIds;
    private final List<String> availableResourceIds;
    private final List<String> compatibleResourceIds;
    private final List<String> bypassedEligibleRequestIds;
    private final List<BypassedDebtUpdate> bypassedDebtUpdates;
    private final Map<String, String> ineligibleReasons;
    private final List<CandidateScoreBreakdown> candidateBreakdowns;
    private final String reason;

    public AllocationDecisionRecord(
            long opportunityNumber,
            Instant timestamp,
            String schedulingPolicyName,
            String resourceSelectionPolicyName,
            String selectedRequestId,
            String selectedResourceId,
            List<String> eligibleRequestIds,
            List<String> ineligibleRequestIds,
            List<String> compatibleResourceIds,
            List<String> bypassedEligibleRequestIds,
            List<CandidateScoreBreakdown> candidateBreakdowns,
            String reason) {
        this(
                opportunityNumber,
                timestamp,
                schedulingPolicyName,
                resourceSelectionPolicyName,
                selectedRequestId,
                selectedResourceId,
                eligibleRequestIds,
                ineligibleRequestIds,
                compatibleResourceIds,
                compatibleResourceIds,
                bypassedEligibleRequestIds,
                List.of(),
                Map.of(),
                candidateBreakdowns,
                reason
        );
    }

    public AllocationDecisionRecord(
            long opportunityNumber,
            Instant timestamp,
            String schedulingPolicyName,
            String resourceSelectionPolicyName,
            String selectedRequestId,
            String selectedResourceId,
            List<String> eligibleRequestIds,
            List<String> ineligibleRequestIds,
            List<String> availableResourceIds,
            List<String> compatibleResourceIds,
            List<String> bypassedEligibleRequestIds,
            List<BypassedDebtUpdate> bypassedDebtUpdates,
            Map<String, String> ineligibleReasons,
            List<CandidateScoreBreakdown> candidateBreakdowns,
            String reason) {
        this.opportunityNumber = opportunityNumber;
        this.timestamp = Objects.requireNonNull(timestamp, "timestamp must not be null");
        this.schedulingPolicyName = Objects.requireNonNull(schedulingPolicyName, "schedulingPolicyName must not be null");
        this.resourceSelectionPolicyName = Objects.requireNonNull(
                resourceSelectionPolicyName, "resourceSelectionPolicyName must not be null");
        this.selectedRequestId = Objects.requireNonNull(selectedRequestId, "selectedRequestId must not be null");
        this.selectedResourceId = Objects.requireNonNull(selectedResourceId, "selectedResourceId must not be null");
        this.eligibleRequestIds = List.copyOf(eligibleRequestIds);
        this.ineligibleRequestIds = List.copyOf(ineligibleRequestIds);
        this.availableResourceIds = List.copyOf(availableResourceIds);
        this.compatibleResourceIds = List.copyOf(compatibleResourceIds);
        this.bypassedEligibleRequestIds = List.copyOf(bypassedEligibleRequestIds);
        this.bypassedDebtUpdates = List.copyOf(bypassedDebtUpdates);
        this.ineligibleReasons = Collections.unmodifiableMap(new LinkedHashMap<>(ineligibleReasons));
        this.candidateBreakdowns = List.copyOf(candidateBreakdowns);
        this.reason = Objects.requireNonNull(reason, "reason must not be null");
    }

    public long getOpportunityNumber() {
        return opportunityNumber;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    public String getSchedulingPolicyName() {
        return schedulingPolicyName;
    }

    public String getResourceSelectionPolicyName() {
        return resourceSelectionPolicyName;
    }

    public String getSelectedRequestId() {
        return selectedRequestId;
    }

    public String getSelectedResourceId() {
        return selectedResourceId;
    }

    public List<String> getEligibleRequestIds() {
        return eligibleRequestIds;
    }

    public List<String> getIneligibleRequestIds() {
        return ineligibleRequestIds;
    }

    public List<String> getAvailableResourceIds() {
        return availableResourceIds;
    }

    public List<String> getCompatibleResourceIds() {
        return compatibleResourceIds;
    }

    public List<String> getBypassedEligibleRequestIds() {
        return bypassedEligibleRequestIds;
    }

    public List<BypassedDebtUpdate> getBypassedDebtUpdates() {
        return bypassedDebtUpdates;
    }

    public Map<String, String> getIneligibleReasons() {
        return ineligibleReasons;
    }

    public List<CandidateScoreBreakdown> getCandidateBreakdowns() {
        return candidateBreakdowns;
    }

    public String getReason() {
        return reason;
    }
}
