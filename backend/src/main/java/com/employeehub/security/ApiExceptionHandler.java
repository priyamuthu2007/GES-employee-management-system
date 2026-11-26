package com.employeehub.security;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.beans.factory.annotation.Value;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;

@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);
    private final boolean exposeStatusReasons;

    public ApiExceptionHandler(@Value("${app.errors.expose-status-reasons:true}") boolean exposeStatusReasons) {
        this.exposeStatusReasons = exposeStatusReasons;
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handleIntegrityViolation() {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError("A record with the supplied unique value already exists."));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException exception) {
        String message = exception.getBindingResult().getFieldErrors().stream().findFirst()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .orElse("Request validation failed.");
        return ResponseEntity.badRequest().body(new ApiError(message));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiError> handleStatus(ResponseStatusException exception) {
        String message = exposeStatusReasons ? exception.getReason() : publicMessage(exception.getStatusCode());
        return ResponseEntity.status(exception.getStatusCode()).body(new ApiError(message));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception exception) {
        log.error("Unhandled API exception type: {}", exception.getClass().getName());
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ApiError("An unexpected error occurred. Please try again."));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> handleAccessDenied() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(new ApiError("You are not allowed to perform this action."));
    }

    private String publicMessage(org.springframework.http.HttpStatusCode status) {
        return switch (status.value()) {
            case 400 -> "The request is invalid. Check the submitted values.";
            case 401 -> "Authentication is required or the supplied credentials are invalid.";
            case 403 -> "You are not allowed to perform this action.";
            case 404 -> "The requested resource was not found.";
            case 409 -> "The request conflicts with existing data.";
            default -> status.is4xxClientError()
                    ? "The request could not be completed."
                    : "An unexpected error occurred. Please try again.";
        };
    }

    public record ApiError(String message) {}
}
