package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Models.Dto.DuplicateFlagDTO;
import com.aftercare.aftercareapi.Models.Dto.DuplicateFlagRequest;
import com.aftercare.aftercareapi.Models.PatientDuplicateFlag.Status;
import com.aftercare.aftercareapi.Services.ActorResolver;
import com.aftercare.aftercareapi.Services.AuditService;
import com.aftercare.aftercareapi.Services.DuplicateFlagService;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Duplicate flags (spec 11.3): flag a pair, list the open pairs, clear one. Flag only, never a merge. All no-store. */
@RestController
public class DuplicateFlagController {

    private final DuplicateFlagService service;
    private final AuditService audit;
    private final ActorResolver actors;

    private final com.aftercare.aftercareapi.Services.RestrictionGuard guard;

    public DuplicateFlagController(DuplicateFlagService service, AuditService audit, ActorResolver actors,
                                   com.aftercare.aftercareapi.Services.RestrictionGuard guard) {
        this.guard = guard;
        this.service = service;
        this.audit = audit;
        this.actors = actors;
    }

    @PostMapping("/api/patients/{id:\\d+}/duplicate-flags")
    public ResponseEntity<DuplicateFlagDTO.Created> flag(@PathVariable Long id,
                                                         @RequestBody(required = false) DuplicateFlagRequest body,
                                                         @AuthenticationPrincipal Jwt jwt) {
        // checked before any lookup, so {} answers 400 even for an unknown id
        if (body == null || body.otherPatientId() == null) {
            throw ApiException.validation("otherPatientId", "must not be null");
        }
        // PRIV-A-07: the other file of the pair is named in the body, so the interceptor cannot see it
        guard.require(body.otherPatientId(), com.aftercare.aftercareapi.Enums.RestrictedSection.DEMOGRAPHICS);
        DuplicateFlagService.Flagged result = service.flag(id, body.otherPatientId(), actors.from(jwt));
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .cacheControl(CacheControl.noStore()).body(result.flag());
    }

    @GetMapping("/api/patients/duplicate-flags")
    public ResponseEntity<List<DuplicateFlagDTO>> list(@RequestParam(defaultValue = "OPEN") String status,
                                                       @AuthenticationPrincipal Jwt jwt) {
        Status s = switch (status) {
            case "OPEN" -> Status.OPEN;
            case "CLEARED" -> Status.CLEARED;
            default -> throw ApiException.validation("status", "must be OPEN or CLEARED");
        };
        List<DuplicateFlagDTO> out = service.list(s);
        if (!out.isEmpty()) {
            audit.recordAccessBatch(actors.from(jwt), AuditAction.PATIENT_SEARCHED, AuditResource.PATIENT,
                    DuplicateFlagService.patientIds(out), "list=duplicates", null);
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(out);
    }

    /**
     * The flags naming ONE patient, for the patient file (review p1b: the file used the clinic-wide list, which audited a
     * view of every flagged patient on each file open). Audits only the patients of the returned flags.
     */
    @GetMapping("/api/patients/{id:\\d+}/duplicate-flags")
    public ResponseEntity<List<DuplicateFlagDTO>> listOf(@PathVariable Long id, @RequestParam(defaultValue = "OPEN") String status,
                                                         @AuthenticationPrincipal Jwt jwt) {
        Status s = switch (status) {
            case "OPEN" -> Status.OPEN;
            case "CLEARED" -> Status.CLEARED;
            default -> throw ApiException.validation("status", "must be OPEN or CLEARED");
        };
        List<DuplicateFlagDTO> out = service.listOf(id, s);
        if (!out.isEmpty()) {
            audit.recordAccessBatch(actors.from(jwt), AuditAction.PATIENT_SEARCHED, AuditResource.PATIENT,
                    DuplicateFlagService.patientIds(out), "list=duplicates; of=file", null);
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(out);
    }

    @PostMapping("/api/patients/{id:\\d+}/duplicate-flags/{flagId:\\d+}/clear")
    public ResponseEntity<Void> clear(@PathVariable Long id, @PathVariable Long flagId, @AuthenticationPrincipal Jwt jwt) {
        service.otherPatientOf(id, flagId).ifPresent(other -> guard.require(other, com.aftercare.aftercareapi.Enums.RestrictedSection.DEMOGRAPHICS));
        service.clear(id, flagId, actors.from(jwt));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).build();
    }
}
