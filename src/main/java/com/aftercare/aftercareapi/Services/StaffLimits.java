package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Exceptions.ApiError;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * Controller-side use of {@link StaffLimiter} (PRIV-A-05): spends a token and, when refused, builds the 429 with
 * {@code Retry-After} and writes ONE {@code STAFF_LIMIT_REACHED} row per subject, kind and clock hour (own transaction,
 * so call it from a controller outside any transaction). A refusal never writes the row of the call it refused.
 */
@Component
public class StaffLimits {

    public static final String REVEAL_MESSAGE = "Too many health number reveals; try again later";
    public static final String EXPORT_MESSAGE = "Too many patient file exports; try again later";
    public static final String LIST_MESSAGE = "Too many list requests; try again later";

    private final StaffLimiter limiter;
    private final AuditService audit;

    public StaffLimits(StaffLimiter limiter, AuditService audit) {
        this.limiter = limiter;
        this.audit = audit;
    }

    /** Empty when allowed; else the 429 to return. {@code kind} is a {@link StaffLimiter} kind. */
    public Optional<ResponseEntity<ApiError>> charge(Actor actor, String kind, String message) {
        OptionalLong wait = limiter.tryConsume(actor.sub(), kind);
        if (wait.isEmpty()) {
            return Optional.empty();
        }
        if (limiter.firstRefusalThisHour(actor.sub(), kind)) {
            audit.recordAccess(actor, AuditAction.STAFF_LIMIT_REACHED, null, AuditResource.ENDPOINT, null, "kind=" + kind);
        }
        return Optional.of(tooMany(message, wait.getAsLong()));
    }

    public static ResponseEntity<ApiError> tooMany(String message, long retryAfterSeconds) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.RETRY_AFTER, Long.toString(retryAfterSeconds))
                .body(new ApiError(429, "RATE_LIMITED", message, Map.of(), Map.of("retryAfterSeconds", retryAfterSeconds)));
    }
}
