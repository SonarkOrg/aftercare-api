package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Models.Dto.PatientSummaryDTO;
import com.aftercare.aftercareapi.Models.PatientDTO;
import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Enums.Permission;
import com.aftercare.aftercareapi.Services.Actor;
import com.aftercare.aftercareapi.Services.ActorResolver;
import com.aftercare.aftercareapi.Services.DeskLimiter;
import com.aftercare.aftercareapi.Services.DeskProbes;
import com.aftercare.aftercareapi.Services.AuditService;
import com.aftercare.aftercareapi.config.security.CurrentStaff;
import com.aftercare.aftercareapi.Services.PatientService;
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

    public UserController(PatientService patientService, ActorResolver actors, AuditService audit, DeskProbes probes) {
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
    public ResponseEntity<List<PatientSummaryDTO>> getPatientList(@AuthenticationPrincipal Jwt jwt) {
        List<PatientSummaryDTO> out = patientService.getPatientSummaries();
        // PRIV-A-02: one row per returned patient, once per actor per day; after the read, outside its transaction
        audit.recordListView(actors.from(jwt), AuditAction.PATIENT_LIST_VIEWED, AuditResource.PATIENT,
                out.stream().map(PatientSummaryDTO::id).toList(), "list=patients");
        return ResponseEntity.ok(out);
    }

    @GetMapping(value = "api/patients/{patientId}")
    public ResponseEntity<PatientDTO> getPatient(@PathVariable Long patientId, @AuthenticationPrincipal Jwt jwt) {
        PatientDTO dto = patientService.getPatientById(patientId);
        // PRIV-A-02: every role, every call (the demographics are a read of the file whatever the role)
        audit.recordAccess(actors.from(jwt), AuditAction.PATIENT_FILE_VIEWED, patientId, AuditResource.PATIENT, patientId,
                "demographics");
        return ResponseEntity.ok(dto);
    }

    @DeleteMapping(value = "api/patients/{patientId}")
    public ResponseEntity<Void> deletePatient(@PathVariable Long patientId, @AuthenticationPrincipal Jwt jwt) {
        patientService.deletePatientById(patientId, actors.from(jwt));
        return ResponseEntity.noContent().build();
    }

}
