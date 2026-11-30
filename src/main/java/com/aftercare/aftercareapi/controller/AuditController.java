package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.*;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Models.Dto.*;
import com.aftercare.aftercareapi.Services.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/** Access log: per patient, and a clinic-wide view for administrators. Opening the first page is itself audited. */
@RestController
public class AuditController {

    private final AuditService audit;
    private final ActorResolver actors;
    private final Clock clock;
    private final StaffLimits limits;

    public AuditController(AuditService audit, ActorResolver actors, Clock clock, StaffLimits limits) {
        this.limits = limits;
        this.audit = audit;
        this.actors = actors;
        this.clock = clock;
    }

    @GetMapping("/api/patients/{id:\\d+}/audit")
    public ResponseEntity<?> list(@PathVariable Long id, @RequestParam(defaultValue = "0") int page,
                                  @RequestParam(defaultValue = "50") int size,
                                  @RequestParam(required = false) String actorSub,
                                  @AuthenticationPrincipal Jwt jwt) {
        Paging.check(page, size);
        String sub = checkActorSub(actorSub);
        var refused = limits.charge(actors.from(jwt), StaffLimiter.KIND_LIST, StaffLimits.LIST_MESSAGE);
        if (refused.isPresent()) return refused.get();
        PageResponse<AuditEventDTO> result = audit.list(id, sub, page, size);
        // PRIV-A-02: every page; page 0 as before (detail null), later pages once per actor/patient/filter/day
        if (page == 0) {
            audit.recordAccess(actors.from(jwt), AuditAction.AUDIT_LOG_VIEWED, id, AuditResource.AUDIT_LOG, null, null);
        } else {
            audit.recordDaily(actors.from(jwt), AuditAction.AUDIT_LOG_VIEWED, AuditResource.AUDIT_LOG, id,
                    sub == null ? "page=n" : "actorSub; page=n");
        }
        return ResponseEntity.ok(result);
    }

    @GetMapping("/api/audit")
    public ResponseEntity<?> listAll(@RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "50") int size,
                                     @RequestParam(required = false) String actorSub,
                                     @RequestParam(required = false) AuditAction action,
                                     @RequestParam(required = false) Long patientId,
                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                     @AuthenticationPrincipal Jwt jwt) {
        Paging.check(page, size);
        String sub = checkActorSub(actorSub);
        var refused = limits.charge(actors.from(jwt), StaffLimiter.KIND_LIST, StaffLimits.LIST_MESSAGE);
        if (refused.isPresent()) return refused.get();
        LocalDate today = LocalDate.now(clock);
        // Without from/to: the last 30 days (today included).
        LocalDate t = to != null ? to : today;
        LocalDate f = from != null ? from : t.minusDays(29);
        if (t.isBefore(f)) {
            throw ApiException.validation("to", "must not be before from");
        }
        if (ChronoUnit.DAYS.between(f, t) + 1 > 366) {
            throw ApiException.validation("to", "range must not exceed 366 days");
        }
        Instant start = f.atStartOfDay(clock.getZone()).toInstant();
        Instant end = t.plusDays(1).atStartOfDay(clock.getZone()).toInstant();
        PageResponse<AuditEventDTO> result = audit.listAll(sub, action, patientId, start, end, page, size);
        List<String> used = new ArrayList<>();
        if (sub != null) used.add("actorSub");
        if (action != null) used.add("action");
        if (patientId != null) used.add("patientId");
        if (from != null) used.add("from");
        if (to != null) used.add("to");
        if (page == 0) {
            audit.recordAccess(actors.from(jwt), AuditAction.AUDIT_LOG_VIEWED, null, AuditResource.AUDIT_LOG, null,
                    used.isEmpty() ? null : String.join(",", used));
        } else {
            // filters are named (never their values); one row per actor and filter set per day for later pages
            audit.recordDaily(actors.from(jwt), AuditAction.AUDIT_LOG_VIEWED, AuditResource.AUDIT_LOG, null,
                    (used.isEmpty() ? "" : String.join(",", used) + "; ") + "page=n");
        }
        return ResponseEntity.ok(result);
    }

    private static String checkActorSub(String actorSub) {
        if (actorSub == null || actorSub.isBlank()) {
            return null;
        }
        if (actorSub.length() > 255) {
            throw ApiException.validation("actorSub", "must be at most 255 characters");
        }
        return actorSub;
    }
}
