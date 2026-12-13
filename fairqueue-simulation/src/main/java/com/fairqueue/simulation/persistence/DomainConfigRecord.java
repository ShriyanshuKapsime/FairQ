package com.fairqueue.simulation.persistence;

import java.util.Objects;

/**
 * Persistent domain-level configuration settings (aging, fairness debt, default policies,
 * and weight profile reference) stored independently of compiled artifacts.
 */
public record DomainConfigRecord(
        String domainId,
        long agingSaturationSeconds,
        int maxDebt,
        int debtIncrementStep,
        String defaultSchedulingPolicyId,
        String defaultResourcePolicyId,
        String weightProfileId) {

    public DomainConfigRecord {
        if (domainId == null || domainId.isBlank()) {
            throw new IllegalArgumentException("domainId must not be null or blank");
        }
        if (agingSaturationSeconds <= 0) {
            throw new IllegalArgumentException("agingSaturationSeconds must be > 0");
        }
        if (maxDebt < 1) {
            throw new IllegalArgumentException("maxDebt must be >= 1");
        }
        if (debtIncrementStep < 1) {
            throw new IllegalArgumentException("debtIncrementStep must be >= 1");
        }
        Objects.requireNonNull(defaultSchedulingPolicyId, "defaultSchedulingPolicyId must not be null");
        Objects.requireNonNull(defaultResourcePolicyId, "defaultResourcePolicyId must not be null");
        Objects.requireNonNull(weightProfileId, "weightProfileId must not be null");
    }
}
