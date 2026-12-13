package com.fairqueue.api.error;

import com.fairqueue.core.exception.FairQueueException;
import com.fairqueue.core.exception.InvalidProfileException;
import com.fairqueue.core.exception.InvalidRequestException;
import com.fairqueue.core.exception.InvalidStateTransitionException;
import com.fairqueue.core.exception.ResourceUnavailableException;
import com.fairqueue.simulation.sweep.InvalidSweepConfigurationException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;

/**
 * Maps core, simulation, validation, and API exceptions to clean HTTP status codes
 * without leaking internal stack traces.
 */
@RestControllerAdvice
public final class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiError> handleNotFound(ResourceNotFoundException ex, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "NOT_FOUND", ex.getMessage(), request, List.of());
    }

    @ExceptionHandler(InvalidStateTransitionException.class)
    public ResponseEntity<ApiError> handleStateTransition(
            InvalidStateTransitionException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "INVALID_STATE_TRANSITION", ex.getMessage(), request, List.of());
    }

    @ExceptionHandler(ResourceUnavailableException.class)
    public ResponseEntity<ApiError> handleResourceUnavailable(
            ResourceUnavailableException ex, HttpServletRequest request) {
        String msg = ex.getMessage();
        if (msg != null && msg.startsWith("Unknown resource ID")) {
            return build(HttpStatus.NOT_FOUND, "NOT_FOUND", msg, request, List.of());
        }
        return build(HttpStatus.CONFLICT, "RESOURCE_UNAVAILABLE", msg, request, List.of());
    }

    @ExceptionHandler(InvalidRequestException.class)
    public ResponseEntity<ApiError> handleInvalidRequest(InvalidRequestException ex, HttpServletRequest request) {
        String msg = ex.getMessage();
        if (msg != null && (msg.startsWith("Unknown request ID") || msg.startsWith("Unknown resource ID"))) {
            return build(HttpStatus.NOT_FOUND, "NOT_FOUND", msg, request, List.of());
        }
        if (msg != null && msg.startsWith("Duplicate ")) {
            return build(HttpStatus.CONFLICT, "DUPLICATE_ID", msg, request, List.of());
        }
        return build(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", msg, request, List.of());
    }

    @ExceptionHandler(InvalidProfileException.class)
    public ResponseEntity<ApiError> handleInvalidProfile(InvalidProfileException ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, "INVALID_PROFILE", ex.getMessage(), request, List.of());
    }

    @ExceptionHandler(InvalidSweepConfigurationException.class)
    public ResponseEntity<ApiError> handleInvalidSweep(
            InvalidSweepConfigurationException ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, "INVALID_SWEEP_CONFIG", ex.getMessage(), request, List.of());
    }

    @ExceptionHandler(FairQueueException.class)
    public ResponseEntity<ApiError> handleGenericFairQueue(FairQueueException ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, "FAIRQUEUE_ERROR", ex.getMessage(), request, List.of());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiError> handleIllegalArgument(IllegalArgumentException ex, HttpServletRequest request) {
        String msg = ex.getMessage() == null ? "Invalid argument" : ex.getMessage();
        HttpStatus status = msg.contains("cannot be renamed") || msg.contains("cannot be deleted")
                ? HttpStatus.CONFLICT
                : HttpStatus.BAD_REQUEST;
        return build(status, "BAD_REQUEST", msg, request, List.of());
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ApiError> handleIllegalState(IllegalStateException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "ILLEGAL_STATE", ex.getMessage(), request, List.of());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleBeanValidation(
            MethodArgumentNotValidException ex, HttpServletRequest request) {
        List<String> details = ex.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .toList();
        String msg = details.isEmpty() ? "Request validation failed" : String.join("; ", details);
        return build(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", msg, request, details);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleUnreadableBody(
            HttpMessageNotReadableException ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, "MALFORMED_JSON", "Malformed JSON request payload.", request, List.of());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception ex, HttpServletRequest request) {
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                "An unexpected server error occurred.", request, List.of());
    }

    private static ResponseEntity<ApiError> build(
            HttpStatus status, String code, String message, HttpServletRequest request, List<String> details) {
        return ResponseEntity.status(status)
                .body(ApiError.of(status.value(), code, message, request.getRequestURI(), details));
    }
}
