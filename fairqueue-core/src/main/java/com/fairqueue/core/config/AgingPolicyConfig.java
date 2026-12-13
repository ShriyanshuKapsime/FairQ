package com.fairqueue.core.config;

import com.fairqueue.core.exception.InvalidProfileException;

import java.time.Duration;

/**
 * Validated configuration for waiting-time aging calculation.
 */
public final class AgingPolicyConfig {

    private final Duration agingSaturationTime;
    private final boolean illustrativeDefault;

    public AgingPolicyConfig(Duration agingSaturationTime, boolean illustrativeDefault) {
        if (agingSaturationTime == null || agingSaturationTime.isZero() || agingSaturationTime.isNegative()) {
            throw new InvalidProfileException(
                    "agingSaturationTime must be strictly positive, got: " + agingSaturationTime);
        }
        this.agingSaturationTime = agingSaturationTime;
        this.illustrativeDefault = illustrativeDefault;
    }

    /**
     * Returns an illustrative 10-minute saturation configuration until calibrated experimentally.
     */
    public static AgingPolicyConfig illustrativeDefault() {
        return new AgingPolicyConfig(Duration.ofMinutes(10), true);
    }

    public Duration getAgingSaturationTime() {
        return agingSaturationTime;
    }

    public boolean isIllustrativeDefault() {
        return illustrativeDefault;
    }
}
