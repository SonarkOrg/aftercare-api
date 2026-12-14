package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Enums.RestrictedSection;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Exceptions.RestrictedException;
import com.aftercare.aftercareapi.config.security.StaffPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Map;
import java.util.OptionalLong;

/**
 * The enforcing side of {@link RestrictionService#check}: a refusal is audited ({@code ACCESS_DENIED}, detail
 * {@code restricted; section=<S>}, own transaction) and counts toward the staff denial bucket (PRIV-A-05), so a loop of
 * refused calls cannot flood the log: an empty bucket answers 429 and writes nothing. Call it from the web layer, never from
 * inside a transaction.
 */
@Component
public class RestrictionGuard {

    private static final Logger log = LoggerFactory.getLogger(RestrictionGuard.class);

    private final RestrictionService restrictions;
    private final AuditService audit;
    private final StaffLimiter limiter;

    public RestrictionGuard(RestrictionService restrictions, AuditService audit, StaffLimiter limiter) {
        this.restrictions = restrictions;
        this.audit = audit;
        this.limiter = limiter;
    }

    /** Throws 403 RESTRICTED (audited), or 429 when the caller keeps being refused; returns normally when access is allowed. */
    public void require(Long patientId, RestrictedSection section) {
        try {
            restrictions.check(patientId, section);
        } catch (RestrictedException refused) {
            throw refuse(refused);
        }
    }

    private ApiException refuse(RestrictedException refused) {
        RequestAttributes ra = RequestContextHolder.getRequestAttributes();
        if (ra instanceof ServletRequestAttributes sra && sra.getRequest().getAttribute(StaffPrincipal.ATTRIBUTE) instanceof StaffPrincipal who) {
            OptionalLong wait = limiter.tryConsume(who.sub(), StaffLimiter.KIND_DENIAL);
            if (wait.isPresent()) {
                return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "Too many denied requests; try again later",
                        Map.of(), Map.of("retryAfterSeconds", wait.getAsLong()));
            }
            try {
                audit.recordAccess(new Actor(who.sub(), who.displayName()), AuditAction.ACCESS_DENIED, refused.getPatientId(),
                        AuditResource.ENDPOINT, null, "restricted; section=" + refused.getSection());
            } catch (RuntimeException e) {
                log.warn("Could not record the RESTRICTED denial ({})", e.getClass().getSimpleName());
            }
        }
        return refused;
    }
}
