package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.ActivityKind;
import com.aftercare.aftercareapi.Enums.ActorType;
import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Enums.NotificationTemplate;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Exceptions.Patients.PatientNotFoundException;
import com.aftercare.aftercareapi.Models.Appointment;
import com.aftercare.aftercareapi.Models.Dto.RevokedLinksDTO;
import com.aftercare.aftercareapi.Models.FollowUp;
import com.aftercare.aftercareapi.Models.PatientAccessLink;
import com.aftercare.aftercareapi.Repositories.AppointmentRepository;
import com.aftercare.aftercareapi.Repositories.FollowUpRepository;
import com.aftercare.aftercareapi.Repositories.NotificationOutboxRepository;
import com.aftercare.aftercareapi.Repositories.PatientAccessLinkRepository;
import com.aftercare.aftercareapi.Repositories.PatientRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Staff action "revoke without reissue" (PRIV-A-06): kills the live links of a follow-up, an appointment or a patient at
 * once, cancels the pending link notifications that would have carried them, writes one audit row per link (resource id
 * = link id, never the code) and one timeline row per request. Idempotent: a second call revokes 0.
 */
@Service
public class LinkRevocationService {

    private static final Logger log = LoggerFactory.getLogger(LinkRevocationService.class);

    private static final List<NotificationTemplate> FOLLOW_UP_TEMPLATES =
            List.of(NotificationTemplate.FOLLOW_UP_LINK, NotificationTemplate.CHECKIN_REMINDER);
    private static final List<NotificationTemplate> APPOINTMENT_TEMPLATES =
            List.of(NotificationTemplate.APPOINTMENT_LINK, NotificationTemplate.APPOINTMENT_REMINDER);
    private static final List<NotificationTemplate> ALL_LINK_TEMPLATES =
            List.of(NotificationTemplate.FOLLOW_UP_LINK, NotificationTemplate.CHECKIN_REMINDER,
                    NotificationTemplate.APPOINTMENT_LINK, NotificationTemplate.APPOINTMENT_REMINDER);

    private final PatientAccessLinkRepository links;
    private final FollowUpRepository followUps;
    private final AppointmentRepository appointments;
    private final PatientRepository patients;
    private final NotificationOutboxRepository outbox;
    private final AuditService audit;
    private final ActivityService activity;
    private final ActorResolver actors;
    private final Clock clock;

    public LinkRevocationService(PatientAccessLinkRepository links, FollowUpRepository followUps,
                                 AppointmentRepository appointments, PatientRepository patients,
                                 NotificationOutboxRepository outbox, AuditService audit, ActivityService activity,
                                 ActorResolver actors, Clock clock) {
        this.links = links;
        this.followUps = followUps;
        this.appointments = appointments;
        this.patients = patients;
        this.outbox = outbox;
        this.audit = audit;
        this.activity = activity;
        this.actors = actors;
        this.clock = clock;
    }

    @Transactional
    public RevokedLinksDTO revokeForFollowUp(Long id, Actor actor) {
        FollowUp f = followUps.findByIdForUpdate(id).orElseThrow(() -> ApiException.notFound("Follow-up not found"));
        Long patientId = f.getPatient().getId();
        Instant now = Instant.now(clock);
        int n = revokeAll(links.findByFollowUpIdAndRevokedAtIsNull(id), now, actor, patientId, "scope=target");
        outbox.cancelPendingForFollowUp(id, FOLLOW_UP_TEMPLATES, now);
        timeline(n, patientId, id, now, actor);
        log.info("Revoked {} link(s) of follow-up {}", n, id);
        return new RevokedLinksDTO(n);
    }

    @Transactional
    public RevokedLinksDTO revokeForAppointment(Long id, Actor actor) {
        Appointment a = appointments.findByIdForUpdate(id).orElseThrow(() -> ApiException.notFound("Appointment not found"));
        Long patientId = a.getPatient().getId();
        Instant now = Instant.now(clock);
        int n = revokeAll(links.findByAppointmentIdAndRevokedAtIsNull(id), now, actor, patientId, "scope=target");
        outbox.cancelPendingForAppointment(id, APPOINTMENT_TEMPLATES, now);
        timeline(n, patientId, id, now, actor);
        log.info("Revoked {} link(s) of appointment {}", n, id);
        return new RevokedLinksDTO(n);
    }

    @Transactional
    public RevokedLinksDTO revokeAllForPatient(Long patientId, Actor actor) {
        if (!patients.existsById(patientId)) {
            throw new PatientNotFoundException();
        }
        Instant now = Instant.now(clock);
        int n = revokeAll(links.findActiveForPatient(patientId), now, actor, patientId, "scope=patient");
        outbox.cancelPendingLinksForPatient(patientId, ALL_LINK_TEMPLATES, now);
        timeline(n, patientId, null, now, actor);
        log.info("Revoked {} link(s) of patient {}", n, patientId);
        return new RevokedLinksDTO(n);
    }

    private int revokeAll(List<PatientAccessLink> live, Instant now, Actor actor, Long patientId, String detail) {
        for (PatientAccessLink l : live) {
            l.setRevokedAt(now);
        }
        links.saveAll(live);
        links.flush();
        for (PatientAccessLink l : live) {
            audit.recordChange(actor, AuditAction.ACCESS_LINK_REVOKED, patientId, AuditResource.ACCESS_LINK, l.getId(), detail);
        }
        return live.size();
    }

    private void timeline(int revoked, Long patientId, Long refId, Instant now, Actor actor) {
        if (revoked == 0) {
            return;
        }
        activity.record(patientId, ActivityKind.ACCESS_LINK_REVOKED, now, ActorType.STAFF, actor.sub(), actor.name(), refId, null,
                "Patient link revoked", ActivityTexts.accessLinkRevoked());
    }
}
