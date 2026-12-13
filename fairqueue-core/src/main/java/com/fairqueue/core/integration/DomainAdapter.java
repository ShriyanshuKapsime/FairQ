package com.fairqueue.core.integration;

import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.ServiceResource;

/**
 * Adapter contract translating domain-specific requests and resource definitions into
 * FairQueue's domain-independent core model without implementing scheduling logic.
 *
 * @param <T> domain-specific request input type
 */
public interface DomainAdapter<T> {

    /**
     * Unique domain identifier (e.g. "healthcare", "banking").
     */
    String getDomainId();

    /**
     * Human-readable domain title.
     */
    String getDomainName();

    /**
     * Converts a domain input into a validated {@link QueueRequest}.
     */
    QueueRequest toQueueRequest(String requestId, T input);

    /**
     * Evaluates deterministic normalized urgency and returns both the score and explanation.
     */
    DomainUrgencyResult evaluateUrgency(T input);

    /**
     * Determines the FairQueue service category for {@code input}.
     */
    String determineServiceCategory(T input);

    /**
     * Converts a domain resource specification into a {@link ServiceResource}.
     */
    default ServiceResource toServiceResource(DomainResourceSpec spec) {
        return ServiceResource.create(spec.resourceId(), spec.displayName(), spec.capabilities());
    }
}
