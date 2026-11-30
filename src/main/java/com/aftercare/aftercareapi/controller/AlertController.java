package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AlertStatus;
import com.aftercare.aftercareapi.Models.Dto.AlertDTO;
import com.aftercare.aftercareapi.Models.Dto.ResolveAlertRequest;
import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Services.ActorResolver;
import com.aftercare.aftercareapi.Services.AuditService;
import com.aftercare.aftercareapi.Services.AlertService;
import com.aftercare.aftercareapi.Services.StaffLimiter;
import com.aftercare.aftercareapi.Services.StaffLimits;
import org.springframework.http.ResponseEntity;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class AlertController {

    private final AlertService alertService;
    private final AuditService audit;
    private final ActorResolver actors;
    private final StaffLimits limits;

    public AlertController(AlertService alertService, AuditService audit, ActorResolver actors, StaffLimits limits) {
        this.limits = limits;
        this.alertService = alertService;
        this.audit = audit;
        this.actors = actors;
    }

    @GetMapping("/api/alerts")
    public ResponseEntity<?> list(@RequestParam(name = "status", required = false) List<AlertStatus> status,
                                  @AuthenticationPrincipal Jwt jwt) {
        var refused = limits.charge(actors.from(jwt), StaffLimiter.KIND_LIST, StaffLimits.LIST_MESSAGE);
        if (refused.isPresent()) return refused.get();
        List<AlertDTO> out = alertService.list(status);
        audit.recordListView(actors.from(jwt), AuditAction.PATIENT_LIST_VIEWED, AuditResource.ALERT,
                out.stream().map(AlertDTO::patientId).toList(), "list=alerts");
        return ResponseEntity.ok(out);
    }

    @GetMapping("/api/patients/{patientId:\\d+}/alerts")
    public List<AlertDTO> forPatient(@PathVariable Long patientId, @AuthenticationPrincipal Jwt jwt) {
        List<AlertDTO> out = alertService.listForPatient(patientId);
        audit.recordAccess(actors.from(jwt), AuditAction.PATIENT_DATA_VIEWED, patientId, AuditResource.ALERT, null, "section=alerts");
        return out;
    }

    @PostMapping("/api/alerts/{id:\\d+}/acknowledge")
    public AlertDTO acknowledge(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return alertService.acknowledge(id, jwt.getSubject());
    }

    @PostMapping("/api/alerts/{id:\\d+}/resolve")
    public AlertDTO resolve(@PathVariable Long id, @Valid @RequestBody ResolveAlertRequest request,
                            @AuthenticationPrincipal Jwt jwt) {
        return alertService.resolve(id, request.note(), jwt.getSubject());
    }
}
