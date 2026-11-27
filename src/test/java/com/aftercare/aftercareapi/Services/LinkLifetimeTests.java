package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.AppointmentStatus;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Models.Appointment;
import com.aftercare.aftercareapi.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.time.Instant;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** D16: the questionnaire link lives until midnight of the appointment day, the message thread through it closes at the start. */
class LinkLifetimeTests extends IntegrationTest {

    private static final ZoneId TORONTO = ZoneId.of("America/Toronto");
    /** 08:00 Toronto (EDT) on 2026-10-16. */
    private static final Instant START = Instant.parse("2026-10-16T12:00:00Z");
    private static final String LOCAL = "2026-10-16T08:00:00";

    @Autowired
    AccessLinkService accessLinks;

    private static Appointment appt(AppointmentStatus status, Instant at) {
        return Appointment.builder().status(status).scheduledAt(at).build();
    }

    @Test
    void theRuleAtTheBoundaries() {
        Appointment a = appt(AppointmentStatus.SCHEDULED, START);
        assertTrue(AppointmentService.linkUsable(a, START.minusSeconds(1), TORONTO));
        assertTrue(AppointmentService.linkUsable(a, START, TORONTO));
        assertTrue(AppointmentService.linkUsable(a, START.plusSeconds(3600), TORONTO));
        assertTrue(AppointmentService.linkUsable(a, Instant.parse("2026-10-17T03:59:59Z"), TORONTO));
        assertFalse(AppointmentService.linkUsable(a, Instant.parse("2026-10-17T04:00:00Z"), TORONTO));
        // an appointment before midnight UTC but after midnight Toronto belongs to the Toronto day
        Appointment late = appt(AppointmentStatus.READY, Instant.parse("2026-10-17T04:30:00Z")); // 00:30 on the 17th in Toronto
        assertTrue(AppointmentService.linkUsable(late, Instant.parse("2026-10-18T03:59:59Z"), TORONTO));
        assertFalse(AppointmentService.linkUsable(late, Instant.parse("2026-10-18T04:00:00Z"), TORONTO));
        Appointment lateEvening = appt(AppointmentStatus.READY, Instant.parse("2026-10-17T03:30:00Z")); // 23:30 on the 16th
        assertFalse(AppointmentService.linkUsable(lateEvening, Instant.parse("2026-10-17T04:00:00Z"), TORONTO));
        // the day after a DST end is 25 hours long: midnight is 05:00Z, not 04:00Z
        Appointment dst = appt(AppointmentStatus.NEEDS_REVIEW, Instant.parse("2026-11-01T14:00:00Z"));
        assertTrue(AppointmentService.linkUsable(dst, Instant.parse("2026-11-02T04:30:00Z"), TORONTO));
        assertFalse(AppointmentService.linkUsable(dst, Instant.parse("2026-11-02T05:00:00Z"), TORONTO));
        for (AppointmentStatus closed : new AppointmentStatus[]{AppointmentStatus.CANCELLED, AppointmentStatus.COMPLETED, AppointmentStatus.NO_SHOW}) {
            assertFalse(AppointmentService.linkUsable(appt(closed, START), START.minusSeconds(3600), TORONTO), closed.name());
            assertFalse(AppointmentService.threadOpenViaLink(appt(closed, START), START.minusSeconds(3600)), closed.name());
        }
    }

    @Test
    void theThreadRuleIsTheOldStartTimeRule() {
        Appointment a = appt(AppointmentStatus.SCHEDULED, START);
        assertTrue(AppointmentService.threadOpenViaLink(a, START.minusSeconds(1)));
        assertFalse(AppointmentService.threadOpenViaLink(a, START));
        assertFalse(AppointmentService.threadOpenViaLink(a, START.plusSeconds(3600)));
    }

    @Test
    void theQuestionnaireLinkWorksUntilMidnightAndTheThreadClosesAtTheStart() throws Exception {
        long p = newPatient();
        JsonNode a = newAppointment(p, "GENERAL_CONSULT", "ORTHOPEDIC_SURGERY", LOCAL);
        String code = a.get("accessCode").asText();
        long id = a.get("appointment").get("id").asLong();

        clock.set(START.minusSeconds(60));
        assertEquals(200, mockMvc.perform(get("/api/public/q/" + code)).andReturn().getResponse().getStatus());
        JsonNode open = json(call(get("/api/patients/" + p + "/messages")));
        assertTrue(open.get("messagingOpen").asBoolean());
        assertEquals(START, Instant.parse(open.get("messagingOpenUntil").asText()));
        assertDoesNotThrow(() -> accessLinks.usableThreadLink(code));

        clock.set(START.plusSeconds(3600)); // scheduledAt + 1 h, same business day
        assertEquals(200, mockMvc.perform(get("/api/public/q/" + code)).andReturn().getResponse().getStatus(), "questionnaire still usable");
        assertFalse(json(call(get("/api/patients/" + p + "/messages"))).get("messagingOpen").asBoolean(), "thread closed from the start time");
        ApiException closed = assertThrows(ApiException.class, () -> accessLinks.usableThreadLink(code));
        assertEquals(404, closed.getStatus().value());
        assertDoesNotThrow(() -> accessLinks.usableLink(code));

        clock.set(Instant.parse("2026-10-17T04:00:00Z")); // 00:00 the next day
        assertEquals(404, mockMvc.perform(get("/api/public/q/" + code)).andReturn().getResponse().getStatus());
        assertThrows(ApiException.class, () -> accessLinks.usableLink(code));
        assertEquals(1, liveLinks(id));
    }

    @Test
    void thePublicThreadThroughAnAppointmentLinkClosesAtTheStartTime() throws Exception {
        JsonNode a = newAppointment(newPatient(), "GENERAL_CONSULT", "ORTHOPEDIC_SURGERY", LOCAL);
        String code = a.get("accessCode").asText();
        String send = "{\"body\":\"Message de test fictif\"}";
        String read = "{\"upToId\":1}";

        clock.set(START.minusSeconds(60));
        assertEquals(200, mockMvc.perform(get("/api/public/q/" + code + "/messages")).andReturn().getResponse().getStatus());
        assertEquals(201, mockMvc.perform(post("/api/public/q/" + code + "/messages").contentType(MediaType.APPLICATION_JSON)
                .content(send)).andReturn().getResponse().getStatus());

        clock.set(START.plusSeconds(3600)); // questionnaire still usable, thread closed
        assertEquals(200, mockMvc.perform(get("/api/public/q/" + code)).andReturn().getResponse().getStatus());
        assertEquals(404, mockMvc.perform(get("/api/public/q/" + code + "/messages")).andReturn().getResponse().getStatus());
        assertEquals(404, mockMvc.perform(post("/api/public/q/" + code + "/messages").contentType(MediaType.APPLICATION_JSON)
                .content(send)).andReturn().getResponse().getStatus());
        assertEquals(404, mockMvc.perform(post("/api/public/q/" + code + "/messages/read").contentType(MediaType.APPLICATION_JSON)
                .content(read)).andReturn().getResponse().getStatus());
    }

    private long liveLinks(long appointmentId) {
        return jdbc.queryForObject("select count(*) from patient_access_links where appointment_id = ? and revoked_at is null", Long.class, appointmentId);
    }

    @Test
    void aCancelledAppointmentsLinkIsUnusableAtOnce() throws Exception {
        JsonNode a = newAppointment(newPatient(), "GENERAL_CONSULT", "ORTHOPEDIC_SURGERY", LOCAL);
        String code = a.get("accessCode").asText();
        long id = a.get("appointment").get("id").asLong();
        clock.set(START.minusSeconds(3600));
        assertEquals(200, mockMvc.perform(get("/api/public/q/" + code)).andReturn().getResponse().getStatus());
        assertEquals(200, call(post("/api/appointments/" + id + "/status").contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CANCELLED\"}")).getResponse().getStatus());
        assertEquals(404, mockMvc.perform(get("/api/public/q/" + code)).andReturn().getResponse().getStatus());
    }

    @Test
    void regeneratingAfterTheStartTimeOnTheSameDayIsAllowedButNotTheNextDay() throws Exception {
        JsonNode a = newAppointment(newPatient(), "GENERAL_CONSULT", "ORTHOPEDIC_SURGERY", LOCAL);
        long id = a.get("appointment").get("id").asLong();
        clock.set(START.plusSeconds(1800));
        assertEquals(200, call(post("/api/appointments/" + id + "/access-code")).getResponse().getStatus());
        clock.set(Instant.parse("2026-10-17T04:00:00Z"));
        assertEquals(409, call(post("/api/appointments/" + id + "/access-code")).getResponse().getStatus());
    }

    @Test
    void sendLinkFollowsTheSameLifetime() throws Exception {
        long p = newPatient();
        JsonNode a = newAppointment(p, "GENERAL_CONSULT", "ORTHOPEDIC_SURGERY", LOCAL);
        long id = a.get("appointment").get("id").asLong();
        settings(true, true);
        consent(p, "GRANTED", "EMAIL", "FR");
        clock.set(START.plusSeconds(3600));
        assertEquals(202, call(post("/api/appointments/" + id + "/send-link").contentType(MediaType.APPLICATION_JSON).content("{}")).getResponse().getStatus());
        clock.set(Instant.parse("2026-10-17T04:00:00Z"));
        assertEquals(409, call(post("/api/appointments/" + id + "/send-link").contentType(MediaType.APPLICATION_JSON).content("{}")).getResponse().getStatus());
    }
}
