package com.fairqueue.simulation;

import com.fairqueue.core.integration.DomainProfile;
import com.fairqueue.core.integration.DomainRequestSpec;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Validates {@link CustomScenario} definitions before execution or persistence.
 */
public final class ScenarioValidator {

    public ScenarioValidationResult validate(CustomScenario scenario, DomainProfile domainProfile) {
        Objects.requireNonNull(scenario, "scenario must not be null");
        Objects.requireNonNull(domainProfile, "domainProfile must not be null");

        List<String> errors = new ArrayList<>();
        if (scenario.scenarioId() == null || scenario.scenarioId().isBlank()) {
            errors.add("Scenario ID must not be blank.");
        }
        if (scenario.name() == null || scenario.name().isBlank()) {
            errors.add("Scenario name must not be blank.");
        }
        if (scenario.resources().isEmpty()) {
            errors.add("Scenario must define at least one resource.");
        }
        if (scenario.requests().isEmpty()) {
            errors.add("Scenario must define at least one request.");
        }

        Set<String> seenResourceIds = new HashSet<>();
        List<ScenarioResourceEntry> availableResources = new ArrayList<>();
        for (int i = 0; i < scenario.resources().size(); i++) {
            ScenarioResourceEntry res = scenario.resources().get(i);
            String prefix = "Resource #" + (i + 1) + " (" + res.resourceId() + "): ";
            if (res.resourceId().isBlank()) {
                errors.add("Resource #" + (i + 1) + " is missing a resource ID.");
            } else if (!seenResourceIds.add(res.resourceId())) {
                errors.add("Duplicate resource ID: '" + res.resourceId() + "'.");
            }
            if (res.displayName().isBlank()) {
                errors.add(prefix + "display name must not be blank.");
            }
            if (res.capabilities().isEmpty()) {
                errors.add(prefix + "must declare at least one capability.");
            } else if (res.available()) {
                availableResources.add(res);
            }
        }

        if (!scenario.resources().isEmpty() && availableResources.isEmpty()) {
            errors.add("At least one configured resource must be marked available.");
        }

        Set<String> seenRequestIds = new HashSet<>();
        for (int i = 0; i < scenario.requests().size(); i++) {
            ScenarioRequestEntry req = scenario.requests().get(i);
            String prefix = "Request #" + (i + 1) + " (" + req.requestId() + "): ";
            if (req.requestId().isBlank()) {
                errors.add("Request #" + (i + 1) + " is missing a request ID.");
            } else if (!seenRequestIds.add(req.requestId())) {
                errors.add("Duplicate request ID: '" + req.requestId() + "'.");
            }
            if (req.label().isBlank()) {
                errors.add(prefix + "label must not be blank.");
            }
            if (req.serviceCategory().isBlank()) {
                errors.add(prefix + "service category is required.");
            }
            if (req.priorityTier().isBlank()) {
                errors.add(prefix + "domain urgency/priority tier is required.");
            }
            if (req.arrivalOffsetSeconds() < 0) {
                errors.add(prefix + "arrival offset must be >= 0 seconds (got " + req.arrivalOffsetSeconds() + ").");
            }
            if (req.serviceDurationSeconds() <= 0) {
                errors.add(prefix + "service duration must be > 0 seconds (got " + req.serviceDurationSeconds() + ").");
            }
            if (req.requiredCapabilities().isEmpty()) {
                errors.add(prefix + "must specify at least one required capability.");
            }

            // Validate domain-specific urgency calculation via the domain's DomainAdapter.
            if (!req.requestId().isBlank()
                    && !req.label().isBlank()
                    && !req.serviceCategory().isBlank()
                    && !req.priorityTier().isBlank()
                    && req.arrivalOffsetSeconds() >= 0
                    && req.serviceDurationSeconds() > 0) {
                try {
                    DomainRequestSpec spec = new DomainRequestSpec(
                            req.requestId(),
                            req.label(),
                            req.serviceCategory(),
                            req.priorityTier(),
                            req.requiredCapabilities(),
                            req.arrivalOffsetSeconds(),
                            req.serviceDurationSeconds());
                    domainProfile.getAdapter().evaluateUrgency(spec);
                } catch (RuntimeException ex) {
                    errors.add(prefix + "domain urgency validation failed — " + ex.getMessage());
                }
            }

            // Ensure at least one available resource supports all required capabilities.
            if (!req.requiredCapabilities().isEmpty() && !availableResources.isEmpty()) {
                boolean anyAvailableMatch = availableResources.stream()
                        .anyMatch(res -> res.capabilities().containsAll(req.requiredCapabilities()));
                if (!anyAvailableMatch) {
                    boolean anyOfflineMatch = scenario.resources().stream()
                            .filter(r -> !r.available())
                            .anyMatch(res -> res.capabilities().containsAll(req.requiredCapabilities()));
                    if (anyOfflineMatch) {
                        errors.add(prefix + "all matching resources for " + req.requiredCapabilities()
                                + " are currently unavailable/offline.");
                    } else {
                        errors.add(prefix + "no configured resource supports required capabilities "
                                + req.requiredCapabilities() + ".");
                    }
                }
            }
        }

        return errors.isEmpty() ? ScenarioValidationResult.ok() : ScenarioValidationResult.invalid(errors);
    }
}
