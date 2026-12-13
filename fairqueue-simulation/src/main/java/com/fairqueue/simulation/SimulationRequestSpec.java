package com.fairqueue.simulation;

import com.fairqueue.core.integration.DomainAdapter;
import com.fairqueue.core.integration.DomainRequestSpec;
import com.fairqueue.core.model.QueueRequest;

import java.util.Objects;
import java.util.Set;

/**
 * Immutable workload request specification for deterministic discrete-event simulation.
 */
public record SimulationRequestSpec(
        String requestId,
        String label,
        String serviceCategory,
        Set<String> requiredCapabilities,
        double normalizedUrgency,
        long arrivalOffsetSeconds,
        long serviceDurationSeconds) {

    public SimulationRequestSpec {
        if (requestId == null || requestId.isBlank()) {
            throw new IllegalArgumentException("requestId must not be null or blank");
        }
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("label must not be null or blank");
        }
        if (serviceCategory == null || serviceCategory.isBlank()) {
            throw new IllegalArgumentException("serviceCategory must not be null or blank");
        }
        Objects.requireNonNull(requiredCapabilities, "requiredCapabilities must not be null");
        requiredCapabilities = Set.copyOf(requiredCapabilities);
        if (Double.isNaN(normalizedUrgency) || Double.isInfinite(normalizedUrgency)
                || normalizedUrgency < 0.0 || normalizedUrgency > 1.0) {
            throw new IllegalArgumentException("normalizedUrgency must be in [0.0, 1.0]");
        }
        if (arrivalOffsetSeconds < 0) {
            throw new IllegalArgumentException("arrivalOffsetSeconds must be >= 0");
        }
        if (serviceDurationSeconds <= 0) {
            throw new IllegalArgumentException("serviceDurationSeconds must be > 0");
        }
    }

    public static SimulationRequestSpec fromDomainSpec(
            DomainRequestSpec spec,
            DomainAdapter<DomainRequestSpec> adapter) {
        QueueRequest translated = adapter.toQueueRequest(spec.requestId(), spec);
        return new SimulationRequestSpec(
                translated.getRequestId(),
                translated.getLabel(),
                translated.getServiceCategory(),
                translated.getRequiredCapabilities(),
                translated.getNormalizedUrgency(),
                spec.simulatedArrivalOffsetSeconds(),
                spec.simulatedServiceDurationSeconds()
        );
    }

    public QueueRequest toQueueRequest() {
        return QueueRequest.create(requestId, serviceCategory, requiredCapabilities, normalizedUrgency, label);
    }
}
