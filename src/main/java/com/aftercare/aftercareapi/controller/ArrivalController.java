package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Models.Dto.ArrivalRowDTO;
import com.aftercare.aftercareapi.Models.Dto.CardNoteRequest;
import com.aftercare.aftercareapi.Models.Dto.WalkInRequest;
import com.aftercare.aftercareapi.Models.Dto.WalkInUndoResponse;
import com.aftercare.aftercareapi.Models.Dto.ArrivalsDTO;
import com.aftercare.aftercareapi.Services.ActorResolver;
import com.aftercare.aftercareapi.Services.AppointmentService;
import com.aftercare.aftercareapi.Services.ArrivalService;
import com.aftercare.aftercareapi.Services.AuditService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * Reception arrivals (phase 1A) and the desk additions of phase 1B (walk-in, walk-in undo, card note). Every response is
 * {@code Cache-Control: no-store}; the arrival endpoints ignore a request body. No response of this controller carries an
 * access-link code (A-44).
 */
@RestController
public class ArrivalController {

    private final ArrivalService arrivals;
    private final AuditService audit;
    private final ActorResolver actors;
    private final AppointmentService appointmentService;

    private final com.aftercare.aftercareapi.Services.RestrictionGuard guard;

    public ArrivalController(ArrivalService arrivals, AuditService audit, ActorResolver actors,
                             AppointmentService appointmentService, com.aftercare.aftercareapi.Services.RestrictionGuard guard) {
        this.guard = guard;
        this.appointmentService = appointmentService;
        this.arrivals = arrivals;
        this.audit = audit;
        this.actors = actors;
    }

    @GetMapping("/api/appointments/arrivals")
    public ResponseEntity<ArrivalsDTO> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @AuthenticationPrincipal Jwt jwt) {
        ArrivalsDTO dto = arrivals.list(date);
        List<Long> patientIds = dto.rows().stream().map(r -> r.patient().id()).distinct().toList();
        audit.recordListView(actors.from(jwt), patientIds, "list=arrivals");
        return noStore(dto);
    }

    @PostMapping("/api/appointments/{id:\\d+}/arrival")
    public ResponseEntity<ArrivalRowDTO> arrive(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return noStore(arrivals.arrive(id, actors.from(jwt)));
    }

    @DeleteMapping("/api/appointments/{id:\\d+}/arrival")
    public ResponseEntity<ArrivalRowDTO> undo(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return noStore(arrivals.undo(id, actors.from(jwt)));
    }

    @PostMapping("/api/appointments/walk-in")
    public ResponseEntity<ArrivalRowDTO> walkIn(@Valid @RequestBody WalkInRequest request, @AuthenticationPrincipal Jwt jwt) {
        guard.require(request.patientId(), com.aftercare.aftercareapi.Enums.RestrictedSection.APPOINTMENTS); // PRIV-A-07: id in the body
        Long id = appointmentService.createWalkIn(request, actors.from(jwt));
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(arrivals.rowFor(id));
    }

    @PostMapping("/api/appointments/{id:\\d+}/walk-in/undo")
    public ResponseEntity<WalkInUndoResponse> undoWalkIn(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return noStore(new WalkInUndoResponse(appointmentService.undoWalkIn(id, actors.from(jwt))));
    }

    @PutMapping("/api/appointments/{id:\\d+}/card-note")
    public ResponseEntity<ArrivalRowDTO> cardNote(@PathVariable Long id, @RequestBody CardNoteRequest request,
                                                  @AuthenticationPrincipal Jwt jwt) {
        appointmentService.setCardNote(id, request.note(), actors.from(jwt));
        return noStore(arrivals.rowFor(id));
    }

    private static <T> ResponseEntity<T> noStore(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
