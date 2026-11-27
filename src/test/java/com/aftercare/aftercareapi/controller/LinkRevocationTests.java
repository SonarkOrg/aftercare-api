package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.Services.notifications.NotificationDispatcher;
import com.aftercare.aftercareapi.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** PRIV-A-06: revoke patient links without reissue (follow-up, appointment, whole patient). */
class LinkRevocationTests extends IntegrationTest {

    @Autowired NotificationDispatcher dispatcher;

    private MvcResult publicGet(String code, String suffix) throws Exception {
        return mockMvc.perform(get("/api/public/q/" + code + suffix)).andReturn();
    }

    private int revoked(MvcResult r) throws Exception {
        assertEquals(200, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        return json(r).get("revoked").asInt();
    }

    private String statusOf(long outboxId) {
        return jdbc.queryForObject("select status from notification_outbox where id = ?", String.class, outboxId);
    }

    @Test
    void revokingAFollowUpLinkKillsItWithTheSame404AsAnUnknownCode() throws Exception {
        long p = newPatient();
        JsonNode f = newFollowUp(p, "VISCERAL_SURGERY", "2026-10-13", null);
        long fid = f.get("followUp").get("id").asLong();
        String code = f.get("accessCode").asText();
        assertEquals(200, publicGet(code, "").getResponse().getStatus());

        assertEquals(1, revoked(call(post("/api/follow-ups/" + fid + "/access-code/revoke"))));

        MvcResult revokedAnswer = publicGet(code, "");
        MvcResult unknownAnswer = publicGet("A".repeat(43), "");
        assertEquals(404, revokedAnswer.getResponse().getStatus());
        assertEquals(unknownAnswer.getResponse().getContentAsString(), revokedAnswer.getResponse().getContentAsString(),
                "a revoked code must be indistinguishable from an unknown one");
        assertEquals(404, publicGet(code, "/messages").getResponse().getStatus());
        assertEquals(404, publicGet(code, "/messages/unread-count").getResponse().getStatus());

        assertEquals(0, revoked(call(post("/api/follow-ups/" + fid + "/access-code/revoke"))), "idempotent");

        assertEquals(1, auditCount(p, "ACCESS_LINK_REVOKED"));
        Map<String, Object> row = jdbc.queryForList("select resource_type, resource_id, detail from audit_events "
                + "where patient_id = ? and action = 'ACCESS_LINK_REVOKED'", p).get(0);
        assertEquals("ACCESS_LINK", row.get("resource_type"));
        assertEquals("scope=target", row.get("detail"));
        assertFalse(row.toString().contains(code), "the code never reaches the audit log");
    }

    @Test
    void receptionRevokesAnAppointmentLinkAndItsPendingNotificationsAreCancelled() throws Exception {
        long p = newPatient();
        JsonNode created = newAppointment(p, "GENERAL_CONSULT", "ORTHOPEDIC_SURGERY", "2026-10-20T09:00:00");
        long appt = created.get("appointment").get("id").asLong();
        String code = created.get("accessCode").asText();
        Instant due = Instant.parse("2026-10-14T11:00:00Z");
        long reminder = insertOutbox(p, "APPOINTMENT_REMINDER", "PENDING", true, due, null, appt, "zzz-test-rev-" + uniqueSuffix());
        long other = insertOutbox(p, "APPOINTMENT_REMINDER", "PENDING", true, due, null, appt + 100000, "zzz-test-rev-" + uniqueSuffix());
        long sent = insertOutbox(p, "APPOINTMENT_LINK", "SENT", true, due, null, appt, "zzz-test-rev-" + uniqueSuffix());

        assertEquals(1, revoked(as(asRole(AccessRole.RECEPTION), post("/api/appointments/" + appt + "/access-code/revoke"))));

        assertEquals("CANCELLED", statusOf(reminder));
        assertEquals("LINK_UNAVAILABLE", jdbc.queryForObject("select last_error from notification_outbox where id = ?", String.class, reminder));
        assertEquals("PENDING", statusOf(other), "another appointment's row is untouched");
        assertEquals("SENT", statusOf(sent), "a finished row is not rewritten");
        dispatcher.runOnce();
        assertEquals("CANCELLED", statusOf(reminder), "the dispatcher sends nothing for it");
        assertEquals(404, publicGet(code, "").getResponse().getStatus());
        jdbc.update("delete from notification_outbox where id = ?", other);
    }

    @Test
    void revokeAllForAPatientCoversFollowUpAndAppointmentLinksAndWritesOneTimelineRow() throws Exception {
        long p = newPatient();
        JsonNode f = newFollowUp(p, "VISCERAL_SURGERY", "2026-10-13", null);
        String c1 = f.get("accessCode").asText();
        String c2 = newAppointment(p, "GENERAL_CONSULT", "ORTHOPEDIC_SURGERY", "2026-10-20T09:00:00").get("accessCode").asText();
        String c3 = newAppointment(p, "GENERAL_CONSULT", "ORTHOPEDIC_SURGERY", "2026-10-21T09:00:00").get("accessCode").asText();
        long otherPatient = newPatient();
        String stranger = newFollowUp(otherPatient, "VISCERAL_SURGERY", "2026-10-13", null).get("accessCode").asText();
        long reminder = insertOutbox(p, "CHECKIN_REMINDER", "PENDING", true, Instant.parse("2026-10-14T11:00:00Z"),
                f.get("followUp").get("id").asLong(), null, "zzz-test-rev-" + uniqueSuffix());

        assertTrue(call(get("/api/patients/" + p + "/messages")).getResponse().getContentAsString().contains("\"messagingOpen\":true"));
        assertEquals(3, revoked(as(asRole(AccessRole.RECEPTION), post("/api/patients/" + p + "/access-links/revoke"))));

        for (String c : List.of(c1, c2, c3)) {
            assertEquals(404, publicGet(c, "").getResponse().getStatus());
        }
        assertEquals(200, publicGet(stranger, "").getResponse().getStatus(), "another patient's link still works");
        assertEquals("CANCELLED", statusOf(reminder));
        assertTrue(call(get("/api/patients/" + p + "/messages")).getResponse().getContentAsString().contains("\"messagingOpen\":false"),
                "the thread is closed when the revoked links were the only usable ones");

        List<Map<String, Object>> rows = jdbc.queryForList("select detail from audit_events where patient_id = ? and action = 'ACCESS_LINK_REVOKED'", p);
        assertEquals(3, rows.size());
        rows.forEach(r -> assertEquals("scope=patient", r.get("detail")));
        JsonNode timeline = json(call(get("/api/patients/" + p + "/timeline").param("size", "100"))).get("items");
        int count = 0;
        for (JsonNode i : timeline) {
            if ("ACCESS_LINK_REVOKED".equals(i.get("kind").asText())) {
                count++;
                assertEquals("Lien du patient révoqué", i.get("summaryFr").asText());
                assertEquals("Patient link revoked", i.get("summary").asText());
            }
        }
        assertEquals(1, count);
        assertEquals(0, revoked(call(post("/api/patients/" + p + "/access-links/revoke"))));
        assertEquals(3, auditCount(p, "ACCESS_LINK_REVOKED"), "a second call writes nothing");
    }

    @Test
    void unknownTargetsAnswer404AndReceptionCannotRevokeAFollowUpLink() throws Exception {
        assertEquals(404, call(post("/api/follow-ups/999999/access-code/revoke")).getResponse().getStatus());
        assertEquals(404, call(post("/api/appointments/999999/access-code/revoke")).getResponse().getStatus());
        assertEquals(404, call(post("/api/patients/999999/access-links/revoke")).getResponse().getStatus());
        long p = newPatient();
        long fid = newFollowUp(p, "VISCERAL_SURGERY", "2026-10-13", null).get("followUp").get("id").asLong();
        MvcResult denied = as(asRole(AccessRole.RECEPTION), post("/api/follow-ups/" + fid + "/access-code/revoke"));
        assertEquals(403, denied.getResponse().getStatus());
        assertTrue(denied.getResponse().getContentAsString().contains("FORBIDDEN"));
        assertEquals(0, auditCount(p, "ACCESS_LINK_REVOKED"));
    }

    @Test
    void sendLinkAfterARevokeMintsNoNewCode() throws Exception {
        settings(true, false);
        long p = newPatient();
        consent(p, "GRANTED", "EMAIL", "FR");
        JsonNode f = newFollowUp(p, "VISCERAL_SURGERY", "2026-10-13", null);
        long fid = f.get("followUp").get("id").asLong();
        assertEquals(1, revoked(call(post("/api/follow-ups/" + fid + "/access-code/revoke"))));

        MvcResult r = call(post("/api/follow-ups/" + fid + "/send-link"));
        assertEquals(409, r.getResponse().getStatus());
        assertTrue(r.getResponse().getContentAsString().contains("LINK_UNAVAILABLE"));
        long live = jdbc.queryForObject("select count(*) from patient_access_links where follow_up_id = ? and revoked_at is null", Long.class, fid);
        assertEquals(0, live, "no new code is minted");
    }
}
