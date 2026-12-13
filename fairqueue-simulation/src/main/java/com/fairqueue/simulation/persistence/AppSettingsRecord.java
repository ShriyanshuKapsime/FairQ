package com.fairqueue.simulation.persistence;

/**
 * Persistent application preferences stored in {@code data/settings/}.
 */
public record AppSettingsRecord(
        String activeDomainId,
        String activeWeightProfileId,
        long defaultAgingSaturationSeconds,
        int defaultMaxDebt) {

    public static AppSettingsRecord defaults() {
        return new AppSettingsRecord("healthcare", "preset-balanced", 600L, 10);
    }
}
