package com.fairqueue.simulation.persistence;

import com.fairqueue.core.ahp.WeightProfile;

import java.util.Objects;

/**
 * Distinguishes the provenance of stored weight profiles.
 */
public enum WeightProfileOrigin {
    BUILTIN_PRESET,
    AHP_GENERATED,
    USER_CUSTOM
}
