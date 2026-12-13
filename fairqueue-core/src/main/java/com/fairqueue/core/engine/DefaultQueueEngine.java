package com.fairqueue.core.engine;

import com.fairqueue.core.algorithm.FairnessDebtManager;
import com.fairqueue.core.algorithm.FcfsPolicy;
import com.fairqueue.core.algorithm.SchedulingPolicy;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.config.ResourceSelectionPolicy;
import com.fairqueue.core.exception.InvalidRequestException;
import com.fairqueue.core.exception.ResourceUnavailableException;
import com.fairqueue.core.model.AllocationResult;
import com.fairqueue.core.model.QueueEventType;
import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.QueueSnapshot;
import com.fairqueue.core.model.RequestStatus;
import com.fairqueue.core.model.ResourceStatus;
import com.fairqueue.core.model.ServiceResource;
import com.fairqueue.core.repository.InMemoryQueueRepository;
import com.fairqueue.core.repository.QueueRepository;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Thread-safe default implementation of {@link QueueEngine}.
 *
 * <p>Exclusively owns all request lifecycle transitions, timestamps (via an injectable {@link Clock}),
 * resource availability transitions, fairness debt updates, timeline audit events, and runtime
 * policy switching.
 */
public final class DefaultQueueEngine implements QueueEngine {

    private QueueProfile profile;
    private SchedulingPolicy schedulingPolicy;
    private final Clock clock;
    private final QueueRepository repository;
    private final AllocationCoordinator allocationCoordinator;
    private final FairnessDebtManager fairnessDebtManager = new FairnessDebtManager();
    private final CopyOnWriteArrayList<EngineEventListener> listeners = new CopyOnWriteArrayList<>();
    private final ReentrantLock lock = new ReentrantLock();

    public DefaultQueueEngine() {
        this(QueueProfile.illustrativeBaseline(), new FcfsPolicy(), Clock.systemUTC());
    }

    public DefaultQueueEngine(QueueProfile profile, SchedulingPolicy schedulingPolicy, Clock clock) {
        this.profile = Objects.requireNonNull(profile, "profile must not be null");
        this.schedulingPolicy = Objects.requireNonNull(schedulingPolicy, "schedulingPolicy must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.repository = new InMemoryQueueRepository();
        this.allocationCoordinator = new AllocationCoordinator(this.clock.instant());
    }

    @Override
    public QueueRequest register(QueueRequest request) {
        if (request == null) {
            throw new InvalidRequestException("Submitted request must not be null");
        }
        if (request.getStatus() != RequestStatus.WAITING || request.getAssignedResourceId().isPresent()) {
            throw new InvalidRequestException(
                    "New submissions must start in WAITING state with no assigned resource");
        }

        QueueRequest registered;
        QueueSnapshot snapshot;
        lock.lock();
        try {
            if (repository.containsRequest(request.getRequestId())) {
                throw new InvalidRequestException(
                        "Duplicate request ID: '" + request.getRequestId() + "'");
            }
            double resolvedUrgency = profile.getUrgencyPolicy().resolveUrgency(request);
            Instant now = clock.instant();
            registered = QueueRequest.snapshot(
                    request.getRequestId(),
                    request.getServiceCategory(),
                    request.getLabel(),
                    request.getRequiredCapabilities(),
                    resolvedUrgency,
                    RequestStatus.WAITING,
                    now,
                    null,
                    null,
                    null,
                    null,
                    0
            );
            repository.saveRequest(registered);
            allocationCoordinator.recordLifecycleEvent(
                    repository,
                    now,
                    registered.getRequestId(),
                    QueueEventType.REQUEST_REGISTERED,
                    null,
                    0,
                    0,
                    null,
                    String.format("Registered '%s' (%s, urgency=%.2f, required=%s) as WAITING",
                            registered.getLabel(),
                            registered.getServiceCategory(),
                            resolvedUrgency,
                            registered.getRequiredCapabilities())
            );
            snapshot = allocationCoordinator.buildSnapshot(now, profile, schedulingPolicy, repository);
        } finally {
            lock.unlock();
        }
        notifyListeners(snapshot);
        return registered;
    }

    @Override
    public ServiceResource registerResource(ServiceResource resource) {
        if (resource == null) {
            throw new InvalidRequestException("ServiceResource must not be null");
        }
        if (resource.getStatus() != ResourceStatus.AVAILABLE || resource.getCurrentRequestId().isPresent()) {
            throw new InvalidRequestException(
                    "Newly registered resources must start AVAILABLE with no active request");
        }

        ServiceResource registered;
        QueueSnapshot snapshot;
        lock.lock();
        try {
            if (repository.containsResource(resource.getResourceId())) {
                throw new InvalidRequestException(
                        "Duplicate resource ID: '" + resource.getResourceId() + "'");
            }
            registered = ServiceResource.create(
                    resource.getResourceId(),
                    resource.getDisplayName(),
                    resource.getCapabilities()
            );
            repository.saveResource(registered);
            snapshot = allocationCoordinator.buildSnapshot(clock.instant(), profile, schedulingPolicy, repository);
        } finally {
            lock.unlock();
        }
        notifyListeners(snapshot);
        return registered;
    }

    @Override
    public AllocationResult allocateNext() {
        AllocationResult result;
        lock.lock();
        try {
            Instant now = clock.instant();
            result = allocationCoordinator.allocateNext(now, profile, schedulingPolicy, repository);
        } finally {
            lock.unlock();
        }
        notifyListeners(result.getSnapshot());
        return result;
    }

    @Override
    public QueueRequest startService(String requestId) {
        QueueRequest servingCleared;
        QueueSnapshot snapshot;
        lock.lock();
        try {
            QueueRequest existing = requireRequest(requestId);
            existing.getStatus().requireValidTransition(existing.getRequestId(), RequestStatus.SERVING);

            Instant now = clock.instant();
            int debtBefore = existing.getFairnessDebt();
            QueueRequest servingWithPriorDebt = QueueRequest.snapshot(
                    existing.getRequestId(),
                    existing.getServiceCategory(),
                    existing.getLabel(),
                    existing.getRequiredCapabilities(),
                    existing.getNormalizedUrgency(),
                    RequestStatus.SERVING,
                    existing.getArrivalTimestamp(),
                    existing.getAssignedTimestamp().orElse(null),
                    now,
                    null,
                    existing.getAssignedResourceId().orElse(null),
                    debtBefore
            );
            servingCleared = fairnessDebtManager.clearOnServiceStart(servingWithPriorDebt);
            repository.saveRequest(servingCleared);

            String resourceId = servingCleared.getAssignedResourceId().orElse(null);
            String debtNote = debtBefore > 0
                    ? "; fairness debt cleared " + debtBefore + " -> 0"
                    : "";
            allocationCoordinator.recordLifecycleEvent(
                    repository,
                    now,
                    servingCleared.getRequestId(),
                    QueueEventType.SERVICE_STARTED,
                    resourceId,
                    debtBefore,
                    0,
                    null,
                    "Service started on resource " + resourceId + debtNote
            );
            snapshot = allocationCoordinator.buildSnapshot(now, profile, schedulingPolicy, repository);
        } finally {
            lock.unlock();
        }
        notifyListeners(snapshot);
        return servingCleared;
    }

    @Override
    public QueueRequest complete(String requestId) {
        QueueRequest completed;
        QueueSnapshot snapshot;
        lock.lock();
        try {
            QueueRequest existing = requireRequest(requestId);
            existing.getStatus().requireValidTransition(existing.getRequestId(), RequestStatus.COMPLETED);

            Instant now = clock.instant();
            String resourceId = existing.getAssignedResourceId()
                    .orElseThrow(() -> new ResourceUnavailableException(
                            "Serving request '" + requestId + "' has no assigned resource"));
            releaseResource(resourceId, existing, now, true);

            completed = QueueRequest.snapshot(
                    existing.getRequestId(),
                    existing.getServiceCategory(),
                    existing.getLabel(),
                    existing.getRequiredCapabilities(),
                    existing.getNormalizedUrgency(),
                    RequestStatus.COMPLETED,
                    existing.getArrivalTimestamp(),
                    existing.getAssignedTimestamp().orElse(null),
                    existing.getServiceStartTimestamp().orElse(null),
                    now,
                    resourceId,
                    existing.getFairnessDebt()
            );
            repository.saveRequest(completed);
            allocationCoordinator.recordLifecycleEvent(
                    repository,
                    now,
                    completed.getRequestId(),
                    QueueEventType.SERVICE_COMPLETED,
                    resourceId,
                    completed.getFairnessDebt(),
                    completed.getFairnessDebt(),
                    null,
                    "Service completed; resource " + resourceId + " released to AVAILABLE"
            );
            snapshot = allocationCoordinator.buildSnapshot(now, profile, schedulingPolicy, repository);
        } finally {
            lock.unlock();
        }
        notifyListeners(snapshot);
        return completed;
    }

    @Override
    public QueueRequest cancel(String requestId) {
        QueueRequest cancelled;
        QueueSnapshot snapshot;
        lock.lock();
        try {
            QueueRequest existing = requireRequest(requestId);
            existing.getStatus().requireValidTransition(existing.getRequestId(), RequestStatus.CANCELLED);

            Instant now = clock.instant();
            String releasedResourceId = existing.getAssignedResourceId().orElse(null);
            if (releasedResourceId != null) {
                releaseResource(releasedResourceId, existing, now, false);
            }

            cancelled = QueueRequest.snapshot(
                    existing.getRequestId(),
                    existing.getServiceCategory(),
                    existing.getLabel(),
                    existing.getRequiredCapabilities(),
                    existing.getNormalizedUrgency(),
                    RequestStatus.CANCELLED,
                    existing.getArrivalTimestamp(),
                    existing.getAssignedTimestamp().orElse(null),
                    existing.getServiceStartTimestamp().orElse(null),
                    now,
                    releasedResourceId,
                    existing.getFairnessDebt()
            );
            repository.saveRequest(cancelled);
            String releaseNote = releasedResourceId != null
                    ? "; released resource " + releasedResourceId + " to AVAILABLE"
                    : "";
            allocationCoordinator.recordLifecycleEvent(
                    repository,
                    now,
                    cancelled.getRequestId(),
                    QueueEventType.REQUEST_CANCELLED,
                    releasedResourceId,
                    cancelled.getFairnessDebt(),
                    cancelled.getFairnessDebt(),
                    null,
                    "Request cancelled from " + existing.getStatus() + releaseNote
            );
            snapshot = allocationCoordinator.buildSnapshot(now, profile, schedulingPolicy, repository);
        } finally {
            lock.unlock();
        }
        notifyListeners(snapshot);
        return cancelled;
    }

    @Override
    public QueueRequest expire(String requestId) {
        QueueRequest expired;
        QueueSnapshot snapshot;
        lock.lock();
        try {
            QueueRequest existing = requireRequest(requestId);
            existing.getStatus().requireValidTransition(existing.getRequestId(), RequestStatus.EXPIRED);

            Instant now = clock.instant();
            expired = QueueRequest.snapshot(
                    existing.getRequestId(),
                    existing.getServiceCategory(),
                    existing.getLabel(),
                    existing.getRequiredCapabilities(),
                    existing.getNormalizedUrgency(),
                    RequestStatus.EXPIRED,
                    existing.getArrivalTimestamp(),
                    null,
                    null,
                    now,
                    null,
                    existing.getFairnessDebt()
            );
            repository.saveRequest(expired);
            allocationCoordinator.recordLifecycleEvent(
                    repository,
                    now,
                    expired.getRequestId(),
                    QueueEventType.REQUEST_EXPIRED,
                    null,
                    expired.getFairnessDebt(),
                    expired.getFairnessDebt(),
                    null,
                    "Request expired while WAITING"
            );
            snapshot = allocationCoordinator.buildSnapshot(now, profile, schedulingPolicy, repository);
        } finally {
            lock.unlock();
        }
        notifyListeners(snapshot);
        return expired;
    }

    @Override
    public ServiceResource setResourceStatus(String resourceId, ResourceStatus targetStatus) {
        if (targetStatus == null || targetStatus == ResourceStatus.BUSY) {
            throw new ResourceUnavailableException(
                    "Resources can only be manually transitioned to AVAILABLE or OFFLINE");
        }
        ServiceResource updated;
        QueueSnapshot snapshot;
        lock.lock();
        try {
            ServiceResource resource = repository.findResourceById(requireCleanId(resourceId, "Resource ID"))
                    .orElseThrow(() -> new ResourceUnavailableException("Unknown resource ID: '" + resourceId + "'"));
            if (resource.getStatus() == ResourceStatus.BUSY) {
                throw new ResourceUnavailableException(
                        "Cannot change status of BUSY resource '" + resourceId
                                + "' while serving request '" + resource.getCurrentRequestId().orElse("") + "'");
            }
            updated = ServiceResource.snapshot(
                    resource.getResourceId(),
                    resource.getDisplayName(),
                    resource.getCapabilities(),
                    targetStatus,
                    null,
                    resource.getCompletedCount(),
                    resource.getTotalBusyMillis()
            );
            repository.saveResource(updated);
            snapshot = allocationCoordinator.buildSnapshot(clock.instant(), profile, schedulingPolicy, repository);
        } finally {
            lock.unlock();
        }
        notifyListeners(snapshot);
        return updated;
    }

    @Override
    public void setSchedulingPolicy(SchedulingPolicy schedulingPolicy) {
        Objects.requireNonNull(schedulingPolicy, "schedulingPolicy must not be null");
        QueueSnapshot snapshot;
        lock.lock();
        try {
            this.schedulingPolicy = schedulingPolicy;
            snapshot = allocationCoordinator.buildSnapshot(clock.instant(), profile, this.schedulingPolicy, repository);
        } finally {
            lock.unlock();
        }
        notifyListeners(snapshot);
    }

    @Override
    public void setResourceSelectionPolicy(ResourceSelectionPolicy resourceSelectionPolicy) {
        Objects.requireNonNull(resourceSelectionPolicy, "resourceSelectionPolicy must not be null");
        QueueSnapshot snapshot;
        lock.lock();
        try {
            this.profile = QueueProfile.builder(profile.getProfileId(), profile.getVersion(), profile.getDomainName())
                    .urgencyPolicy(profile.getUrgencyPolicy())
                    .agingPolicyConfig(profile.getAgingPolicyConfig())
                    .fairnessPolicyConfig(profile.getFairnessPolicyConfig())
                    .weightProfile(profile.getWeightProfile())
                    .resourceSelectionPolicy(resourceSelectionPolicy)
                    .tieBreakingPolicy(profile.getTieBreakingPolicy())
                    .illustrativeDefault(profile.isIllustrativeDefault())
                    .build();
            snapshot = allocationCoordinator.buildSnapshot(clock.instant(), this.profile, schedulingPolicy, repository);
        } finally {
            lock.unlock();
        }
        notifyListeners(snapshot);
    }

    @Override
    public void updateProfile(QueueProfile newProfile) {
        Objects.requireNonNull(newProfile, "newProfile must not be null");
        QueueSnapshot snapshot;
        lock.lock();
        try {
            this.profile = newProfile;
            snapshot = allocationCoordinator.buildSnapshot(clock.instant(), this.profile, schedulingPolicy, repository);
        } finally {
            lock.unlock();
        }
        notifyListeners(snapshot);
    }

    @Override
    public void reset() {
        QueueSnapshot snapshot;
        lock.lock();
        try {
            Instant now = clock.instant();
            allocationCoordinator.reset(now, repository);
            snapshot = allocationCoordinator.buildSnapshot(now, profile, schedulingPolicy, repository);
        } finally {
            lock.unlock();
        }
        notifyListeners(snapshot);
    }

    @Override
    public void addListener(EngineEventListener listener) {
        Objects.requireNonNull(listener, "listener must not be null");
        listeners.addIfAbsent(listener);
    }

    @Override
    public void removeListener(EngineEventListener listener) {
        listeners.remove(listener);
    }

    @Override
    public QueueSnapshot getSnapshot() {
        lock.lock();
        try {
            return allocationCoordinator.buildSnapshot(clock.instant(), profile, schedulingPolicy, repository);
        } finally {
            lock.unlock();
        }
    }

    @Override
    public SchedulingPolicy getSchedulingPolicy() {
        lock.lock();
        try {
            return schedulingPolicy;
        } finally {
            lock.unlock();
        }
    }

    @Override
    public QueueProfile getProfile() {
        lock.lock();
        try {
            return profile;
        } finally {
            lock.unlock();
        }
    }

    private void notifyListeners(QueueSnapshot snapshot) {
        for (EngineEventListener listener : List.copyOf(listeners)) {
            listener.onEngineUpdated(snapshot);
        }
    }

    private QueueRequest requireRequest(String requestId) {
        String cleanId = requireCleanId(requestId, "Request ID");
        return repository.findRequestById(cleanId)
                .orElseThrow(() -> new InvalidRequestException("Unknown request ID: '" + cleanId + "'"));
    }

    private String requireCleanId(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new InvalidRequestException(fieldName + " must not be null or blank");
        }
        return value.trim();
    }

    private void releaseResource(
            String resourceId,
            QueueRequest request,
            Instant now,
            boolean completedNormally) {
        ServiceResource resource = repository.findResourceById(resourceId)
                .orElseThrow(() -> new ResourceUnavailableException("Unknown resource ID: '" + resourceId + "'"));

        long additionalBusyMillis = 0L;
        if (request.getStatus() == RequestStatus.SERVING && request.getServiceStartTimestamp().isPresent()) {
            long elapsed = Duration.between(request.getServiceStartTimestamp().get(), now).toMillis();
            additionalBusyMillis = Math.max(0L, elapsed);
        }

        long nextCompletedCount = completedNormally ? resource.getCompletedCount() + 1 : resource.getCompletedCount();
        ServiceResource released = ServiceResource.snapshot(
                resource.getResourceId(),
                resource.getDisplayName(),
                resource.getCapabilities(),
                ResourceStatus.AVAILABLE,
                null,
                nextCompletedCount,
                resource.getTotalBusyMillis() + additionalBusyMillis
        );
        repository.saveResource(released);
    }
}
