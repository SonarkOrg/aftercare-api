package com.aftercare.aftercareapi.Services.notifications;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** PRIV-A-49: both providers are {@code off} (the e-mail/SMS channel is unavailable, nothing is "sent"). */
@TestPropertySource(properties = {"aftercare.notifications.email.provider=off", "aftercare.notifications.sms.provider=off"})
@Import(RecordingSenders.class)
class NotificationProviderOffTests extends IntegrationTest {

    @Autowired NotificationDispatcher dispatcher;
    @Autowired @Qualifier("recordingEmailSender") RecordingSenders.Recording email;
    @Autowired @Qualifier("recordingSmsSender") RecordingSenders.Recording sms;

    @Test
    void sendLinkAnswersChannelDisabledAndQueuesNothingEvenWhenTheDatabaseFlagIsOn() throws Exception {
        settings(true, true); // fixture: the clinic_settings switch is on, the deployment provider is off
        long p = newPatient();
        consent(p, "GRANTED", "EMAIL", "EN");
        JsonNode f = newFollowUp(p, "VISCERAL_SURGERY", "2026-10-13", null);
        long fu = f.get("followUp").get("id").asLong();
        MvcResult r = call(post("/api/follow-ups/" + fu + "/send-link"));
        assertEquals(409, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        assertEquals("CHANNEL_DISABLED", json(r).get("error").asText());
        assertEquals(0, jdbc.queryForObject("select count(*) from notification_outbox where patient_id = ?", Integer.class, p));
    }

    @Test
    void aPendingRowOnAnOffChannelIsCancelledAndTheSenderIsNeverCalled() throws Exception {
        settings(true, true);
        long p = newPatient();
        consent(p, "GRANTED", "EMAIL", "EN");
        long fu = newFollowUp(p, "VISCERAL_SURGERY", "2026-10-13", null).get("followUp").get("id").asLong();
        jdbc.update("delete from notification_outbox where patient_id = ?", p);
        long id = insertOutbox(p, "FOLLOW_UP_LINK", "PENDING", true, clock.instant().minusSeconds(120), fu, null, "A49-off:" + p);
        email.reset();
        sms.reset();
        dispatcher.runOnce();
        Map<String, Object> row = jdbc.queryForMap("select status, last_error from notification_outbox where id = ?", id);
        assertEquals("CANCELLED", row.get("status"));
        assertEquals("CHANNEL_DISABLED", row.get("last_error"));
        assertTrue(email.sent.isEmpty());
        assertTrue(sms.sent.isEmpty());
    }

    @Test
    void enablingAChannelWhoseProviderIsOffIsRefusedAndNothingChanges() throws Exception {
        String body = """
                {"emailEnabled":true,"smsEnabled":false,"checkInReminderEnabled":true,"checkInReminderTime":"17:30",
                 "appointmentReminderEnabled":true,"appointmentReminderHours":72,"missedCheckInEnabled":false,"missedCheckInCutoff":"21:15","messageWording":"NEUTRAL"}""";
        MvcResult r = as(asRole(AccessRole.ADMIN), put("/api/settings/notifications").contentType(MediaType.APPLICATION_JSON).content(body));
        assertEquals(409, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        JsonNode e = json(r);
        assertEquals("CHANNEL_NOT_CONFIGURED", e.get("error").asText());
        assertEquals("The e-mail provider is not configured", e.get("message").asText());
        assertEquals(Boolean.FALSE, jdbc.queryForObject("select email_enabled from clinic_settings where id = 1", Boolean.class));

        MvcResult sms = as(asRole(AccessRole.ADMIN), put("/api/settings/notifications").contentType(MediaType.APPLICATION_JSON)
                .content(body.replace("\"emailEnabled\":true,\"smsEnabled\":false", "\"emailEnabled\":false,\"smsEnabled\":true")));
        assertEquals(409, sms.getResponse().getStatus());
        assertEquals("The SMS provider is not configured", json(sms).get("message").asText());

        // switching a channel off (or leaving it off) is still allowed, and the DTO reports OFF
        MvcResult ok = as(asRole(AccessRole.ADMIN), put("/api/settings/notifications").contentType(MediaType.APPLICATION_JSON)
                .content(body.replace("\"emailEnabled\":true", "\"emailEnabled\":false")));
        assertEquals(200, ok.getResponse().getStatus(), ok.getResponse().getContentAsString());
        JsonNode s = json(as(asRole(AccessRole.ADMIN), get("/api/settings/notifications")));
        assertEquals("OFF", s.get("emailProvider").asText());
        assertEquals("OFF", s.get("smsProvider").asText());
    }

    @Test
    void theDisabledSendersNeverReportSuccess() {
        assertEquals(new SendResult.Permanent("CHANNEL_OFF"), new DisabledEmailSender().send(null));
        assertEquals(new SendResult.Permanent("CHANNEL_OFF"), new DisabledSmsSender().send(null));
    }
}
