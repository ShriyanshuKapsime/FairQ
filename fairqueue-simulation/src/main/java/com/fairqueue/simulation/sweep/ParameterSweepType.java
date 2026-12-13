package com.fairqueue.simulation.sweep;

/**
 * Supported experimental parameter-sweep topologies.
 */
public enum ParameterSweepType {
    WEIGHT_SINGLE_VARIABLE("AHP Weight Sensitivity (Single-Variable)"),
    WEIGHT_GRID("AHP Weight Grid (wU + wA + wF = 1)"),
    ARRIVAL_LOAD("Arrival-Load Multiplier Sweep"),
    RESOURCE_CAPACITY("Resource-Capacity Scaling Sweep"),
    SERVICE_DURATION("Service-Duration Multiplier Sweep"),
    COMBINED("Combined Multi-Dimensional Sweep");

    private final String displayName;

    ParameterSweepType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    @Override
    public String toString() {
        return displayName;
    }
}
