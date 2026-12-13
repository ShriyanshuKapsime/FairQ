package com.fairqueue.demo.state;

import com.fairqueue.core.algorithm.SchedulingPolicy;
import com.fairqueue.core.config.ResourceSelectionPolicy;

import java.util.Arrays;
import java.util.Optional;

/**
 * Presentation-layer compatibility catalog delegating to
 * {@link com.fairqueue.app.service.PolicyCatalog}.
 */
public final class PolicyCatalog {

    private PolicyCatalog() {
    }

    public enum SchedulingPolicyOption {
        FAIRQUEUE_AFAS(com.fairqueue.app.service.PolicyCatalog.SchedulingPolicyOption.FAIRQUEUE_AFAS),
        FCFS(com.fairqueue.app.service.PolicyCatalog.SchedulingPolicyOption.FCFS),
        STATIC_PRIORITY(com.fairqueue.app.service.PolicyCatalog.SchedulingPolicyOption.STATIC_PRIORITY),
        AGING_ONLY(com.fairqueue.app.service.PolicyCatalog.SchedulingPolicyOption.AGING_ONLY),
        AGING_DEBT(com.fairqueue.app.service.PolicyCatalog.SchedulingPolicyOption.AGING_DEBT);

        private final com.fairqueue.app.service.PolicyCatalog.SchedulingPolicyOption canonical;

        SchedulingPolicyOption(com.fairqueue.app.service.PolicyCatalog.SchedulingPolicyOption canonical) {
            this.canonical = canonical;
        }

        public String getDisplayName() {
            return canonical.getDisplayName();
        }

        public SchedulingPolicy createPolicy() {
            return canonical.createPolicy();
        }

        public com.fairqueue.app.service.PolicyCatalog.SchedulingPolicyOption toCanonical() {
            return canonical;
        }

        public static Optional<SchedulingPolicyOption> fromPolicyName(String policyName) {
            if (policyName == null || policyName.isBlank()) {
                return Optional.empty();
            }
            return Arrays.stream(values())
                    .filter(option -> option.createPolicy().getName().equals(policyName)
                            || option.name().equalsIgnoreCase(policyName))
                    .findFirst();
        }

        @Override
        public String toString() {
            return canonical.getDisplayName();
        }
    }

    public enum ResourcePolicyOption {
        CAPABILITY_SPECIFICITY(com.fairqueue.app.service.PolicyCatalog.ResourcePolicyOption.CAPABILITY_SPECIFICITY),
        LEAST_UTILIZED(com.fairqueue.app.service.PolicyCatalog.ResourcePolicyOption.LEAST_UTILIZED),
        FIRST_AVAILABLE(com.fairqueue.app.service.PolicyCatalog.ResourcePolicyOption.FIRST_AVAILABLE);

        private final com.fairqueue.app.service.PolicyCatalog.ResourcePolicyOption canonical;

        ResourcePolicyOption(com.fairqueue.app.service.PolicyCatalog.ResourcePolicyOption canonical) {
            this.canonical = canonical;
        }

        public String getDisplayName() {
            return canonical.getDisplayName();
        }

        public ResourceSelectionPolicy createPolicy() {
            return canonical.createPolicy();
        }

        public com.fairqueue.app.service.PolicyCatalog.ResourcePolicyOption toCanonical() {
            return canonical;
        }

        public static Optional<ResourcePolicyOption> fromPolicyName(String policyName) {
            if (policyName == null || policyName.isBlank()) {
                return Optional.empty();
            }
            return Arrays.stream(values())
                    .filter(option -> option.createPolicy().getName().equals(policyName)
                            || option.name().equalsIgnoreCase(policyName))
                    .findFirst();
        }

        @Override
        public String toString() {
            return canonical.getDisplayName();
        }
    }
}
