package com.fairqueue.core.integration;

import java.util.Objects;

/**
 * Result of a deterministic domain urgency calculation, pairing the normalized {@code [0.0, 1.0]}
 * score with a clear human-readable explanation of how the domain rule produced it.
 */
public final class DomainUrgencyResult {

    private final double normalizedUrgency;
    private final String urgencyCategory;
    private final String explanation;

    public DomainUrgencyResult(double normalizedUrgency, String urgencyCategory, String explanation) {
        if (Double.isNaN(normalizedUrgency) || Double.isInfinite(normalizedUrgency)
                || normalizedUrgency < 0.0 || normalizedUrgency > 1.0) {
            throw new IllegalArgumentException(
                    "Normalized urgency must be finite and within [0.0, 1.0], got: " + normalizedUrgency);
        }
        if (urgencyCategory == null || urgencyCategory.isBlank()) {
            throw new IllegalArgumentException("urgencyCategory must not be null or blank");
        }
        this.normalizedUrgency = normalizedUrgency;
        this.urgencyCategory = urgencyCategory.trim();
        this.explanation = Objects.requireNonNull(explanation, "explanation must not be null");
    }

    public double getNormalizedUrgency() {
        return normalizedUrgency;
    }

    public String getUrgencyCategory() {
        return urgencyCategory;
    }

    public String getExplanation() {
        return explanation;
    }
}
