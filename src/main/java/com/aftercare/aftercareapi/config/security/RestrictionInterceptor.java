package com.aftercare.aftercareapi.config.security;

import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Exceptions.Patients.PatientNotFoundException;
import com.aftercare.aftercareapi.Services.PatientIdResolver;
import com.aftercare.aftercareapi.Services.RestrictionGuard;
import com.aftercare.aftercareapi.Services.RestrictionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.PathContainer;
import org.springframework.http.server.RequestPath;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.util.ServletRequestPathUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Applies art. 7 restrictions (PRIV-A-07) to every patient-scoped staff route, reads and writes. The route is the matching
 * {@link AccessPolicy} rule; {@link RestrictionMap} says which section it touches and where the patient id is. Runs after the
 * security filters (the staff member is resolved and authorised), before the controller reads the body. A caller with no active
 * restriction costs one query and no patient lookup.
 */
@Component
public class RestrictionInterceptor implements HandlerInterceptor {

    private final RestrictionService restrictions;
    private final RestrictionGuard guard;
    private final PatientIdResolver resolver;

    public RestrictionInterceptor(RestrictionService restrictions, RestrictionGuard guard, PatientIdResolver resolver) {
        this.restrictions = restrictions;
        this.guard = guard;
        this.resolver = resolver;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        Optional<AccessPolicy.Rule> rule = AccessPolicy.firstMatch(request);
        if (rule.isEmpty() || RestrictionMap.isExempt(rule.get())) {
            return true;
        }
        Optional<RestrictionMap.Entry> entry = RestrictionMap.lookup(rule.get());
        if (entry.isEmpty()) {
            return true;
        }
        String raw = idSegment(request);
        if (raw != null && !raw.matches("\\d{1,18}")) {
            // fail closed, whoever the caller is: Spring parses "0x2" and "+2" as 2, so a non-decimal id must never reach a handler
            throw new PatientNotFoundException();
        }
        if (!restrictions.callerHasRestrictions()) {
            return true;
        }
        Long id = raw == null ? null : Long.parseLong(raw);
        if (id == null) {
            return true; // no id segment: the controller answers as before
        }
        Long patientId = resolver.patientOf(entry.get().scope(), id);
        if (patientId == null) {
            return true; // unknown entity: the controller answers 404 as before
        }
        try {
            guard.require(patientId, entry.get().section());
        } catch (ApiException e) {
            if (e.getStatus() == HttpStatus.TOO_MANY_REQUESTS && e.getDetails() != null && e.getDetails().get("retryAfterSeconds") != null) {
                response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(e.getDetails().get("retryAfterSeconds")));
            }
            throw e;
        }
        return true;
    }

    /** The first numeric path segment after the resource name ({@code /api/{resource}/{id}/...}), decoded like Spring MVC does. */
    private static String idSegment(HttpServletRequest request) {
        RequestPath path = ServletRequestPathUtils.hasParsedRequestPath(request)
                ? ServletRequestPathUtils.getParsedRequestPath(request)
                : ServletRequestPathUtils.parseAndCache(request);
        List<String> segments = new ArrayList<>();
        for (PathContainer.Element e : path.pathWithinApplication().elements()) {
            if (e instanceof PathContainer.PathSegment s) {
                segments.add(s.valueToMatch());
            }
        }
        // api, patients|appointments|..., {id}
        if (segments.size() < 3 || !"api".equals(segments.get(0))) {
            return null;
        }
        return segments.get(2);
    }
}
