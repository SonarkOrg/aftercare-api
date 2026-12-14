package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AppointmentStatus;
import com.aftercare.aftercareapi.Models.Dto.AppointmentDTO;
import com.aftercare.aftercareapi.Models.Dto.AppointmentDetailDTO;
import com.aftercare.aftercareapi.Models.Dto.AppointmentMetricsDTO;
import com.aftercare.aftercareapi.Models.Dto.AppointmentStatusRequest;
import com.aftercare.aftercareapi.Models.Dto.AppointmentWithCodeDTO;
import com.aftercare.aftercareapi.Models.Dto.CreateAppointmentRequest;
import com.aftercare.aftercareapi.Models.Dto.UpdateAppointmentRequest;
import com.aftercare.aftercareapi.Models.Dto.NotificationDTO;
import com.aftercare.aftercareapi.Models.Dto.SendLinkRequest;
import com.aftercare.aftercareapi.Services.ActorResolver;
import com.aftercare.aftercareapi.Services.AppointmentService;
import com.aftercare.aftercareapi.Services.AuditService;
import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Services.notifications.NotificationService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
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

@RestController
public class AppointmentController {

    private final AppointmentService appointmentService;
    private final NotificationService notifications;
    private final ActorResolver actors;
    private final AuditService audit;

    private final com.aftercare.aftercareapi.Services.RestrictionGuard guard;

    public AppointmentController(AppointmentService appointmentService, NotificationService notifications,
                                 ActorResolver actors, AuditService audit, com.aftercare.aftercareapi.Services.RestrictionGuard guard) {
        this.guard = guard;
        this.audit = audit;
        this.appointmentService = appointmentService;
        this.notifications = notifications;
        this.actors = actors;
    }

    @PostMapping("/api/appointments")
    public ResponseEntity<AppointmentWithCodeDTO> create(@Valid @RequestBody CreateAppointmentRequest request,
                                                         @AuthenticationPrincipal Jwt jwt) {
        // PRIV-A-07: the patient id is in the body, so the interceptor cannot see it
        guard.require(request.patientId(), com.aftercare.aftercareapi.Enums.RestrictedSection.APPOINTMENTS);
        return ResponseEntity.status(HttpStatus.CREATED).body(appointmentService.create(request, jwt.getSubject()));
    }

    @GetMapping("/api/appointments")
    public List<AppointmentDTO> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(name = "status", required = false) List<AppointmentStatus> status,
            @AuthenticationPrincipal Jwt jwt) {
        List<AppointmentDTO> out = appointmentService.list(from, to, status);
        auditList(out, jwt);
        return out;
    }

    @GetMapping("/api/appointments/metrics")
    public AppointmentMetricsDTO metrics(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return appointmentService.metrics(from, to);
    }

    @GetMapping("/api/appointments/{id:\\d+}")
    public AppointmentDetailDTO detail(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        AppointmentDetailDTO out = appointmentService.detail(id);
        audit.recordAccess(actors.from(jwt), AuditAction.APPOINTMENT_VIEWED, out.patientId(), AuditResource.APPOINTMENT, out.id(),
                out.intakeRedacted() ? "intake=redacted" : "intake");
        return out;
    }

    @PutMapping("/api/appointments/{id:\\d+}")
    public AppointmentDTO update(@PathVariable Long id, @Valid @RequestBody UpdateAppointmentRequest request,
                                 @AuthenticationPrincipal Jwt jwt) {
        return appointmentService.update(id, request, jwt.getSubject());
    }

    @DeleteMapping("/api/appointments/{id:\\d+}")
    public ResponseEntity<Void> delete(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        appointmentService.delete(id, jwt.getSubject());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/appointments/{id:\\d+}/access-code")
    public AppointmentWithCodeDTO regenerate(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return appointmentService.regenerateCode(id, actors.from(jwt));
    }

    @PostMapping("/api/appointments/{id:\\d+}/access-code/copied")
    public ResponseEntity<Void> codeCopied(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        appointmentService.recordCodeCopied(id, actors.from(jwt));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/appointments/{id:\\d+}/send-link")
    public ResponseEntity<NotificationDTO> sendLink(@PathVariable Long id,
                                                    @RequestBody(required = false) SendLinkRequest body,
                                                    @AuthenticationPrincipal Jwt jwt) {
        appointmentService.requireQuestionnaire(id); // 404 first, then 409 for a walk-in without a questionnaire
        return ResponseEntity.accepted().body(notifications.sendAppointmentLink(id, body == null ? null : body.channel(), actors.from(jwt)));
    }

    @PostMapping("/api/appointments/{id:\\d+}/review")
    public AppointmentDTO review(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return appointmentService.review(id, jwt.getSubject());
    }

    @PostMapping("/api/appointments/{id:\\d+}/status")
    public AppointmentDTO status(@PathVariable Long id, @Valid @RequestBody AppointmentStatusRequest request,
                                 @AuthenticationPrincipal Jwt jwt) {
        return appointmentService.changeStatus(id, request.status(), jwt.getSubject());
    }

    @GetMapping("/api/patients/{patientId:\\d+}/appointments")
    public List<AppointmentDTO> forPatient(@PathVariable Long patientId, @AuthenticationPrincipal Jwt jwt) {
        List<AppointmentDTO> out = appointmentService.listForPatient(patientId);
        // the patient is known even when the list is empty, so the view is logged for this patient
        audit.recordListView(actors.from(jwt), List.of(patientId), "list=schedule");
        return out;
    }

    /** After the read returned, never inside its transaction; once per patient per actor per business day. */
    private void auditList(List<AppointmentDTO> out, Jwt jwt) {
        audit.recordListView(actors.from(jwt), out.stream().map(AppointmentDTO::patientId).distinct().toList(), "list=schedule");
    }
}
