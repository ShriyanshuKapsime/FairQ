package com.fairqueue.core.exception;

/**
 * Thrown when a queue profile or scheduling policy configuration is invalid.
 */
public class InvalidProfileException extends FairQueueException {

    public InvalidProfileException(String message) {
        super(message);
    }
}
