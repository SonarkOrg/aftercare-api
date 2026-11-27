package com.aftercare.aftercareapi.Exceptions;

import org.springframework.http.HttpStatus;

import java.util.Map;

/** Business exception translated to an {@link ApiError} by the GlobalExceptionHandler. Messages must never contain PHI. */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String error;
    private final Map<String, String> fieldErrors;
    private final Map<String, Object> details;

    public ApiException(HttpStatus status, String error, String message) {
        this(status, error, message, Map.of());
    }

    public ApiException(HttpStatus status, String error, String message, Map<String, String> fieldErrors) {
        this(status, error, message, fieldErrors, null);
    }

    public ApiException(HttpStatus status, String error, String message, Map<String, String> fieldErrors,
                        Map<String, Object> details) {
        super(message);
        this.status = status;
        this.error = error;
        this.fieldErrors = fieldErrors == null ? Map.of() : fieldErrors;
        this.details = details;
    }

    public static ApiException notFound(String message) {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", message);
    }

    public static ApiException conflict(String error, String message) {
        return new ApiException(HttpStatus.CONFLICT, error, message);
    }

    /** A guard that fires before any write; {@code details} (candidates, reason, ...) must not contain PHI values. */
    public static ApiException conflict(String error, String message, Map<String, Object> details) {
        return new ApiException(HttpStatus.CONFLICT, error, message, Map.of(), details);
    }

    public static ApiException forbidden(String error, String message) {
        return new ApiException(HttpStatus.FORBIDDEN, error, message);
    }

    public static ApiException tooLarge() {
        return new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "PAYLOAD_TOO_LARGE", "File exceeds 10 MB");
    }

    public static ApiException unsupportedMedia() {
        return new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE", "Only PDF, JPEG and PNG files are accepted");
    }

    public static ApiException rateLimited() {
        return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "Too many messages; try again later");
    }

    /** Wave-2 contract stubs only: the route and its access rule exist, the logic is built by the owning ticket. */
    public static ApiException notImplemented(String ticket) {
        return new ApiException(HttpStatus.NOT_IMPLEMENTED, "NOT_IMPLEMENTED", "Not implemented yet (" + ticket + ")");
    }

    public static ApiException invalidState(String message) {
        return conflict("INVALID_STATE", message);
    }

    public static ApiException validation(String field, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Validation failed", Map.of(field, message));
    }

    public static ApiException validation(Map<String, String> fieldErrors) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Validation failed", fieldErrors);
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getError() {
        return error;
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }

    /** Null when the exception carries no details. */
    public Map<String, Object> getDetails() {
        return details;
    }
}
