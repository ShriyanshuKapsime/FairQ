package com.fairqueue.core.exception;

/**
 * Thrown when a submitted or referenced queue request fails validation or lookup.
 */
public class InvalidRequestException extends FairQueueException {

    public InvalidRequestException(String message) {
        super(message);
    }
}
