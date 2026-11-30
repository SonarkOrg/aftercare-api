package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Models.Dto.SecuritySignalDTO;
import com.aftercare.aftercareapi.Services.ActorResolver;
import com.aftercare.aftercareapi.Services.AuditService;
import com.aftercare.aftercareapi.Services.SecuritySignalService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/** Daily security signals (PRIV-A-05) for the people allowed to read the access log. */
@RestController
public class SecuritySignalController {

    private final SecuritySignalService signals;
    private final AuditService audit;
    private final ActorResolver actors;
    private final Clock clock;

    public SecuritySignalController(SecuritySignalService signals, AuditService audit, ActorResolver actors, Clock clock) {
        this.signals = signals;
        this.audit = audit;
        this.actors = actors;
        this.clock = clock;
    }

    @GetMapping("/api/reports/security-signals")
    public List<SecuritySignalDTO> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Boolean acknowledged,
            @AuthenticationPrincipal Jwt jwt) {
        // the same window rules as GET /api/audit: the last 30 days by default, at most 366 days
        LocalDate t = to != null ? to : LocalDate.now(clock);
        LocalDate f = from != null ? from : t.minusDays(29);
        if (t.isBefore(f)) {
            throw ApiException.validation("to", "must not be before from");
        }
        if (ChronoUnit.DAYS.between(f, t) + 1 > 366) {
            throw ApiException.validation("to", "range must not exceed 366 days");
        }
        List<SecuritySignalDTO> out = signals.list(f, t, acknowledged);
        audit.recordAccess(actors.from(jwt), AuditAction.AUDIT_LOG_VIEWED, null, AuditResource.AUDIT_LOG, null, "signals");
        return out;
    }

    @PostMapping("/api/reports/security-signals/{id:\\d+}/acknowledge")
    public SecuritySignalDTO acknowledge(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return signals.acknowledge(id, actors.from(jwt));
    }
}
