package com.fairqueue.core.integration;

import com.fairqueue.core.config.UrgencyPolicy;
import com.fairqueue.core.model.QueueRequest;

import java.util.Objects;

/**
 * Reusable base implementation of {@link DomainAdapter} for {@link DomainRequestSpec} inputs.
 *
 * <p>Subclasses supply domain identity and urgency mappings without duplicating request conversion
 * or introducing scheduling logic.
 */
public abstract class AbstractDomainAdapter implements DomainAdapter<DomainRequestSpec> {

    private final String domainId;
    private final String domainName;
    private final UrgencyPolicy urgencyPolicy;
    private final String ruleContextDescription;

    protected AbstractDomainAdapter(
            String domainId,
            String domainName,
            UrgencyPolicy urgencyPolicy,
            String ruleContextDescription) {
        this.domainId = Objects.requireNonNull(domainId, "domainId must not be null");
        this.domainName = Objects.requireNonNull(domainName, "domainName must not be null");
        this.urgencyPolicy = Objects.requireNonNull(urgencyPolicy, "urgencyPolicy must not be null");
        this.ruleContextDescription = Objects.requireNonNull(
                ruleContextDescription, "ruleContextDescription must not be null");
    }

    @Override
    public String getDomainId() {
        return domainId;
    }

    @Override
    public String getDomainName() {
        return domainName;
    }

    @Override
    public DomainUrgencyResult evaluateUrgency(DomainRequestSpec input) {
        Objects.requireNonNull(input, "input must not be null");
        double score = urgencyPolicy.normalizeCategory(input.priorityTier());
        String explanation = String.format(
                "%s tier '%s' (%s) mapped deterministically to normalized urgency U=%.2f [%s]",
                domainName,
                input.priorityTier(),
                input.serviceCategory(),
                score,
                ruleContextDescription);
        return new DomainUrgencyResult(score, input.priorityTier(), explanation);
    }

    @Override
    public String determineServiceCategory(DomainRequestSpec input) {
        Objects.requireNonNull(input, "input must not be null");
        return input.serviceCategory();
    }

    @Override
    public QueueRequest toQueueRequest(String requestId, DomainRequestSpec input) {
        DomainUrgencyResult urgency = evaluateUrgency(input);
        return QueueRequest.create(
                requestId,
                determineServiceCategory(input),
                input.requiredCapabilities(),
                urgency.getNormalizedUrgency(),
                input.label()
        );
    }
}
