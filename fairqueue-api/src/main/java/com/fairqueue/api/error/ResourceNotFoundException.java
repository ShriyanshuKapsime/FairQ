package com.fairqueue.api.error;

/**
 * Raised when a requested FairQueue resource, request, domain, profile, scenario,
 * experiment, sweep, or background job ID does not exist.
 */
public final class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
