package com.aftercare.aftercareapi.Services.notifications;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** PRIV-A-17b: the clinic chooses NEUTRAL (default) or STANDARD wording; it is read at send time. */
@Import(RecordingSenders.class)
class MessageWordingTests extends IntegrationTest {

    private static final String NOTIF = """
            {"emailEnabled":true,"smsEnabled":true,"checkInReminderEnabled":false,"checkInReminderTime":"17:30",
             "appointmentReminderEnabled":false,"appointmentReminderHours":48,"missedCheckInEnabled":true,"missedCheckInCutoff":"21:15"%s}""";

    @Autowired NotificationDispatcher dispatcher;
    @Autowired @Qualifier("recordingEmailSender") RecordingSenders.Recording email;
    @Autowired @Qualifier("recordingSmsSender") RecordingSenders.Recording sms;

    @BeforeEach
    void clean() {
        jdbc.update("delete from notification_outbox");
        jdbc.update("update follow_ups set status = 'CLOSED', closed_at = ? where status = 'ACTIVE'", java.sql.Timestamp.from(Instant.parse("2026-01-01T00:00:00Z")));
        email.reset();
        sms.reset();
    }

    private MvcResult putNotifications(String extra) throws Exception {
        return as(asRole(AccessRole.ADMIN), put("/api/settings/notifications").contentType(MediaType.APPLICATION_JSON).content(NOTIF.formatted(extra)));
    }

    @Test
    void theDefaultIsNeutralAndTheValueIsValidated() throws Exception {
        JsonNode s = json(as(asRole(AccessRole.ADMIN), get("/api/settings/notifications")));
        assertEquals("NEUTRAL", s.get("messageWording").asText());
        MvcResult standard = putNotifications(",\"messageWording\":\"STANDARD\"");
        assertEquals(200, standard.getResponse().getStatus(), standard.getResponse().getContentAsString());
        assertEquals("STANDARD", json(standard).get("messageWording").asText());
        String detail = jdbc.queryForList("select detail from audit_events where action = 'NOTIFICATION_SETTINGS_UPDATED' order by id desc", String.class).get(0);
        assertTrue(detail.contains("messageWording=NEUTRAL->STANDARD"), detail);
        assertEquals(400, putNotifications(",\"messageWording\":\"LOUD\"").getResponse().getStatus());
        MvcResult missing = putNotifications("");
        assertEquals(400, missing.getResponse().getStatus());
        assertTrue(json(missing).get("fieldErrors").has("messageWording"));
        assertEquals("STANDARD", json(as(asRole(AccessRole.ADMIN), get("/api/settings/notifications"))).get("messageWording").asText(), "a refused save changes nothing");
        assertEquals(403, as(asRole(AccessRole.NURSE), put("/api/settings/notifications").contentType(MediaType.APPLICATION_JSON)
                .content(NOTIF.formatted(",\"messageWording\":\"NEUTRAL\""))).getResponse().getStatus());
    }

    private long queuedLink() throws Exception {
        settings(true, true);
        long p = newPatient();
        consent(p, "GRANTED", "EMAIL", "FR");
        newFollowUp(p, "VISCERAL_SURGERY", LocalDate.of(2026, 10, 14).toString(), 7);
        return p;
    }

    @Test
    void theWordingIsReadAtSendTimeNotAtEnqueue() throws Exception {
        long neutralFirst = queuedLink(); // queued while NEUTRAL
        assertEquals(200, putNotifications(",\"messageWording\":\"STANDARD\"").getResponse().getStatus());
        // the PUT also turned both channels on with the same values the test needs
        assertEquals(1, dispatcher.runOnce().sent());
        String body = email.sent.get(0).body();
        assertTrue(body.contains("intervention"), body);
        assertTrue(email.sent.get(0).subject().contains("suivi"), email.sent.get(0).subject());
        email.reset();

        long second = queuedLink();
        assertNotEquals(neutralFirst, second);
        assertEquals(200, putNotifications(",\"messageWording\":\"NEUTRAL\"").getResponse().getStatus());
        assertEquals(1, dispatcher.runOnce().sent());
        String neutral = email.sent.get(0).body() + email.sent.get(0).subject();
        for (String banned : new String[]{"interven", "chirurg", "suivi", "opérat"}) {
            assertFalse(neutral.toLowerCase().contains(banned), banned + " in " + neutral);
        }
        assertTrue(neutral.contains("la clinique vous invite"), neutral);
    }
}
