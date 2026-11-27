package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Models.Dto.ArrivalRowDTO;
import com.aftercare.aftercareapi.Models.Dto.ArrivalsDTO;
import com.aftercare.aftercareapi.Services.ActorResolver;
import com.aftercare.aftercareapi.Services.ArrivalService;
import com.aftercare.aftercareapi.Services.AuditService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/** Reception arrivals (phase 1A). Every response is {@code Cache-Control: no-store}; a request body is ignored. */
@RestController
public class ArrivalController {

    private final ArrivalService arrivals;
    private final AuditService audit;
    private final ActorResolver actors;

    public ArrivalController(ArrivalService arrivals, AuditService audit, ActorResolver actors) {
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

    private static <T> ResponseEntity<T> noStore(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
