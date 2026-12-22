package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.Permission;
import com.aftercare.aftercareapi.Enums.RestrictedSection;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Exceptions.Patients.PatientNotFoundException;
import com.aftercare.aftercareapi.Models.Dto.PatientExportRequest;
import com.aftercare.aftercareapi.Repositories.PatientRepository;
import com.aftercare.aftercareapi.Services.Actor;
import com.aftercare.aftercareapi.Services.ActorResolver;
import com.aftercare.aftercareapi.Services.CommunicationRequestValidator;
import com.aftercare.aftercareapi.Services.RestrictionGuard;
import com.aftercare.aftercareapi.Services.StaffLimiter;
import com.aftercare.aftercareapi.Services.StaffLimits;
import com.aftercare.aftercareapi.Services.export.ExportData;
import com.aftercare.aftercareapi.Services.export.FhirExportMapper;
import com.aftercare.aftercareapi.Services.export.PatientExportLoader;
import com.aftercare.aftercareapi.Services.export.PatientExportRecorder;
import com.aftercare.aftercareapi.Services.export.PdfExportRenderer;
import com.aftercare.aftercareapi.config.security.CurrentStaff;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * PRIV-A-11: structured export of a whole patient file as a FHIR R4 Bundle (JSON) or a readable PDF.
 * <p>Order, so a refusal never costs more than it should: 400 (body, before any lookup) → 403 (NAM without
 * HEALTH_NUMBER_REVEAL, THIRD_PARTY without CLINICAL_WRITE: the register has the same rule) → art. 7 restriction on ANY section
 * (403 RESTRICTED) → 404 → 429 (a token is spent only now, for a valid, permitted, existing request) → read + render fully in
 * memory (a failure is a clean 4xx/5xx, never a truncated 200; 409 EXPORT_TOO_LARGE) → ONE transaction writes the audit rows
 * and the register entry → only then the bytes are sent.</p>
 */
@RestController
public class PatientExportController {

    private static final Set<String> FORMATS = Set.of("FHIR", "PDF");
    private static final Set<String> DESTINATIONS = Set.of("INTERNAL", "PATIENT", "THIRD_PARTY");
    private static final MediaType FHIR_JSON = MediaType.parseMediaType("application/fhir+json");
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final ZoneId ZONE = ZoneId.of("America/Toronto");

    private final PatientExportLoader loader;
    private final PatientExportRecorder recorder;
    private final ActorResolver actors;
    private final RestrictionGuard guard;
    private final StaffLimits limits;
    private final PatientRepository patients;
    private final Clock clock;
    private final ObjectMapper mapper;

    public PatientExportController(PatientExportLoader loader, PatientExportRecorder recorder, ActorResolver actors,
                                   RestrictionGuard guard, StaffLimits limits, PatientRepository patients, Clock clock,
                                   ObjectMapper mapper) {
        this.loader = loader;
        this.recorder = recorder;
        this.actors = actors;
        this.guard = guard;
        this.limits = limits;
        this.patients = patients;
        this.clock = clock;
        this.mapper = mapper;
    }

    @PostMapping("/api/patients/{id:\\d+}/export")
    public ResponseEntity<?> export(@PathVariable Long id, @RequestBody(required = false) PatientExportRequest body,
                                    @AuthenticationPrincipal Jwt jwt) throws Exception {
        // 1. the body, all field errors at once, before any lookup
        Map<String, String> errors = new LinkedHashMap<>();
        String format = body == null ? null : body.format() == null ? null : body.format().trim();
        String destination = body == null ? null : body.destination() == null ? null : body.destination().trim();
        if (format == null || format.isEmpty()) {
            errors.put("format", "must not be blank");
        } else if (!FORMATS.contains(format)) {
            errors.put("format", "must be FHIR or PDF");
        }
        if (destination == null || destination.isEmpty()) {
            errors.put("destination", "must not be blank");
        } else if (!DESTINATIONS.contains(destination)) {
            errors.put("destination", "must be INTERNAL, PATIENT or THIRD_PARTY");
        }
        CommunicationRequestValidator.Valid register = null;
        if ("THIRD_PARTY".equals(destination)) {
            try {
                register = CommunicationRequestValidator.validate(body.register(), LocalDate.now(clock));
            } catch (ApiException e) {
                e.getFieldErrors().forEach((k, v) -> errors.put("register." + k, v));
            }
        } else if (destination != null && DESTINATIONS.contains(destination) && body.register() != null) {
            errors.put("register", "is only accepted with destination THIRD_PARTY");
        }
        if (!errors.isEmpty()) {
            throw ApiException.validation(errors);
        }
        boolean documents = Boolean.TRUE.equals(body.includeDocuments());
        boolean wantNam = Boolean.TRUE.equals(body.includeHealthNumber());

        // 2. permissions the route rule (CLINICAL_READ) does not cover
        if (wantNam && !CurrentStaff.has(Permission.HEALTH_NUMBER_REVEAL)) {
            throw ApiException.forbidden("FORBIDDEN", "You do not have permission for this action");
        }
        if (register != null && !CurrentStaff.has(Permission.CLINICAL_WRITE)) {
            throw ApiException.forbidden("FORBIDDEN", "You do not have permission for this action");
        }

        // 3. art. 7: the export carries every section, so a restriction on ANY of them keeps the caller out
        for (RestrictedSection section : RestrictedSection.values()) {
            guard.require(id, section);
        }
        if (!patients.existsById(id)) {
            throw new PatientNotFoundException();
        }
        Actor actor = actors.from(jwt);
        var refused = limits.charge(actor, StaffLimiter.KIND_EXPORT, StaffLimits.EXPORT_MESSAGE);
        if (refused.isPresent()) {
            return refused.get();
        }

        // 4. everything is built in memory first
        ExportData data = loader.load(id, documents, wantNam);
        boolean namIncluded = data.patient().healthNumber() != null;
        byte[] out = "FHIR".equals(format)
                ? mapper.writeValueAsBytes(FhirExportMapper.toBundle(data))
                : PdfExportRenderer.render(data);

        // 5. audit rows (+ register) commit together, then the body is sent
        recorder.record(actor, id, format, destination, documents, namIncluded, register);
        String ext = "FHIR".equals(format) ? "json" : "pdf";
        return ResponseEntity.ok()
                .contentType("FHIR".equals(format) ? FHIR_JSON : MediaType.APPLICATION_PDF)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"dossier-" + id + "-" + STAMP.format(clock.instant().atZone(ZONE)) + "." + ext + "\"")
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'; sandbox")
                .contentLength(out.length)
                .body(out);
    }
}
