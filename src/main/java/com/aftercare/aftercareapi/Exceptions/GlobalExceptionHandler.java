package com.aftercare.aftercareapi.Exceptions;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatusCode;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Translates exceptions to {@link ApiError}. Messages never contain request values or PHI. The last handler is a
 * catch-all (PRIV-A-48): an unexpected exception is logged once as class names, route pattern and a reference (never
 * its message or stack, which can hold names, e-mails, NAM digits or link codes) and answered with a 500
 * {@code INTERNAL_ERROR} carrying {@code details.reference}.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private static ResponseEntity<ApiError> body(HttpStatus status, String error, String message, Map<String, String> fieldErrors) {
        return ResponseEntity.status(status).body(new ApiError(status.value(), error, message, fieldErrors));
    }

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiError> handleApiException(ApiException ex) {
        return ResponseEntity.status(ex.getStatus()).body(new ApiError(ex.getStatus().value(), ex.getError(), ex.getMessage(),
                ex.getFieldErrors(), ex.getDetails()));
    }

    // Only field names and constraint messages are returned, never the rejected values.
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidationException(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(error.getField(), error.getDefaultMessage());
        }
        return body(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Validation failed", errors);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleNotReadable(HttpMessageNotReadableException ex) {
        return body(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Malformed request body", Map.of());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return body(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Validation failed", Map.of(ex.getName(), "invalid value"));
    }

    // Generic body on purpose: constraint and SQL details must not leak to clients.
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handleDataIntegrityViolation(DataIntegrityViolationException ex) {
        return body(HttpStatus.CONFLICT, "CONFLICT", "Request conflicts with existing data", Map.of());
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<ApiError> handleOptimisticLock(ObjectOptimisticLockingFailureException ex) {
        return body(HttpStatus.CONFLICT, "CONFLICT", "The record was modified concurrently; retry", Map.of());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiError> handleTooLarge(MaxUploadSizeExceededException ex) {
        ApiException e = ApiException.tooLarge();
        return body(e.getStatus(), e.getError(), e.getMessage(), Map.of());
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ApiError> handleMissingPart(MissingServletRequestPartException ex) {
        return body(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Validation failed", Map.of(ex.getRequestPartName(), "required"));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiError> handleMissingParameter(MissingServletRequestParameterException ex) {
        return body(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Validation failed", Map.of(ex.getParameterName(), "required"));
    }

    /**
     * Catch-all. Framework errors that carry their own status (unknown path, wrong method, unsupported media type) keep
     * it and are not logged above DEBUG; access errors go to Spring Security; client aborts are ignored.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception ex, HttpServletRequest req, HttpServletResponse res) throws Exception {
        if (ex instanceof AccessDeniedException ade) {
            throw ade;
        }
        if (ex instanceof AuthenticationException ae) {
            throw ae;
        }
        if (ex instanceof ErrorResponse er && !er.getStatusCode().is5xxServerError()) {
            log.debug("Request failed {}", ex.getClass().getName());
            return frameworkError(er);
        }
        if (UnhandledErrors.isClientAbort(ex)) {
            log.debug("Client aborted {}", ex.getClass().getName());
            return null;
        }
        Object pattern = req.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        String route = pattern instanceof String p ? p : UnhandledErrors.safePath(req.getRequestURI());
        String ref = UnhandledErrors.logUnhandled(log, ex, req.getMethod(), route);
        if (res.isCommitted()) {
            return null;
        }
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(UnhandledErrors.body(ref));
    }

    private static ResponseEntity<ApiError> frameworkError(ErrorResponse er) {
        HttpStatusCode code = er.getStatusCode();
        int status = code.value();
        String error;
        String message;
        switch (status) {
            case 404 -> { error = "NOT_FOUND"; message = "Not found"; }
            case 405 -> { error = "METHOD_NOT_ALLOWED"; message = "Method not allowed"; }
            case 406 -> { error = "NOT_ACCEPTABLE"; message = "Not acceptable"; }
            case 415 -> { error = "UNSUPPORTED_MEDIA_TYPE"; message = "Unsupported media type"; }
            default -> { error = "ERROR"; message = "Request failed"; }
        }
        HttpHeaders headers = new HttpHeaders();
        headers.putAll(er.getHeaders());
        headers.setContentType(MediaType.APPLICATION_JSON);
        return ResponseEntity.status(code).headers(headers).body(new ApiError(status, error, message, Map.of()));
    }
}
