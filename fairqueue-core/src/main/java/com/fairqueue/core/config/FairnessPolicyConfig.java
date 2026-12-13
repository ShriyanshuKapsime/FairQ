package com.fairqueue.core.config;

import com.fairqueue.core.exception.InvalidProfileException;

/**
 * Validated configuration for centralized postponement-based fairness debt management.
 */
public final class FairnessPolicyConfig {

    private final int maxDebt;
    private final int incrementStep;
    private final boolean illustrativeDefault;

    public FairnessPolicyConfig(int maxDebt, int incrementStep, boolean illustrativeDefault) {
        if (maxDebt < 1) {
            throw new InvalidProfileException("maxDebt (Dmax) must be >= 1, got: " + maxDebt);
        }
        if (incrementStep < 1) {
            throw new InvalidProfileException("incrementStep must be >= 1, got: " + incrementStep);
        }
        this.maxDebt = maxDebt;
        this.incrementStep = incrementStep;
        this.illustrativeDefault = illustrativeDefault;
    }

    /**
     * Returns an illustrative provisional configuration (Dmax = 10, increment = 1).
     */
    public static FairnessPolicyConfig illustrativeDefault() {
        return new FairnessPolicyConfig(10, 1, true);
    }

    public int getMaxDebt() {
        return maxDebt;
    }

    public int getIncrementStep() {
        return incrementStep;
    }

    public boolean isIllustrativeDefault() {
        return illustrativeDefault;
    }
}
