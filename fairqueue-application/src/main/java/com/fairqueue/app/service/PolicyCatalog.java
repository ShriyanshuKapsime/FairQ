package com.fairqueue.app.service;

import com.fairqueue.core.algorithm.AgingDebtPolicy;
import com.fairqueue.core.algorithm.AgingOnlyPolicy;
import com.fairqueue.core.algorithm.FairQueuePolicy;
import com.fairqueue.core.algorithm.FcfsPolicy;
import com.fairqueue.core.algorithm.SchedulingPolicy;
import com.fairqueue.core.algorithm.StaticPriorityPolicy;
import com.fairqueue.core.config.CapabilitySpecificityFirstPolicy;
import com.fairqueue.core.config.FirstAvailableResourcePolicy;
import com.fairqueue.core.config.LeastUtilizedCompatiblePolicy;
import com.fairqueue.core.config.ResourceSelectionPolicy;

import java.util.Arrays;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * UI-agnostic catalog of implemented core {@link SchedulingPolicy} and
 * {@link ResourceSelectionPolicy} options.
 */
public final class PolicyCatalog {

    private PolicyCatalog() {
    }

    public enum SchedulingPolicyOption {
        FAIRQUEUE_AFAS("FairQueue AFAS (Urgency + Aging + Fairness Debt)", FairQueuePolicy::new),
        FCFS("FCFS (First Come First Served)", FcfsPolicy::new),
        STATIC_PRIORITY("Static Priority (Urgency Only)", StaticPriorityPolicy::new),
        AGING_ONLY("Aging Only (Urgency + Aging)", AgingOnlyPolicy::new),
        AGING_DEBT("Aging + Fairness Debt", AgingDebtPolicy::new);

        private final String displayName;
        private final Supplier<SchedulingPolicy> factory;

        SchedulingPolicyOption(String displayName, Supplier<SchedulingPolicy> factory) {
            this.displayName = displayName;
            this.factory = factory;
        }

        public String getDisplayName() {
            return displayName;
        }

        public SchedulingPolicy createPolicy() {
            return factory.get();
        }

        public static Optional<SchedulingPolicyOption> fromPolicyName(String policyName) {
            if (policyName == null || policyName.isBlank()) {
                return Optional.empty();
            }
            return Arrays.stream(values())
                    .filter(option -> option.name().equalsIgnoreCase(policyName)
                            || option.createPolicy().getName().equals(policyName))
                    .findFirst();
        }

        @Override
        public String toString() {
            return displayName;
        }
    }

    public enum ResourcePolicyOption {
        CAPABILITY_SPECIFICITY("Capability Specificity First", CapabilitySpecificityFirstPolicy::new),
        LEAST_UTILIZED("Least Utilized Compatible", LeastUtilizedCompatiblePolicy::new),
        FIRST_AVAILABLE("First Available Compatible (Deterministic ID)", FirstAvailableResourcePolicy::new);

        private final String displayName;
        private final Supplier<ResourceSelectionPolicy> factory;

        ResourcePolicyOption(String displayName, Supplier<ResourceSelectionPolicy> factory) {
            this.displayName = displayName;
            this.factory = factory;
        }

        public String getDisplayName() {
            return displayName;
        }

        public ResourceSelectionPolicy createPolicy() {
            return factory.get();
        }

        public static Optional<ResourcePolicyOption> fromPolicyName(String policyName) {
            if (policyName == null || policyName.isBlank()) {
                return Optional.empty();
            }
            return Arrays.stream(values())
                    .filter(option -> option.name().equalsIgnoreCase(policyName)
                            || option.createPolicy().getName().equals(policyName))
                    .findFirst();
        }

        @Override
        public String toString() {
            return displayName;
        }
    }
}
