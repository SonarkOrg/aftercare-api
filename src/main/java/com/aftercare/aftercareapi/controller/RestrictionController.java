package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Exceptions.Patients.PatientNotFoundException;
import com.aftercare.aftercareapi.Models.Dto.RestrictionDTO;
import com.aftercare.aftercareapi.Models.Dto.RestrictionOverrideDTO;
import com.aftercare.aftercareapi.Models.Dto.RestrictionOverrideRequest;
import com.aftercare.aftercareapi.Models.Dto.RestrictionRequest;
import com.aftercare.aftercareapi.Services.ActorResolver;
import com.aftercare.aftercareapi.Services.AuditService;
import com.aftercare.aftercareapi.Services.RestrictionService;
import com.aftercare.aftercareapi.config.security.StaffPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Art. 7 LRSSS restrictions (PRIV-A-07). The list, create and revoke routes need RESTRICTION_MANAGE (ADMIN and the privacy
 * officer); the override needs CLINICAL_READ. All four are exempt from the restriction check itself: the person who manages
 * restrictions must be able to see them even when restricted by name, and the override is how a restricted clinician asks.
 */
@RestController
public class RestrictionController {

    private final RestrictionService service;
    private final ActorResolver actors;
    private final AuditService audit;

    public RestrictionController(RestrictionService service, ActorResolver actors, AuditService audit) {
        this.service = service;
        this.actors = actors;
        this.audit = audit;
    }

    @GetMapping("/api/patients/{id:\\d+}/restrictions")
    public ResponseEntity<List<RestrictionDTO>> list(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        List<RestrictionDTO> out = service.list(id);
        audit.recordAccess(actors.from(jwt), AuditAction.PATIENT_DATA_VIEWED, id, AuditResource.RESTRICTION, null, "section=restrictions");
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(out);
    }

    @PostMapping("/api/patients/{id:\\d+}/restrictions")
    public ResponseEntity<RestrictionDTO> create(@PathVariable Long id, @Valid @RequestBody RestrictionRequest body,
                                                 HttpServletRequest request, @AuthenticationPrincipal Jwt jwt) {
        if (request.getAttribute(StaffPrincipal.ATTRIBUTE) instanceof StaffPrincipal who) {
            service.refuseSelfCreate(id, body, who.staffId(), actors.from(jwt));
        }
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(service.create(id, body, actors.from(jwt)));
    }

    @PostMapping("/api/patients/{id:\\d+}/restrictions/{restrictionId:\\d+}/revoke")
    public ResponseEntity<RestrictionDTO> revoke(@PathVariable Long id, @PathVariable Long restrictionId, HttpServletRequest request,
                                                 @AuthenticationPrincipal Jwt jwt) {
        if (request.getAttribute(StaffPrincipal.ATTRIBUTE) instanceof StaffPrincipal who) {
            service.refuseSelfRevoke(id, restrictionId, who.staffId(), actors.from(jwt));
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.revoke(id, restrictionId, actors.from(jwt)));
    }

    @PostMapping("/api/patients/{id:\\d+}/restriction-override")
    public ResponseEntity<RestrictionOverrideDTO> override(@PathVariable Long id, @Valid @RequestBody RestrictionOverrideRequest body,
                                                           HttpServletRequest request, @AuthenticationPrincipal Jwt jwt) {
        if (!(request.getAttribute(StaffPrincipal.ATTRIBUTE) instanceof StaffPrincipal who)) {
            throw new PatientNotFoundException(); // unreachable: the policy only lets a resolved staff member in
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(service.override(id, body, actors.from(jwt), who.staffId(), who.accessRole()));
    }
}
