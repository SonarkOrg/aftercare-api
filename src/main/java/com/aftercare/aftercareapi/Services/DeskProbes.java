package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Exceptions.ApiError;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Models.Dto.PatientMatchDTO;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.Supplier;

/**
 * Every endpoint that compares a submitted number, or a name and birth date, with the stored files is a search (review
 * p1b): it spends a {@link DeskLimiter} token and its answers are audited like {@code POST /api/patients/search}.
 * Called from controllers, OUTSIDE the service transaction: the audit rows are written after the rollback of a 409, in
 * their own transaction ({@code recordAccessBatch} is REQUIRES_NEW), so they survive it and never hold a second
 * connection while a row lock is held. Never stores or logs a number: a mismatch carries only the keyed probe hash.
 */
@Component
public class DeskProbes {

    public static final String BY_DUPLICATE_GUARD = "DUPLICATE_GUARD";
    public static final String BY_HEALTH_NUMBER_IN_USE = "HEALTH_NUMBER_IN_USE";
    private static final String PROBE_LABEL = "aftercare/audit-probe/v1";

    private final DeskLimiter limiter;
    private final AuditService audit;
    private final PhiCrypto crypto;

    public DeskProbes(DeskLimiter limiter, AuditService audit, PhiCrypto crypto) {
        this.limiter = limiter;
        this.audit = audit;
        this.crypto = crypto;
    }

    /** Spends a token of {@code kind}; a 429 response (with Retry-After) when refused, the first refusal per hour audited. */
    public Optional<ResponseEntity<ApiError>> charge(Actor actor, String kind) {
        OptionalLong wait = limiter.tryConsume(actor.sub(), kind);
        if (wait.isEmpty()) {
            return Optional.empty();
        }
        if (limiter.firstRefusalThisHour(actor.sub(), kind)) {
            audit.recordAccessBatch(actor, AuditAction.SEARCH_LIMIT_REACHED, AuditResource.PATIENT, List.of(), "kind=" + kind, null);
        }
        return Optional.of(tooMany(DeskLimiter.KIND_CARD.equals(kind), wait.getAsLong()));
    }

    /**
     * Runs {@code call}; when it throws 409 POSSIBLE_DUPLICATE or HEALTH_NUMBER_IN_USE, the candidate files it names are
     * audited as {@code PATIENT_SEARCHED} before the exception goes on. When it throws HEALTH_NUMBER_MISMATCH and
     * {@code mismatchPatientId}/{@code normalizedNam} are given, the probed file gets a row with the keyed probe hash.
     */
    public <T> T audited(Actor actor, Long mismatchPatientId, String normalizedNam, Supplier<T> call) {
        try {
            return call.get();
        } catch (ApiException e) {
            onConflict(actor, e, mismatchPatientId, normalizedNam);
            throw e;
        }
    }

    private void onConflict(Actor actor, ApiException e, Long patientId, String nam) {
        String code = e.getError();
        if (DuplicateGuard.POSSIBLE_DUPLICATE.equals(code) || DuplicateGuard.HEALTH_NUMBER_IN_USE.equals(code)) {
            List<Long> ids = candidateIds(e.getDetails());
            if (!ids.isEmpty()) {
                String by = DuplicateGuard.POSSIBLE_DUPLICATE.equals(code) ? BY_DUPLICATE_GUARD : BY_HEALTH_NUMBER_IN_USE;
                audit.recordAccessBatch(actor, AuditAction.PATIENT_SEARCHED, AuditResource.PATIENT, ids,
                        "by=" + by + "; results=" + ids.size(), null);
            }
        } else if (HealthCardService.HEALTH_NUMBER_MISMATCH.equals(code) && patientId != null && nam != null) {
            audit.recordAccessBatch(actor, AuditAction.PATIENT_SEARCHED, AuditResource.PATIENT, List.of(patientId),
                    "by=HEALTH_NUMBER; check=mismatch", probeHash(nam));
        }
    }

    public String probeHash(String normalizedNam) {
        return crypto.keyedHash(PROBE_LABEL, normalizedNam);
    }

    static List<Long> candidateIds(Map<String, Object> details) {
        List<Long> ids = new ArrayList<>();
        if (details != null && details.get("candidates") instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof PatientMatchDTO m && m.patient() != null && m.patient().id() != null) {
                    ids.add(m.patient().id());
                }
            }
        }
        return ids;
    }

    /** Normalized and valid number of a request, else null (an invalid one is refused by the service with a 400). */
    public static String validNumber(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String n = HealthNumbers.normalize(raw.trim());
        return HealthNumbers.isValid(n) ? n : null;
    }

    public static ResponseEntity<ApiError> tooMany(boolean card, long retryAfterSeconds) {
        String message = card ? "Too many card lookups; search by name" : "Too many searches; try again later";
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.RETRY_AFTER, Long.toString(retryAfterSeconds))
                .body(new ApiError(429, "RATE_LIMITED", message, Map.of(), Map.of("retryAfterSeconds", retryAfterSeconds)));
    }
}
