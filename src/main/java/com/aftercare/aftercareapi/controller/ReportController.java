package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.*;
import com.aftercare.aftercareapi.Models.Dto.*;
import com.aftercare.aftercareapi.Services.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
public class ReportController {

    private final ReportService reports;
    private final AuditService audit;
    private final ActorResolver actors;

    public ReportController(ReportService reports, AuditService audit, ActorResolver actors) {
        this.reports = reports;
        this.audit = audit;
        this.actors = actors;
    }

    @GetMapping("/api/reports/summary")
    public ReportSummaryDTO summary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @org.springframework.security.core.annotation.AuthenticationPrincipal org.springframework.security.oauth2.jwt.Jwt jwt) {
        ReportSummaryDTO out = reports.summary(from, to);
        // aggregate counts, no patient identity: one row per actor per day
        audit.recordDaily(actors.from(jwt), AuditAction.AGGREGATE_VIEWED, AuditResource.REPORT, null, "aggregate=reports-summary");
        return out;
    }
}
