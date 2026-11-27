package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** EFVP A-45, desk part: the staff member who changed a contact cannot record the consent for it (30 days). Own data per test. */
class ConsentRegrantTests extends IntegrationTest {

    private static final String MESSAGE = "Another staff member must record this consent after a contact change";

    private MvcResult changeContact(long p, AccessRole role, String email, String phone) throws Exception {
        String body = "{\"firstName\":\"Test\",\"lastName\":\"Patient\",\"email\":\"" + email + "\",\"phone\":\"" + phone + "\","
                + "\"gender\":\"female\",\"address\":{\"city\":\"Montreal\",\"state\":\"QC\",\"zip\":\"H2X 1Y4\"}}";
        MvcResult r = as(asRole(role), put("/api/patients/" + p).contentType(MediaType.APPLICATION_JSON).content(body));
        assertEquals(200, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        return r;
    }

    private MvcResult deskConsent(long p, String value, AccessRole role) throws Exception {
        return as(asRole(role), put("/api/patients/" + p + "/contact-consent").contentType(MediaType.APPLICATION_JSON)
                .content("{\"contactConsent\":\"" + value + "\"}"));
    }

    private MvcResult prefs(long p, String value, AccessRole role) throws Exception {
        return as(asRole(role), put("/api/patients/" + p + "/contact-preferences").contentType(MediaType.APPLICATION_JSON)
                .content("{\"preferredChannel\":\"EMAIL\",\"language\":null,\"contactConsent\":\"" + value + "\"}"));
    }

    private String consentOf(long p) throws Exception {
        return json(call(get("/api/patients/" + p + "/contact-preferences"))).get("contactConsent").asText();
    }

    private void assertSamePerson(MvcResult r) throws Exception {
        assertEquals(409, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        assertEquals("SECOND_PERSON_REQUIRED", json(r).get("error").asText());
        assertEquals(MESSAGE, json(r).get("message").asText());
    }

    @Test
    void threeCallRedirectFailsAtTheSecondCall() throws Exception {
        settings(true, false);
        long p = newPatient();
        consent(p, "GRANTED", "EMAIL", null);
        long ap = newAppointment(p, "GENERAL_CONSULT", "ORTHOPEDIC_SURGERY", "2026-10-28T09:00:00").get("appointment").get("id").asLong();
        long outboxBefore = jdbc.queryForObject("select count(*) from notification_outbox where patient_id = ?", Long.class, p);
        changeContact(p, AccessRole.RECEPTION, "zz-redirect@example.com", "514-555-0100");
        assertEquals("UNKNOWN", consentOf(p));

        assertSamePerson(prefs(p, "GRANTED", AccessRole.RECEPTION));
        assertEquals("UNKNOWN", consentOf(p));
        MvcResult send = as(asRole(AccessRole.RECEPTION), post("/api/appointments/" + ap + "/send-link")
                .contentType(MediaType.APPLICATION_JSON).content("{\"channel\":\"EMAIL\"}"));
        assertEquals(409, send.getResponse().getStatus());
        assertEquals("NO_CONSENT", json(send).get("error").asText());
        assertEquals(outboxBefore, (long) jdbc.queryForObject("select count(*) from notification_outbox where patient_id = ?", Long.class, p));
    }

    @Test
    void consentUnknownBeforeTheChangeIsRefusedAtTheDeskAndAudited() throws Exception {
        long p = newPatient();
        changeContact(p, AccessRole.RECEPTION, "zz-unknown@example.com", "514-555-0100");
        assertEquals("UNKNOWN", consentOf(p));
        assertSamePerson(deskConsent(p, "GRANTED", AccessRole.RECEPTION));
        assertEquals("UNKNOWN", consentOf(p));
        assertEquals(1, jdbc.queryForObject("select count(*) from audit_events where patient_id = ? and action = 'CONTACT_PREFERENCES_UPDATED' "
                + "and actor_sub = ? and detail = 'contactConsent; refused=same-person-after-contact-change; from=UNKNOWN'",
                Long.class, p, SUB_RECEPTION));
    }

    @Test
    void consentWithdrawnBeforeAPhoneChangeIsRefusedInThePreferences() throws Exception {
        long p = newPatient();
        consent(p, "WITHDRAWN", "EMAIL", null);
        changeContact(p, AccessRole.RECEPTION, "t@example.com", "514-555-0199");
        assertSamePerson(prefs(p, "GRANTED", AccessRole.RECEPTION));
        assertEquals("WITHDRAWN", consentOf(p));
        assertEquals(1, jdbc.queryForObject("select count(*) from audit_events where patient_id = ? "
                + "and detail = 'contactConsent; refused=same-person-after-contact-change; from=WITHDRAWN'", Long.class, p));
    }

    @Test
    void anotherStaffMemberCanRecordItAtTheDeskAndInThePreferences() throws Exception {
        for (boolean desk : new boolean[]{true, false}) {
            long p = newPatient();
            changeContact(p, AccessRole.RECEPTION, "zz-other-" + desk + "@example.com", "514-555-0100");
            MvcResult r = desk ? deskConsent(p, "GRANTED", AccessRole.NURSE) : prefs(p, "GRANTED", AccessRole.NURSE);
            assertEquals(200, r.getResponse().getStatus(), r.getResponse().getContentAsString());
            assertEquals("GRANTED", consentOf(p));
        }
    }

    @Test
    void aLaterChangeBySomeoneElseDoesNotFreeTheFirstChanger() throws Exception {
        long p = newPatient();
        changeContact(p, AccessRole.RECEPTION, "zz-first@example.com", "514-555-0100");
        // the nurse only fixes the phone: the e-mail is still the one reception typed
        changeContact(p, AccessRole.NURSE, "zz-first@example.com", "514-555-0177");
        assertSamePerson(deskConsent(p, "GRANTED", AccessRole.RECEPTION));
        assertSamePerson(prefs(p, "GRANTED", AccessRole.RECEPTION));
        assertSamePerson(deskConsent(p, "GRANTED", AccessRole.NURSE));
        assertEquals("UNKNOWN", consentOf(p));
        MvcResult r = deskConsent(p, "GRANTED", AccessRole.PHYSICIAN);
        assertEquals(200, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        assertEquals(3, jdbc.queryForObject("select count(*) from audit_events where patient_id = ? "
                + "and detail = 'contactConsent; refused=same-person-after-contact-change; from=UNKNOWN'", Long.class, p));
    }

    @Test
    void anUnchangedContactAndAWithdrawalAreNotAffected() throws Exception {
        long p = newPatient();
        // a save that changes only the name leaves the contact (and the rule) alone
        String body = "{\"firstName\":\"Testy\",\"lastName\":\"Patient\",\"email\":\"t@example.com\",\"phone\":\"514-555-0100\","
                + "\"gender\":\"female\",\"address\":{\"city\":\"Montreal\",\"state\":\"QC\",\"zip\":\"H2X 1Y4\"}}";
        assertEquals(200, as(asRole(AccessRole.RECEPTION), put("/api/patients/" + p).contentType(MediaType.APPLICATION_JSON).content(body))
                .getResponse().getStatus());
        assertEquals(200, deskConsent(p, "GRANTED", AccessRole.RECEPTION).getResponse().getStatus());

        long q = newPatient();
        changeContact(q, AccessRole.RECEPTION, "zz-withdraw@example.com", "514-555-0100");
        assertEquals(200, deskConsent(q, "WITHDRAWN", AccessRole.RECEPTION).getResponse().getStatus());
    }

    @Test
    void afterTheThirtyDayWindowTheSamePersonMayRecordIt() throws Exception {
        long p = newPatient();
        changeContact(p, AccessRole.RECEPTION, "zz-window@example.com", "514-555-0100");
        clock.plus(Duration.ofDays(29));
        assertSamePerson(prefs(p, "GRANTED", AccessRole.RECEPTION));
        clock.plus(Duration.ofDays(2));
        MvcResult r = prefs(p, "GRANTED", AccessRole.RECEPTION);
        assertEquals(200, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        assertEquals("GRANTED", consentOf(p));
    }

    @Test
    void firstCollectionAtCreationIsNotAContactChange() throws Exception {
        long p = newPatient(); // created with an e-mail and phone: no change row exists
        assertEquals(200, deskConsent(p, "GRANTED", AccessRole.RECEPTION).getResponse().getStatus());
    }
}
