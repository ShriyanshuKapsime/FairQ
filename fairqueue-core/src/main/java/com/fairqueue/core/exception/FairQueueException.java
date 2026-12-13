package com.fairqueue.core.exception;

/**
 * Base runtime exception for all FairQueue domain, configuration, and engine errors.
 */
public class FairQueueException extends RuntimeException {

    public FairQueueException(String message) {
        super(message);
    }

    public FairQueueException(String message, Throwable cause) {
        super(message, cause);
    }
}
