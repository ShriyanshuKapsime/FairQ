package com.fairqueue.simulation.sweep;

/**
 * Thrown when a parameter sweep configuration violates mathematical or resource-safety bounds.
 */
public class InvalidSweepConfigurationException extends IllegalArgumentException {

    public InvalidSweepConfigurationException(String message) {
        super(message);
    }
}
