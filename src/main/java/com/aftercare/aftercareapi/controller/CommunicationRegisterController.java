package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Services.AuditService;
import com.aftercare.aftercareapi.Models.Dto.CommunicationDTO;
import com.aftercare.aftercareapi.Models.Dto.CommunicationRequest;
import com.aftercare.aftercareapi.Services.ActorResolver;
import com.aftercare.aftercareapi.Services.CommunicationRegisterService;
import com.aftercare.aftercareapi.Services.CommunicationRequestValidator;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ResponseStatus;
import com.aftercare.aftercareapi.Models.Dto.CommunicationReportDTO;
import com.aftercare.aftercareapi.Services.Actor;
import com.aftercare.aftercareapi.Services.StaffLimiter;
import com.aftercare.aftercareapi.Services.StaffLimits;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestParam;
import com.aftercare.aftercareapi.Enums.Language;
import com.aftercare.aftercareapi.Services.CommunicationCsv;
import com.aftercare.aftercareapi.config.security.StaffPrincipal;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.RequestAttribute;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.time.LocalDate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** LRSSS art. 265 communications register (PRIV-A-25). Append-only: there is deliberately no PUT or DELETE. */
@RestController
public class CommunicationRegisterController {

    private final CommunicationRegisterService service;
    private final ActorResolver actors;
    private final Clock clock;
    private final AuditService audit;
    private final StaffLimits limits;

    public CommunicationRegisterController(CommunicationRegisterService service, ActorResolver actors, Clock clock, AuditService audit,
                                           StaffLimits limits) {
        this.limits = limits;
        this.audit = audit;
        this.service = service;
        this.actors = actors;
        this.clock = clock;
    }

    @GetMapping("/api/patients/{id:\\d+}/communications")
    public java.util.List<CommunicationDTO> list(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        java.util.List<CommunicationDTO> out = service.list(id);
        // own transaction, after the read succeeded: a 404 is never audited as a view
        audit.recordAccess(actors.from(jwt), AuditAction.PATIENT_DATA_VIEWED, id, AuditResource.COMMUNICATION, null,
                "section=communications");
        return out;
    }

    /** The body is validated before the patient is looked up, so every bad field is reported even for an unknown id. */
    @PostMapping("/api/patients/{id:\\d+}/communications")
    @ResponseStatus(HttpStatus.CREATED)
    public CommunicationDTO create(@PathVariable Long id, @RequestBody(required = false) CommunicationRequest body,
                                   @AuthenticationPrincipal Jwt jwt) {
        var valid = CommunicationRequestValidator.validate(body, LocalDate.now(clock));
        return CommunicationDTO.from(service.recordManual(actors.from(jwt), id, valid));
    }

    /**
     * The privacy officer's register report (AUDIT_READ). Window: {@code from}/{@code to} (default the last 12 months, at most
     * 400 days). Never cached; the read is audited with the format.
     */
    @GetMapping("/api/reports/communications")
    public ResponseEntity<?> report(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                    @RequestParam(defaultValue = "json") String format, @AuthenticationPrincipal Jwt jwt,
                                    @RequestAttribute(name = StaffPrincipal.ATTRIBUTE, required = false) StaffPrincipal staff) {
        if (!format.equals("json") && !format.equals("csv")) {
            throw ApiException.validation("format", "must be json or csv");
        }
        LocalDate t = to != null ? to : LocalDate.now(clock);
        LocalDate f = from != null ? from : t.minusMonths(12);
        if (f.isAfter(t)) {
            throw ApiException.validation("from", "must not be after to");
        }
        if (ChronoUnit.DAYS.between(f, t) + 1 > CommunicationRegisterService.MAX_REPORT_DAYS) {
            throw ApiException.validation("from", "the window must not exceed " + CommunicationRegisterService.MAX_REPORT_DAYS + " days");
        }
        Actor actor = actors.from(jwt);
        var refused = limits.charge(actor, StaffLimiter.KIND_LIST, StaffLimits.LIST_MESSAGE);
        if (refused.isPresent()) return refused.get();
        var rows = service.report(f, t);
        audit.recordAccess(actor, AuditAction.AUDIT_LOG_VIEWED, null, AuditResource.AUDIT_LOG, null,
                "communications; format=" + format + "; rows=" + rows.size());
        if (format.equals("csv")) {
            boolean french = staff == null || staff.uiLanguage() != Language.EN;
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"communications-register-" + f + "_" + t + ".csv\"")
                    .body(CommunicationCsv.write(rows, french));
        }
        CommunicationReportDTO out = new CommunicationReportDTO(f, t, rows);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(out);
    }
}
