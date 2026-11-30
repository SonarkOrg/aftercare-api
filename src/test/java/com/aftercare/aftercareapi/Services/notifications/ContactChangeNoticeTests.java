package com.aftercare.aftercareapi.Services.notifications;

import com.aftercare.aftercareapi.Enums.NotificationChannel;
import com.aftercare.aftercareapi.Services.Actor;
import com.aftercare.aftercareapi.Services.PhiCrypto;
import com.aftercare.aftercareapi.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.aftercare.aftercareapi.Enums.AccessRole;
import org.springframework.http.MediaType;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** PRIV-A-45: the notice to the OLD contact after a change. Own data per test; fake names only. */
class ContactChangeNoticeTests extends IntegrationTest {

    @Autowired NotificationService notifications;
    @Autowired PhiCrypto crypto;

    static final Actor ACTOR = new Actor("zzz-test-actor", "Zzz-Test Actor");
    static final String OLD_EMAIL = "zzz-old-address@example.com";

    private List<Map<String, Object>> notices(long patientId) {
        return jdbc.queryForList("select * from notification_outbox where patient_id = ? and template_key = 'CONTACT_CHANGED_NOTICE' order by id", patientId);
    }

    @Test
    void theNoticeIsQueuedForTheOldValueEncryptedAndAudited() throws Exception {
        settings(true, true);
        long p = newPatient();
        boolean queued = notifications.enqueueContactChangeNotice(p, NotificationChannel.EMAIL, OLD_EMAIL, ACTOR);
        assertTrue(queued);
        Map<String, Object> row = notices(p).get(0);
        assertEquals("PENDING", row.get("status"));
        assertEquals(Boolean.FALSE, row.get("automated"));
        assertNull(row.get("follow_up_id"));
        assertNull(row.get("appointment_id"));
        assertEquals("EMAIL", row.get("channel"));
        String stored = (String) row.get("recipient_enc");
        assertNotNull(stored);
        assertFalse(stored.contains("zzz-old-address") || stored.contains("@"), "never in clear");
        assertEquals(OLD_EMAIL, crypto.decryptWithContext(stored, "outbox-recipient:" + p));
        assertNotNull(row.get("dedupe_key"));
        assertEquals(1, auditCount(p, "CONTACT_CHANGE_NOTICE_QUEUED"));
        assertEquals("channel=EMAIL", jdbc.queryForObject("select detail from audit_events where patient_id = ? and action = 'CONTACT_CHANGE_NOTICE_QUEUED'", String.class, p));
        // a second notice for the same patient and channel is a second row (unique dedupe key each time)
        assertTrue(notifications.enqueueContactChangeNotice(p, NotificationChannel.EMAIL, OLD_EMAIL, ACTOR));
        assertEquals(2, notices(p).size());
    }

    @Test
    void nothingIsQueuedWhenTheChannelIsOffOrTheOldValueIsBlankOrInvalid() throws Exception {
        settings(true, false); // SMS off
        long p = newPatient();
        assertFalse(notifications.enqueueContactChangeNotice(p, NotificationChannel.SMS, "514-555-0100", ACTOR));
        assertFalse(notifications.enqueueContactChangeNotice(p, NotificationChannel.EMAIL, null, ACTOR));
        assertFalse(notifications.enqueueContactChangeNotice(p, NotificationChannel.EMAIL, "  ", ACTOR));
        assertFalse(notifications.enqueueContactChangeNotice(p, NotificationChannel.EMAIL, "not-an-address", ACTOR));
        assertFalse(notifications.enqueueContactChangeNotice(987654321L, NotificationChannel.EMAIL, OLD_EMAIL, ACTOR));
        assertEquals(0, notices(p).size());
        assertEquals(0, auditCount(p, "CONTACT_CHANGE_NOTICE_QUEUED"));
    }

    // ---- PatientService.update queues the notice only when the consent was GRANTED

    private void change(long p, String first, String email, String phone) throws Exception {
        String body = "{\"firstName\":\"" + first + "\",\"lastName\":\"Patient\",\"email\":" + (email == null ? "null" : "\"" + email + "\"")
                + ",\"phone\":" + (phone == null ? "null" : "\"" + phone + "\"") + "}";
        var r = as(asRole(AccessRole.RECEPTION), put("/api/patients/" + p).contentType(MediaType.APPLICATION_JSON).content(body));
        assertEquals(200, r.getResponse().getStatus(), r.getResponse().getContentAsString());
    }

    private String emailOf(long p) {
        return jdbc.queryForObject("select email from patients where id = ?", String.class, p);
    }

    private String phoneOf(long p) {
        return jdbc.queryForObject("select phone from patients where id = ?", String.class, p);
    }

    @Test
    void anEmailChangeOfAGrantedPatientQueuesOneNoticeThatSurvivesTheCancelOfPendingRows() throws Exception {
        settings(true, true);
        long p = newPatient();
        consent(p, "GRANTED", "EMAIL", null);
        String old = emailOf(p);
        change(p, "Test", "zzz-new-address@example.com", phoneOf(p));
        List<Map<String, Object>> n = notices(p);
        assertEquals(1, n.size());
        assertEquals("PENDING", n.get(0).get("status"), "not cancelled by the consent reset");
        assertEquals("EMAIL", n.get(0).get("channel"));
        String decrypted = crypto.decryptWithContext((String) n.get(0).get("recipient_enc"), "outbox-recipient:" + p);
        assertEquals(old.toLowerCase(), decrypted.toLowerCase());
        assertEquals("UNKNOWN", jdbc.queryForObject("select contact_consent from patients where id = ?", String.class, p));
        // a second change before the dispatcher ran does not cancel the first notice
        change(p, "Test", "zzz-newer-address@example.com", phoneOf(p));
        assertEquals(1, notices(p).stream().filter(r -> "PENDING".equals(r.get("status"))).count(), "the first stays pending; consent is UNKNOWN now so no second notice");
    }

    @Test
    void emailAndPhoneTogetherQueueTwoNotices() throws Exception {
        settings(true, true);
        long p = newPatient();
        consent(p, "GRANTED", "EMAIL", null);
        change(p, "Test", "zzz-both@example.com", "514-555-0188");
        List<Map<String, Object>> n = notices(p);
        assertEquals(2, n.size());
        assertEquals(List.of("EMAIL", "SMS"), n.stream().map(r -> (String) r.get("channel")).sorted().toList());
    }

    @Test
    void noNoticeWhenTheConsentWasNotGrantedTheOldValueWasBlankOrOnlyTheNameChanged() throws Exception {
        settings(true, true);
        long unknown = newPatient();
        change(unknown, "Test", "zzz-unk@example.com", phoneOf(unknown));
        assertEquals(0, notices(unknown).size());

        long withdrawn = newPatient();
        consent(withdrawn, "WITHDRAWN", "EMAIL", null);
        change(withdrawn, "Test", "zzz-wd@example.com", phoneOf(withdrawn));
        assertEquals(0, notices(withdrawn).size());

        long nameOnly = newPatient();
        consent(nameOnly, "GRANTED", "EMAIL", null);
        change(nameOnly, "Renamed", emailOf(nameOnly), phoneOf(nameOnly));
        assertEquals(0, notices(nameOnly).size());

        long blank = newPatient();
        change(blank, "Test", null, phoneOf(blank)); // e-mail removed first (consent UNKNOWN: no notice)
        consent(blank, "GRANTED", "SMS", null);
        change(blank, "Test", "zzz-added@example.com", phoneOf(blank)); // old e-mail blank: nothing to tell
        assertEquals(0, notices(blank).size());
    }

    @Test
    void aNewPatientWithAnEmailAndConsentInOneCallIsNotAContactChange() throws Exception {
        settings(true, true);
        long p = newPatient();
        consent(p, "GRANTED", "EMAIL", null);
        assertEquals(0, notices(p).size());
    }
}
