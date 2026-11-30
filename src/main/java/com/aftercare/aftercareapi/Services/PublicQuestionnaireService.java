package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.AccessLinkKind;
import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Models.Appointment;
import com.aftercare.aftercareapi.Models.AppointmentIntake;
import com.aftercare.aftercareapi.Models.CheckIn;
import com.aftercare.aftercareapi.Models.Dto.PublicSessionDTO;
import com.aftercare.aftercareapi.Models.Dto.PublicSubmitResultDTO;
import com.aftercare.aftercareapi.Models.FollowUp;
import com.aftercare.aftercareapi.Models.PatientAccessLink;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Patient-facing questionnaire flow behind /api/public/q/{code}. Never logs codes or request paths. */
@Service
public class PublicQuestionnaireService {

    private final AccessLinkService accessLinkService;
    private final CheckInService checkInService;
    private final AppointmentService appointmentService;
    private final ObjectMapper mapper;
    private final AuditService audit;
    private final Clock clock;

    public PublicQuestionnaireService(AccessLinkService accessLinkService, CheckInService checkInService,
                                      AppointmentService appointmentService, ObjectMapper mapper, AuditService audit,
                                      Clock clock) {
        this.audit = audit;
        this.accessLinkService = accessLinkService;
        this.checkInService = checkInService;
        this.appointmentService = appointmentService;
        this.mapper = mapper;
        this.clock = clock;
    }

    /** Not read-only: the PRIV-A-02 link-open row is written in this same transaction (no second connection). */
    @Transactional
    public PublicSessionDTO get(String code) {
        PatientAccessLink link = usableLink(code);
        // actor patient:link:{id}; throttled to one row per link per 5 minutes so a link scanner cannot flood the log
        audit.recordLinkEvent(link.getId(), AuditAction.LINK_OPENED, patientIdOf(link), AuditResource.ACCESS_LINK, null, true);
        if (link.getKind() == AccessLinkKind.FOLLOW_UP) {
            FollowUp f = link.getFollowUp();
            return new PublicSessionDTO("FOLLOW_UP_CHECKIN", checkInService.existsToday(f),
                    questionnaire(f.getQuestionnaire().getFhirJson()),
                    new PublicSessionDTO.CheckInInfo(LocalDate.now(clock), f.getEndDate()), null,
                    accessLinkService.messagesEnabled(link));
        }
        Appointment a = link.getAppointment();
        return new PublicSessionDTO("APPOINTMENT_INTAKE", appointmentService.hasIntake(a.getId()),
                questionnaire(a.getQuestionnaire().getFhirJson()), null,
                new PublicSessionDTO.AppointmentInfo(a.getType(),
                        LocalDateTime.ofInstant(a.getScheduledAt(), clock.getZone()), a.getDurationMinutes(), a.getLocation()),
                accessLinkService.messagesEnabled(link));
    }

    @Transactional
    public PublicSubmitResultDTO submit(String code, JsonNode body) {
        PatientAccessLink link = usableLink(code);
        PublicSubmitResultDTO out;
        if (link.getKind() == AccessLinkKind.FOLLOW_UP) {
            CheckIn c = checkInService.submit(link.getFollowUp(), body);
            out = new PublicSubmitResultDTO("FOLLOW_UP_CHECKIN", c.getSubmittedAt(), c.getCheckInDate());
        } else {
            AppointmentIntake i = appointmentService.submitIntake(link.getAppointment(), body);
            out = new PublicSubmitResultDTO("APPOINTMENT_INTAKE", i.getSubmittedAt(), null);
        }
        // a submission is a state change and is rare (the second one is refused), so it is never throttled
        audit.recordLinkEvent(link.getId(), AuditAction.LINK_SUBMITTED, patientIdOf(link), AuditResource.ACCESS_LINK,
                link.getKind() == AccessLinkKind.FOLLOW_UP ? "kind=follow-up" : "kind=appointment", false);
        return out;
    }

    private static Long patientIdOf(PatientAccessLink link) {
        return link.getFollowUp() != null ? link.getFollowUp().getPatient().getId() : link.getAppointment().getPatient().getId();
    }

    private PatientAccessLink usableLink(String code) {
        return accessLinkService.usableLink(code);
    }

    private JsonNode questionnaire(String json) {
        try {
            return mapper.readTree(json);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored questionnaire is not valid JSON", e);
        }
    }
}
