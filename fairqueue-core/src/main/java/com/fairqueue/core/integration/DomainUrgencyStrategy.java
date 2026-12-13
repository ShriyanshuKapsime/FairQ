package com.fairqueue.core.integration;

/**
 * Functional strategy interface translating a domain-specific input into a normalized
 * urgency score in {@code [0.0, 1.0]} with an explanation.
 *
 * @param <T> domain request input type
 */
@FunctionalInterface
public interface DomainUrgencyStrategy<T> {

    /**
     * Computes deterministic normalized urgency for {@code input}.
     */
    DomainUrgencyResult evaluateUrgency(T input);
}
