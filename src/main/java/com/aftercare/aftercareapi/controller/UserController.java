package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Models.Dto.PageResponse;
import com.aftercare.aftercareapi.Models.Dto.PatientRowDTO;
import com.aftercare.aftercareapi.Models.PatientDTO;
import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Enums.Permission;
import com.aftercare.aftercareapi.Services.Actor;
import com.aftercare.aftercareapi.Services.ActorResolver;
import com.aftercare.aftercareapi.Services.DeskLimiter;
import com.aftercare.aftercareapi.Services.DeskProbes;
import com.aftercare.aftercareapi.Services.StaffLimiter;
import com.aftercare.aftercareapi.Services.StaffLimits;
import com.aftercare.aftercareapi.Services.AuditService;
import com.aftercare.aftercareapi.config.security.CurrentStaff;
import com.aftercare.aftercareapi.Services.PatientService;
import com.aftercare.aftercareapi.Services.HealthNumbers;
import com.aftercare.aftercareapi.Services.NameKeys;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class UserController {

    private final PatientService patientService;
    private final ActorResolver actors;
    private final AuditService audit;
    private final DeskProbes probes;
    private final StaffLimits limits;

    public UserController(PatientService patientService, ActorResolver actors, AuditService audit, DeskProbes probes,
                          StaffLimits limits) {
        this.limits = limits;
        this.patientService = patientService;
        this.actors = actors;
        this.audit = audit;
        this.probes = probes;
    }

    @PostMapping(value = "api/patients/register")
    public ResponseEntity<?> addPatient(@Valid @RequestBody PatientDTO patientDTO,
                                        @RequestParam(name = "confirmNew", defaultValue = "false") boolean confirmNew,
                                        @AuthenticationPrincipal Jwt jwt) {
        Actor actor = actors.from(jwt);
        // the duplicate guard runs only with a birth date and without confirmNew; its 409 names files, so it is a search
        if (patientDTO.getDateOfBirth() != null && !confirmNew) {
            var refused = probes.charge(actor, DeskLimiter.KIND_NAME);
            if (refused.isPresent()) return refused.get();
        }
        return new ResponseEntity<>(probes.audited(actor, null, null,
                () -> patientService.addPatient(patientDTO, confirmNew, actor)), HttpStatus.CREATED);
    }

    @GetMapping(value = "api/patients")
    public ResponseEntity<?> getPatientList(
            @RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "ids", required = false) String ids,
            @RequestParam(name = "activeFollowUp", defaultValue = "false") boolean activeFollowUp,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "50") int size,
            @AuthenticationPrincipal Jwt jwt) {
        Paging.check(page, size);
        // PRIV-A-05: the debounced search box (first page of a typed q) is not charged; blank q, ids and paging are
        boolean typedSearch = q != null && !q.isBlank() && ids == null && !activeFollowUp && page == 0;
        if (!typedSearch) {
            var refused = limits.charge(actors.from(jwt), StaffLimiter.KIND_LIST, StaffLimits.LIST_MESSAGE);
            if (refused.isPresent()) return refused.get();
        }
        PageResponse<PatientRowDTO> out;
        if (activeFollowUp) {
            if (!CurrentStaff.has(Permission.CLINICAL_READ)) {
                throw ApiException.forbidden("FORBIDDEN", "You do not have permission for this action");
            }
            if (q != null || ids != null) {
                throw ApiException.validation("activeFollowUp", "cannot be combined with q or ids");
            }
            out = patientService.listRowsWithActiveFollowUp(page, size);
        } else if (ids != null) {
            if (q != null) {
                throw ApiException.validation("ids", "cannot be combined with q");
            }
            out = patientService.listRowsByIds(parseIds(ids));
        } else {
            out = patientService.listRows(searchTokens(q), page, size);
        }
        // PRIV-A-02: one row per returned patient, once per actor per day; after the read, outside its transaction
        audit.recordListView(actors.from(jwt), AuditAction.PATIENT_LIST_VIEWED, AuditResource.PATIENT,
                out.items().stream().map(PatientRowDTO::id).toList(), "list=patients");
        return ResponseEntity.ok(out);
    }

    /** Comma-separated positive ids, 1 to 100; anything else is a 400 on field ids. */
    private static List<Long> parseIds(String ids) {
        String[] parts = ids.split(",", -1);
        if (parts.length > 100) {
            throw ApiException.validation("ids", "at most 100 ids");
        }
        List<Long> out = new java.util.ArrayList<>();
        for (String part : parts) {
            try {
                long id = Long.parseLong(part.trim());
                if (id < 1) {
                    throw new NumberFormatException();
                }
                out.add(id);
            } catch (NumberFormatException e) {
                throw ApiException.validation("ids", "must be a comma-separated list of ids");
            }
        }
        return out;
    }

    /** The name tokens of {@code q} (same folding as the desk search); a health-number shape or fewer than 2 characters is a 400 on field q. */
    private static List<String> searchTokens(String q) {
        if (q == null || q.isBlank()) {
            return List.of();
        }
        if (HealthNumbers.looksLikeHealthNumber(q)) {
            throw ApiException.validation("q", "looks like a health number");
        }
        List<String> tokens = NameKeys.queryTokens(q);
        if (tokens.stream().mapToInt(String::length).sum() < 2) {
            throw ApiException.validation("q", "must be at least 2 characters");
        }
        return tokens;
    }

    @GetMapping(value = "api/patients/{patientId:\\d+}")
    public ResponseEntity<PatientDTO> getPatient(@PathVariable Long patientId, @AuthenticationPrincipal Jwt jwt) {
        PatientDTO dto = patientService.getPatientById(patientId);
        // PRIV-A-02: every role, every call (the demographics are a read of the file whatever the role)
        audit.recordAccess(actors.from(jwt), AuditAction.PATIENT_FILE_VIEWED, patientId, AuditResource.PATIENT, patientId,
                "demographics");
        return ResponseEntity.ok(dto);
    }

    @DeleteMapping(value = "api/patients/{patientId:\\d+}")
    public ResponseEntity<Void> deletePatient(@PathVariable Long patientId, @AuthenticationPrincipal Jwt jwt) {
        patientService.deletePatientById(patientId, actors.from(jwt));
        return ResponseEntity.noContent().build();
    }

}
