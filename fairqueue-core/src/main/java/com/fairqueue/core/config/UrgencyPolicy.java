package com.fairqueue.core.config;

import com.fairqueue.core.exception.InvalidProfileException;
import com.fairqueue.core.exception.InvalidRequestException;
import com.fairqueue.core.model.QueueRequest;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Domain-independent configurable urgency normalization policy.
 *
 * <p>Maps configured category/level names to normalized urgency values in {@code [0.0, 1.0]},
 * or validates directly supplied normalized request urgencies when fallback is enabled.
 */
public final class UrgencyPolicy {

    public enum ResolutionMode {
        /**
         * Uses a configured category mapping when present, otherwise accepts the request's
         * already-normalized urgency value.
         */
        MAPPED_WITH_DIRECT_FALLBACK,

        /**
         * Requires every request's service category (case-insensitive) to exist in the configured map.
         */
        STRICT_MAPPED_ONLY
    }

    private final Map<String, Double> categoryUrgencyMap;
    private final ResolutionMode resolutionMode;

    public UrgencyPolicy(Map<String, Double> categoryUrgencyMap, ResolutionMode resolutionMode) {
        Objects.requireNonNull(categoryUrgencyMap, "categoryUrgencyMap must not be null");
        this.resolutionMode = Objects.requireNonNull(resolutionMode, "resolutionMode must not be null");

        Map<String, Double> normalized = new LinkedHashMap<>();
        for (Map.Entry<String, Double> entry : categoryUrgencyMap.entrySet()) {
            String key = entry.getKey();
            Double value = entry.getValue();
            if (key == null || key.isBlank()) {
                throw new InvalidProfileException("Urgency category key must not be null or blank");
            }
            if (value == null) {
                throw new InvalidProfileException("Urgency mapping value for '" + key + "' must not be null");
            }
            validateNormalizedProfileValue(value, key);
            normalized.put(normalizeKey(key), value);
        }
        if (resolutionMode == ResolutionMode.STRICT_MAPPED_ONLY && normalized.isEmpty()) {
            throw new InvalidProfileException(
                    "STRICT_MAPPED_ONLY urgency policy requires at least one mapped category");
        }
        this.categoryUrgencyMap = Collections.unmodifiableMap(normalized);
    }

    /**
     * Default passthrough policy accepting validated normalized urgencies from requests.
     */
    public static UrgencyPolicy directNormalized() {
        return new UrgencyPolicy(Map.of(), ResolutionMode.MAPPED_WITH_DIRECT_FALLBACK);
    }

    /**
     * Resolves the normalized urgency {@code U(i) in [0.0, 1.0]} for {@code request}.
     */
    public double resolveUrgency(QueueRequest request) {
        Objects.requireNonNull(request, "request must not be null");
        String key = normalizeKey(request.getServiceCategory());
        Double mapped = categoryUrgencyMap.get(key);
        if (mapped != null) {
            return mapped;
        }
        if (resolutionMode == ResolutionMode.STRICT_MAPPED_ONLY) {
            throw new InvalidRequestException(
                    "Service category '" + request.getServiceCategory()
                            + "' is not mapped in strict UrgencyPolicy");
        }
        return validateNormalizedRequestValue(request.getNormalizedUrgency());
    }

    /**
     * Looks up a configured normalized urgency for a named category/tier.
     */
    public double normalizeCategory(String categoryOrLevel) {
        if (categoryOrLevel == null || categoryOrLevel.isBlank()) {
            throw new InvalidRequestException("Urgency category/level must not be null or blank");
        }
        Double mapped = categoryUrgencyMap.get(normalizeKey(categoryOrLevel));
        if (mapped == null) {
            throw new InvalidRequestException("Unconfigured urgency category/level: '" + categoryOrLevel + "'");
        }
        return mapped;
    }

    /**
     * Linearly normalizes a raw numeric urgency value within {@code [minValue, maxValue]} to {@code [0.0, 1.0]}.
     */
    public static double normalizeRawValue(double rawValue, double minValue, double maxValue) {
        if (Double.isNaN(rawValue) || Double.isInfinite(rawValue)
                || Double.isNaN(minValue) || Double.isInfinite(minValue)
                || Double.isNaN(maxValue) || Double.isInfinite(maxValue)) {
            throw new InvalidRequestException("Urgency normalization inputs must be finite");
        }
        if (maxValue <= minValue) {
            throw new InvalidProfileException(
                    "Urgency maxValue (" + maxValue + ") must be greater than minValue (" + minValue + ")");
        }
        if (rawValue < minValue || rawValue > maxValue) {
            throw new InvalidRequestException(
                    "Raw urgency " + rawValue + " is outside configured range [" + minValue + ", " + maxValue + "]");
        }
        return (rawValue - minValue) / (maxValue - minValue);
    }

    public static double validateNormalizedRequestValue(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value) || value < 0.0 || value > 1.0) {
            throw new InvalidRequestException(
                    "Normalized urgency must be finite and within [0.0, 1.0], got: " + value);
        }
        return value;
    }

    private static void validateNormalizedProfileValue(double value, String key) {
        if (Double.isNaN(value) || Double.isInfinite(value) || value < 0.0 || value > 1.0) {
            throw new InvalidProfileException(
                    "Configured urgency for '" + key + "' must be within [0.0, 1.0], got: " + value);
        }
    }

    private static String normalizeKey(String key) {
        return key.trim().toUpperCase(Locale.ROOT);
    }

    public Map<String, Double> getCategoryUrgencyMap() {
        return categoryUrgencyMap;
    }

    public ResolutionMode getResolutionMode() {
        return resolutionMode;
    }
}
