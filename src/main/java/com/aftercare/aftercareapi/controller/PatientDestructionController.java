package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Enums.DestructionReason;
import com.aftercare.aftercareapi.Enums.RestrictedSection;
import com.aftercare.aftercareapi.Enums.Language;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Models.Dto.DestroyRequest;
import com.aftercare.aftercareapi.Models.Dto.DestructionPreviewDTO;
import com.aftercare.aftercareapi.Models.Dto.DestructionRecordDTO;
import com.aftercare.aftercareapi.Models.Dto.DestructionResultDTO;
import com.aftercare.aftercareapi.Services.Actor;
import com.aftercare.aftercareapi.Services.ActorResolver;
import com.aftercare.aftercareapi.Services.AuditService;
import com.aftercare.aftercareapi.Services.CsvWriter;
import com.aftercare.aftercareapi.Services.PatientDestructionService;
import com.aftercare.aftercareapi.Services.RestrictionGuard;
import com.aftercare.aftercareapi.config.security.StaffPrincipal;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** PRIV-A-10: destroy a whole patient file (ADMIN, two steps) and the clinic-wide proof list (no patient names). */
@RestController
public class PatientDestructionController {

    private final PatientDestructionService service;
    private final ActorResolver actors;
    private final AuditService audit;
    private final RestrictionGuard guard;

    public PatientDestructionController(PatientDestructionService service, ActorResolver actors, AuditService audit, RestrictionGuard guard) {
        this.service = service;
        this.actors = actors;
        this.audit = audit;
        this.guard = guard;
    }

    /** Destroying (or counting) a file touches every section, so a restriction on any one of them keeps the caller out. */
    private void requireEverySection(Long patientId) {
        for (RestrictedSection section : RestrictedSection.values()) {
            guard.require(patientId, section);
        }
    }

    @GetMapping("/api/patients/{id:\\d+}/destruction-preview")
    public ResponseEntity<DestructionPreviewDTO> preview(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        requireEverySection(id);
        DestructionPreviewDTO out = service.preview(id);
        audit.recordAccess(actors.from(jwt), AuditAction.PATIENT_DESTRUCTION_PREVIEWED, id, AuditResource.PATIENT, id, null);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(out);
    }

    @PostMapping("/api/patients/{id:\\d+}/destroy")
    public ResponseEntity<DestructionResultDTO> destroy(@PathVariable Long id, @RequestBody(required = false) DestroyRequest body,
                                                        @AuthenticationPrincipal Jwt jwt) {
        DestructionReason reason = PatientDestructionService.parseReason(body); // 400 before any lookup
        requireEverySection(id);
        Actor actor = actors.from(jwt);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.destroy(id, reason, body.confirmLastName(), actor));
    }

    /** Proof of destruction (r.2 art. 14): newest first, at most 500. {@code ?format=csv} downloads it. */
    @GetMapping("/api/settings/destructions")
    public ResponseEntity<?> list(@RequestParam(defaultValue = "json") String format,
                                  @RequestAttribute(name = StaffPrincipal.ATTRIBUTE, required = false) StaffPrincipal staff) {
        if (!format.equals("json") && !format.equals("csv")) {
            throw ApiException.validation("format", "must be json or csv");
        }
        List<DestructionRecordDTO> rows = service.list();
        if (format.equals("csv")) {
            boolean french = staff == null || staff.uiLanguage() != Language.EN;
            List<List<String>> cells = rows.stream().map(r -> List.of(String.valueOf(r.id()), String.valueOf(r.patientId()),
                    String.valueOf(r.destroyedAt()), r.destroyedByName() == null ? "" : r.destroyedByName(), r.reason(), PatientDestructionService.detail(r.counts()))).toList();
            byte[] csv = CsvWriter.write(List.of("id", "patientId", "destroyedAt", "destroyedBy", "reason", "counts"), cells,
                    CsvWriter.separatorFor(french));
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"patient-destructions.csv\"").body(csv);
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(rows);
    }
}
