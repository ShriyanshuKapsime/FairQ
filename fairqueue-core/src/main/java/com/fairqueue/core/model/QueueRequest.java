package com.fairqueue.core.model;

import com.fairqueue.core.exception.InvalidRequestException;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Immutable representation of a service request submitted to or managed by {@code QueueEngine}.
 *
 * <p>Callers construct new request submissions via {@link #create(String, String, Set, double)}
 * or {@link #create(String, String, Set, double, String)}. All lifecycle transitions, timestamps,
 * resource assignments, and fairness debt updates are owned exclusively by the engine.
 */
public final class QueueRequest {

    private final String requestId;
    private final String serviceCategory;
    private final String label;
    private final Set<String> requiredCapabilities;
    private final double normalizedUrgency;
    private final RequestStatus status;
    private final Instant arrivalTimestamp;
    private final Instant assignedTimestamp;
    private final Instant serviceStartTimestamp;
    private final Instant terminalTimestamp;
    private final String assignedResourceId;
    private final int fairnessDebt;

    private QueueRequest(
            String requestId,
            String serviceCategory,
            String label,
            Set<String> requiredCapabilities,
            double normalizedUrgency,
            RequestStatus status,
            Instant arrivalTimestamp,
            Instant assignedTimestamp,
            Instant serviceStartTimestamp,
            Instant terminalTimestamp,
            String assignedResourceId,
            int fairnessDebt) {
        this.requestId = requestId;
        this.serviceCategory = serviceCategory;
        this.label = label;
        this.requiredCapabilities = requiredCapabilities;
        this.normalizedUrgency = normalizedUrgency;
        this.status = status;
        this.arrivalTimestamp = arrivalTimestamp;
        this.assignedTimestamp = assignedTimestamp;
        this.serviceStartTimestamp = serviceStartTimestamp;
        this.terminalTimestamp = terminalTimestamp;
        this.assignedResourceId = assignedResourceId;
        this.fairnessDebt = fairnessDebt;
    }

    /**
     * Creates an initial {@link RequestStatus#WAITING} request submission.
     */
    public static QueueRequest create(
            String requestId,
            String serviceCategory,
            Set<String> requiredCapabilities,
            double normalizedUrgency) {
        return create(requestId, serviceCategory, requiredCapabilities, normalizedUrgency, serviceCategory);
    }

    /**
     * Creates an initial {@link RequestStatus#WAITING} request submission with a descriptive label.
     */
    public static QueueRequest create(
            String requestId,
            String serviceCategory,
            Set<String> requiredCapabilities,
            double normalizedUrgency,
            String label) {
        String cleanId = requireNonBlank(requestId, "Request ID");
        String cleanCategory = requireNonBlank(serviceCategory, "Service category");
        String cleanLabel = (label == null || label.isBlank()) ? cleanCategory : label.trim();
        Set<String> normalizedCaps = normalizeCapabilities(requiredCapabilities);
        if (Double.isNaN(normalizedUrgency) || Double.isInfinite(normalizedUrgency)
                || normalizedUrgency < 0.0 || normalizedUrgency > 1.0) {
            throw new InvalidRequestException(
                    "Normalized urgency must be within [0.0, 1.0], got: " + normalizedUrgency);
        }
        return new QueueRequest(
                cleanId,
                cleanCategory,
                cleanLabel,
                normalizedCaps,
                normalizedUrgency,
                RequestStatus.WAITING,
                null,
                null,
                null,
                null,
                null,
                0
        );
    }

    /**
     * Creates an immutable snapshot instance representing engine-managed request state.
     */
    public static QueueRequest snapshot(
            String requestId,
            String serviceCategory,
            String label,
            Set<String> requiredCapabilities,
            double normalizedUrgency,
            RequestStatus status,
            Instant arrivalTimestamp,
            Instant assignedTimestamp,
            Instant serviceStartTimestamp,
            Instant terminalTimestamp,
            String assignedResourceId,
            int fairnessDebt) {
        Objects.requireNonNull(status, "status must not be null");
        if (fairnessDebt < 0) {
            throw new InvalidRequestException("fairnessDebt must be non-negative");
        }
        return new QueueRequest(
                requireNonBlank(requestId, "Request ID"),
                requireNonBlank(serviceCategory, "Service category"),
                (label == null || label.isBlank()) ? serviceCategory.trim() : label.trim(),
                normalizeCapabilities(requiredCapabilities),
                normalizedUrgency,
                status,
                arrivalTimestamp,
                assignedTimestamp,
                serviceStartTimestamp,
                terminalTimestamp,
                assignedResourceId,
                fairnessDebt
        );
    }

    private static String requireNonBlank(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new InvalidRequestException(fieldName + " must not be null or blank");
        }
        return value.trim();
    }

    private static Set<String> normalizeCapabilities(Set<String> capabilities) {
        if (capabilities == null) {
            throw new InvalidRequestException("Required capabilities set must not be null");
        }
        Set<String> cleaned = new LinkedHashSet<>();
        for (String capability : capabilities) {
            if (capability == null || capability.isBlank()) {
                throw new InvalidRequestException("Capability entries must not be null or blank");
            }
            cleaned.add(capability.trim());
        }
        return Set.copyOf(cleaned);
    }

    public String getRequestId() {
        return requestId;
    }

    public String getServiceCategory() {
        return serviceCategory;
    }

    public String getLabel() {
        return label;
    }

    public Set<String> getRequiredCapabilities() {
        return requiredCapabilities;
    }

    public double getNormalizedUrgency() {
        return normalizedUrgency;
    }

    public RequestStatus getStatus() {
        return status;
    }

    public Instant getArrivalTimestamp() {
        return arrivalTimestamp;
    }

    public Optional<Instant> getAssignedTimestamp() {
        return Optional.ofNullable(assignedTimestamp);
    }

    public Optional<Instant> getServiceStartTimestamp() {
        return Optional.ofNullable(serviceStartTimestamp);
    }

    public Optional<Instant> getTerminalTimestamp() {
        return Optional.ofNullable(terminalTimestamp);
    }

    public Optional<String> getAssignedResourceId() {
        return Optional.ofNullable(assignedResourceId);
    }

    public int getFairnessDebt() {
        return fairnessDebt;
    }

    /**
     * Computes elapsed waiting duration relative to {@code referenceTime} while waiting,
     * or between arrival and assignment/terminal time once no longer waiting.
     */
    public Duration getWaitingDuration(Instant referenceTime) {
        if (arrivalTimestamp == null) {
            return Duration.ZERO;
        }
        Instant end = switch (status) {
            case WAITING -> Objects.requireNonNull(referenceTime, "referenceTime must not be null");
            case ASSIGNED, SERVING, COMPLETED ->
                    assignedTimestamp != null ? assignedTimestamp : referenceTime;
            case CANCELLED, EXPIRED ->
                    assignedTimestamp != null
                            ? assignedTimestamp
                            : (terminalTimestamp != null ? terminalTimestamp : referenceTime);
        };
        Duration duration = Duration.between(arrivalTimestamp, end);
        return duration.isNegative() ? Duration.ZERO : duration;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof QueueRequest that)) return false;
        return Objects.equals(requestId, that.requestId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(requestId);
    }

    @Override
    public String toString() {
        return "QueueRequest{"
                + "id='" + requestId + '\''
                + ", category='" + serviceCategory + '\''
                + ", status=" + status
                + ", urgency=" + normalizedUrgency
                + ", debt=" + fairnessDebt
                + ", resource='" + assignedResourceId + '\''
                + '}';
    }
}
