package com.fairqueue.simulation.sweep;

import java.util.concurrent.CancellationException;

/**
 * Thrown when a multi-combination parameter sweep is cancelled cooperatively, preserving
 * any complete combinations finished prior to cancellation.
 */
public final class SweepCancelledException extends CancellationException {

    private final transient ParameterSweepReport partialReport;

    public SweepCancelledException(String message, ParameterSweepReport partialReport) {
        super(message);
        this.partialReport = partialReport;
    }

    public ParameterSweepReport getPartialReport() {
        return partialReport;
    }
}
