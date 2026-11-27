package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Exceptions.ApiError;
import com.aftercare.aftercareapi.Models.Dto.HealthCardRequest;
import com.aftercare.aftercareapi.Models.Dto.HealthCardResponse;
import com.aftercare.aftercareapi.Models.Dto.PatientSearchRequest;
import com.aftercare.aftercareapi.Models.Dto.PatientSearchResponse;
import com.aftercare.aftercareapi.Models.Dto.QuickPatientRequest;
import com.aftercare.aftercareapi.Models.Dto.QuickPatientResponse;
import com.aftercare.aftercareapi.Services.Actor;
import com.aftercare.aftercareapi.Services.ActorResolver;
import com.aftercare.aftercareapi.Services.AuditService;
import com.aftercare.aftercareapi.Services.DeskLimiter;
import com.aftercare.aftercareapi.Services.DeskProbes;
import com.aftercare.aftercareapi.Services.HealthCardService;
import com.aftercare.aftercareapi.Services.PatientDeskService;
import com.aftercare.aftercareapi.Services.PatientSearchService;
import com.aftercare.aftercareapi.Services.PrivacyGates;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Optional;

/**
 * Front-desk patient endpoints (phase 1B): search, quick create, attach or undo a card. Every response is
 * {@code Cache-Control: no-store}. No request or response of these endpoints carries a number or its mask in a URL, a log
 * line or an audit detail.
 */
@RestController
public class PatientDeskController {

    private final PatientSearchService search;
    private final PatientDeskService desk;
    private final HealthCardService cards;
    private final DeskLimiter limiter;
    private final AuditService audit;
    private final ActorResolver actors;
    private final DeskProbes probes;
    private final PrivacyGates gates;

    public PatientDeskController(PatientSearchService search, PatientDeskService desk, HealthCardService cards,
                                 DeskLimiter limiter, AuditService audit, ActorResolver actors, DeskProbes probes, PrivacyGates gates) {
        this.gates = gates;
        this.search = search;
        this.desk = desk;
        this.cards = cards;
        this.limiter = limiter;
        this.audit = audit;
        this.actors = actors;
        this.probes = probes;
    }

    @PostMapping("/api/patients/search")
    public ResponseEntity<?> search(@RequestBody(required = false) PatientSearchRequest body, @AuthenticationPrincipal Jwt jwt) {
        if (body != null && body.healthNumber() != null && !body.healthNumber().isBlank()) {
            gates.requireNamCollection(); // decision P1 (PRIV-A-40)
        }
        Actor actor = actors.from(jwt);
        PatientSearchService.Query q = search.parse(body); // 400 / 403 before a token is spent
        String kind = q.card() ? DeskLimiter.KIND_CARD : DeskLimiter.KIND_NAME;
        Optional<ResponseEntity<ApiError>> refused = probes.charge(actor, kind);
        if (refused.isPresent()) {
            return refused.get();
        }
        PatientSearchService.Result result = search.run(q);
        String detail = "by=" + result.by() + "; results=" + result.patientIds().size();
        if (q.card() || !result.patientIds().isEmpty()) {
            // a fruitless name search writes nothing (there is no patient to log); a fruitless card lookup writes the probe row
            audit.recordAccessBatch(actor, AuditAction.PATIENT_SEARCHED, AuditResource.PATIENT, result.patientIds(), detail,
                    q.card() && result.patientIds().isEmpty() ? probe(q) : null);
        }
        PatientSearchResponse response = result.response();
        return noStore(HttpStatus.OK, response);
    }

    @PostMapping("/api/patients/quick")
    public ResponseEntity<?> quick(@RequestBody(required = false) QuickPatientRequest body, @AuthenticationPrincipal Jwt jwt) {
        if (body != null && body.healthNumber() != null && !body.healthNumber().isBlank()) {
            gates.requireNamCollection(); // decision P1 (PRIV-A-40)
        }
        Actor actor = actors.from(jwt);
        // quick create compares a number (always) and a name + birth date (unless confirmed) with the stored files: a search
        if (body != null && DeskProbes.validNumber(body.healthNumber()) != null) {
            Optional<ResponseEntity<ApiError>> refused = probes.charge(actor, DeskLimiter.KIND_CARD);
            if (refused.isPresent()) return refused.get();
        }
        if (body != null && !Boolean.TRUE.equals(body.confirmNew())) {
            Optional<ResponseEntity<ApiError>> refused = probes.charge(actor, DeskLimiter.KIND_NAME);
            if (refused.isPresent()) return refused.get();
        }
        return noStore(HttpStatus.CREATED, probes.audited(actor, null, null, () -> desk.quick(body, actor)));
    }

    @PutMapping("/api/patients/{id:\\d+}/health-card")
    public ResponseEntity<?> putCard(@PathVariable Long id, @RequestBody(required = false) HealthCardRequest body,
                                     @AuthenticationPrincipal Jwt jwt) {
        gates.requireNamCollection(); // decision P1 (PRIV-A-40): the card endpoint records the card, so it is a collection
        Actor actor = actors.from(jwt);
        String nam = body == null ? null : DeskProbes.validNumber(body.healthNumber());
        if (nam != null) {
            // comparing a number with the file (same / mismatch / in use) is a card lookup
            Optional<ResponseEntity<ApiError>> refused = probes.charge(actor, DeskLimiter.KIND_CARD);
            if (refused.isPresent()) return refused.get();
        }
        return noStore(HttpStatus.OK, probes.audited(actor, id, nam, () -> cards.put(id, body, actor)));
    }

    @DeleteMapping("/api/patients/{id:\\d+}/health-card")
    public ResponseEntity<HealthCardResponse> deleteCard(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return noStore(HttpStatus.OK, cards.undo(id, actors.from(jwt)));
    }

    /** The keyed probe hash of a fruitless card lookup: repeated probing of one number is findable, the number is not stored. */
    private String probe(PatientSearchService.Query q) {
        return search.probeHash(q);
    }

    private static <T> ResponseEntity<T> noStore(HttpStatus status, T body) {
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).body(body);
    }
}
