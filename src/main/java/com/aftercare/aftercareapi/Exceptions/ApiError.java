package com.aftercare.aftercareapi.Exceptions;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.Map;

/**
 * Uniform error body for every 4xx the API sends and for 500 (INTERNAL_ERROR with details.reference). {@code fieldErrors} is never null. {@code details}
 * is an optional object (candidates, attemptsLeft, retryAfterSeconds, reason) serialised only when present, so every
 * body without it is byte-for-byte what it was.
 */
public record ApiError(int status, String error, String message, Map<String, String> fieldErrors,
                       @JsonInclude(JsonInclude.Include.NON_NULL) Map<String, Object> details) {

    public ApiError(int status, String error, String message, Map<String, String> fieldErrors) {
        this(status, error, message, fieldErrors, null);
    }
}
