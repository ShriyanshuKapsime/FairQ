package com.fairqueue.simulation.persistence;

import com.fairqueue.core.ahp.WeightProfile;

import java.util.Objects;

/**
 * Pairs a {@link WeightProfile} with its explicit {@link WeightProfileOrigin} metadata.
 */
public record StoredWeightProfile(
        WeightProfile profile,
        WeightProfileOrigin origin) {

    public StoredWeightProfile {
        Objects.requireNonNull(profile, "profile must not be null");
        Objects.requireNonNull(origin, "origin must not be null");
    }
}
