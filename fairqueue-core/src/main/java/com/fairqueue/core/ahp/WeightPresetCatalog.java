package com.fairqueue.core.ahp;

import java.time.Instant;
import java.util.List;

/**
 * Catalog of direct normalized weight presets clearly distinguished from AHP-derived profiles.
 *
 * <p>All presets satisfy {@code wU + wA + wF = 1.0} and carry {@code sourceMatrix = empty} so
 * users can contrast preset weights against weights derived through pairwise AHP judgments.
 */
public final class WeightPresetCatalog {

    private WeightPresetCatalog() {
    }

    public static WeightProfile balanced() {
        return WeightProfile.of(
                "preset-balanced",
                "1.0-preset",
                "Preset: Balanced (1/3, 1/3, 1/3)",
                1.0 / 3.0,
                1.0 / 3.0,
                1.0 / 3.0,
                Instant.EPOCH,
                true
        );
    }

    public static WeightProfile urgencyFocused() {
        return WeightProfile.of(
                "preset-urgency-focused",
                "1.0-preset",
                "Preset: Urgency Focused (0.60 / 0.25 / 0.15)",
                0.60,
                0.25,
                0.15,
                Instant.EPOCH,
                true
        );
    }

    public static WeightProfile fairnessFocused() {
        return WeightProfile.of(
                "preset-fairness-focused",
                "1.0-preset",
                "Preset: Fairness Focused (0.20 / 0.30 / 0.50)",
                0.20,
                0.30,
                0.50,
                Instant.EPOCH,
                true
        );
    }

    public static WeightProfile waitingTimeFocused() {
        return WeightProfile.of(
                "preset-waiting-focused",
                "1.0-preset",
                "Preset: Waiting-Time Focused (0.20 / 0.60 / 0.20)",
                0.20,
                0.60,
                0.20,
                Instant.EPOCH,
                true
        );
    }

    public static List<WeightProfile> listPresets() {
        return List.of(
                balanced(),
                urgencyFocused(),
                fairnessFocused(),
                waitingTimeFocused()
        );
    }
}
