package com.fairqueue.core.engine;

import com.fairqueue.core.algorithm.FairnessDebtManager;
import com.fairqueue.core.algorithm.PolicySelection;
import com.fairqueue.core.algorithm.SchedulingPolicy;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.exception.InvalidRequestException;
import com.fairqueue.core.exception.ResourceUnavailableException;
import com.fairqueue.core.model.AllocationDecisionRecord;
import com.fairqueue.core.model.AllocationResult;
import com.fairqueue.core.model.BypassedDebtUpdate;
import com.fairqueue.core.model.QueueEventType;
import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.QueueSnapshot;
import com.fairqueue.core.model.QueueTimelineEvent;
import com.fairqueue.core.model.RequestStatus;
import com.fairqueue.core.model.ResourceStatus;
import com.fairqueue.core.model.ServiceResource;
import com.fairqueue.core.repository.QueueRepository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Engine-owned coordinator that executes each allocation opportunity atomically.
 *
 * <p>Recalculates resource availability and request eligibility from fresh repository state,
 * delegates pure candidate scoring to {@link SchedulingPolicy}, delegates resource choice to
 * {@code ResourceSelectionPolicy}, and commits request/resource state transitions, centralized
 * fairness debt increments, decision records, and timeline events together.
 */
final class AllocationCoordinator {

    private final CompatibilityEvaluator compatibilityEvaluator = new CompatibilityEvaluator();
    private final FairnessDebtManager fairnessDebtManager = new FairnessDebtManager();
    private Instant engineStartedAt;
    private long opportunityCounter = 0L;
    private long timelineSequence = 0L;

    AllocationCoordinator(Instant engineStartedAt) {
        this.engineStartedAt = Objects.requireNonNull(engineStartedAt, "engineStartedAt must not be null");
    }

    void reset(Instant now, QueueRepository repository) {
        this.opportunityCounter = 0L;
        this.timelineSequence = 0L;
        this.engineStartedAt = Objects.requireNonNull(now, "now must not be null");
        repository.clear();
    }

    void recordLifecycleEvent(
            QueueRepository repository,
            Instant timestamp,
            String requestId,
            QueueEventType eventType,
            String resourceId,
            Integer debtBefore,
            Integer debtAfter,
            Long opportunityNumber,
            String explanation) {
        timelineSequence++;
        repository.appendTimelineEvent(new QueueTimelineEvent(
                timelineSequence,
                timestamp,
                requestId,
                eventType,
                resourceId,
                debtBefore,
                debtAfter,
                opportunityNumber,
                explanation
        ));
    }

    AllocationResult allocateNext(
            Instant now,
            QueueProfile profile,
            SchedulingPolicy schedulingPolicy,
            QueueRepository repository) {
        Objects.requireNonNull(now, "now must not be null");
        Objects.requireNonNull(profile, "profile must not be null");
        Objects.requireNonNull(schedulingPolicy, "schedulingPolicy must not be null");
        Objects.requireNonNull(repository, "repository must not be null");

        List<QueueRequest> allRequests = repository.findAllRequests();
        List<ServiceResource> allResources = repository.findAllResources();

        List<String> availableResourceIds = allResources.stream()
                .filter(res -> res.getStatus() == ResourceStatus.AVAILABLE)
                .map(ServiceResource::getResourceId)
                .toList();

        List<QueueRequest> waitingRequests = new ArrayList<>();
        for (QueueRequest request : allRequests) {
            if (request.getStatus() == RequestStatus.WAITING) {
                waitingRequests.add(request);
            }
        }

        if (waitingRequests.isEmpty()) {
            QueueSnapshot snapshot = buildSnapshot(now, profile, schedulingPolicy, repository);
            return AllocationResult.noWaitingRequests(now, snapshot);
        }

        List<QueueRequest> eligibleRequests = new ArrayList<>();
        List<String> eligibleIds = new ArrayList<>();
        List<String> ineligibleIds = new ArrayList<>();
        Map<String, String> ineligibleReasons = new LinkedHashMap<>();
        Map<String, List<ServiceResource>> compatibleByRequestId = new LinkedHashMap<>();

        for (QueueRequest waiting : waitingRequests) {
            List<ServiceResource> compatible =
                    compatibilityEvaluator.findCompatibleAvailableResources(waiting, allResources);
            if (compatible.isEmpty()) {
                ineligibleIds.add(waiting.getRequestId());
                ineligibleReasons.put(
                        waiting.getRequestId(),
                        buildIneligibleReason(waiting, availableResourceIds));
            } else {
                eligibleRequests.add(waiting);
                eligibleIds.add(waiting.getRequestId());
                compatibleByRequestId.put(waiting.getRequestId(), compatible);
            }
        }

        if (eligibleRequests.isEmpty()) {
            QueueSnapshot snapshot = buildSnapshot(now, profile, schedulingPolicy, repository);
            return AllocationResult.noCompatibleResource(now, ineligibleIds, snapshot);
        }

        SchedulingContext context = new SchedulingContext(
                now,
                profile,
                eligibleRequests,
                compatibleByRequestId
        );
        PolicySelection selection = schedulingPolicy.selectCandidate(context);
        QueueRequest selectedRequest = selection.getSelectedRequest();

        List<ServiceResource> compatibleForWinner = compatibleByRequestId.get(selectedRequest.getRequestId());
        if (compatibleForWinner == null || compatibleForWinner.isEmpty()) {
            throw new InvalidRequestException(
                    "Policy '" + schedulingPolicy.getName()
                            + "' selected an ineligible request: " + selectedRequest.getRequestId());
        }

        ServiceResource selectedResource = profile.getResourceSelectionPolicy()
                .selectResource(selectedRequest, compatibleForWinner);
        if (!compatibleForWinner.contains(selectedResource)) {
            throw new ResourceUnavailableException(
                    "ResourceSelectionPolicy selected a resource that is not compatible or not available: "
                            + selectedResource.getResourceId());
        }

        // Explicit lifecycle rule: allocation moves WAITING -> ASSIGNED (not SERVING).
        // Fairness debt on the selected request is preserved until startService() clears it.
        selectedRequest.getStatus().requireValidTransition(selectedRequest.getRequestId(), RequestStatus.ASSIGNED);

        opportunityCounter++;

        for (QueueRequest eligible : eligibleRequests) {
            List<String> compatibleIds = compatibleByRequestId.get(eligible.getRequestId()).stream()
                    .map(ServiceResource::getResourceId)
                    .toList();
            recordLifecycleEvent(
                    repository,
                    now,
                    eligible.getRequestId(),
                    QueueEventType.ELIGIBLE_AT_OPPORTUNITY,
                    null,
                    eligible.getFairnessDebt(),
                    eligible.getFairnessDebt(),
                    opportunityCounter,
                    "Eligible at opportunity #" + opportunityCounter
                            + "; compatible available resources: " + compatibleIds
            );
        }

        for (Map.Entry<String, String> entry : ineligibleReasons.entrySet()) {
            int existingDebt = waitingRequests.stream()
                    .filter(r -> r.getRequestId().equals(entry.getKey()))
                    .mapToInt(QueueRequest::getFairnessDebt)
                    .findFirst()
                    .orElse(0);
            recordLifecycleEvent(
                    repository,
                    now,
                    entry.getKey(),
                    QueueEventType.INELIGIBLE_AT_OPPORTUNITY,
                    null,
                    existingDebt,
                    existingDebt,
                    opportunityCounter,
                    "Opportunity #" + opportunityCounter + ": " + entry.getValue()
            );
        }

        QueueRequest assignedRequest = QueueRequest.snapshot(
                selectedRequest.getRequestId(),
                selectedRequest.getServiceCategory(),
                selectedRequest.getLabel(),
                selectedRequest.getRequiredCapabilities(),
                selectedRequest.getNormalizedUrgency(),
                RequestStatus.ASSIGNED,
                selectedRequest.getArrivalTimestamp(),
                now,
                null,
                null,
                selectedResource.getResourceId(),
                selectedRequest.getFairnessDebt()
        );

        ServiceResource occupiedResource = ServiceResource.snapshot(
                selectedResource.getResourceId(),
                selectedResource.getDisplayName(),
                selectedResource.getCapabilities(),
                ResourceStatus.BUSY,
                assignedRequest.getRequestId(),
                selectedResource.getCompletedCount(),
                selectedResource.getTotalBusyMillis()
        );

        repository.saveRequest(assignedRequest);
        repository.saveResource(occupiedResource);

        recordLifecycleEvent(
                repository,
                now,
                assignedRequest.getRequestId(),
                QueueEventType.REQUEST_ASSIGNED,
                occupiedResource.getResourceId(),
                assignedRequest.getFairnessDebt(),
                assignedRequest.getFairnessDebt(),
                opportunityCounter,
                "Selected at opportunity #" + opportunityCounter + " by " + schedulingPolicy.getName()
                        + " and assigned to " + occupiedResource.getResourceId()
                        + " (" + selection.getReason() + "). Debt (" + assignedRequest.getFairnessDebt()
                        + ") preserved until service starts."
        );

        // Centralized debt update: increment once only for non-selected eligible requests at this opportunity.
        List<String> bypassedIds = new ArrayList<>();
        List<BypassedDebtUpdate> bypassedDebtUpdates = new ArrayList<>();
        for (QueueRequest candidate : eligibleRequests) {
            if (!candidate.getRequestId().equals(assignedRequest.getRequestId())) {
                int debtBefore = candidate.getFairnessDebt();
                QueueRequest updatedDebtRequest = fairnessDebtManager.incrementOnBypass(
                        candidate,
                        profile.getFairnessPolicyConfig());
                int debtAfter = updatedDebtRequest.getFairnessDebt();
                repository.saveRequest(updatedDebtRequest);
                bypassedIds.add(candidate.getRequestId());
                bypassedDebtUpdates.add(new BypassedDebtUpdate(candidate.getRequestId(), debtBefore, debtAfter));

                String capNote = (debtAfter == debtBefore)
                        ? " (already at configured cap Dmax=" + profile.getFairnessPolicyConfig().getMaxDebt() + ")"
                        : "";
                recordLifecycleEvent(
                        repository,
                        now,
                        candidate.getRequestId(),
                        QueueEventType.REQUEST_BYPASSED_DEBT_UPDATED,
                        null,
                        debtBefore,
                        debtAfter,
                        opportunityCounter,
                        "Bypassed at opportunity #" + opportunityCounter + " in favor of "
                                + assignedRequest.getRequestId() + "; fairness debt "
                                + debtBefore + " -> " + debtAfter + capNote
                );
            }
        }

        List<String> compatibleResourceIds = compatibleForWinner.stream()
                .map(ServiceResource::getResourceId)
                .toList();

        AllocationDecisionRecord record = new AllocationDecisionRecord(
                opportunityCounter,
                now,
                schedulingPolicy.getName(),
                profile.getResourceSelectionPolicy().getName(),
                assignedRequest.getRequestId(),
                occupiedResource.getResourceId(),
                eligibleIds,
                ineligibleIds,
                availableResourceIds,
                compatibleResourceIds,
                bypassedIds,
                bypassedDebtUpdates,
                ineligibleReasons,
                selection.getCandidateBreakdowns(),
                selection.getReason()
        );
        repository.appendDecisionRecord(record);

        QueueSnapshot snapshot = buildSnapshot(now, profile, schedulingPolicy, repository);
        return AllocationResult.allocated(record, snapshot);
    }

    QueueSnapshot buildSnapshot(
            Instant now,
            QueueProfile profile,
            SchedulingPolicy schedulingPolicy,
            QueueRepository repository) {
        return new QueueSnapshot(
                now,
                engineStartedAt,
                profile.getProfileId(),
                schedulingPolicy.getName(),
                profile.getResourceSelectionPolicy().getName(),
                repository.findAllRequests(),
                repository.findAllResources(),
                repository.findAllDecisionRecords(),
                repository.findAllTimelineEvents()
        );
    }

    private static String buildIneligibleReason(QueueRequest waiting, List<String> availableResourceIds) {
        if (availableResourceIds.isEmpty()) {
            return "No resources were AVAILABLE at this opportunity; fairness debt unchanged.";
        }
        return "Required capabilities " + waiting.getRequiredCapabilities()
                + " did not match any AVAILABLE resource " + availableResourceIds
                + "; fairness debt unchanged.";
    }
}
