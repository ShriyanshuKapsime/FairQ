package com.fairqueue.core.exception;

/**
 * Thrown when a requested service resource does not exist or cannot accept an operation.
 */
public class ResourceUnavailableException extends FairQueueException {

    public ResourceUnavailableException(String message) {
        super(message);
    }
}
