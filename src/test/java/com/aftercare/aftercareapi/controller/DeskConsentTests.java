package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** PUT /api/patients/{id}/contact-consent (spec 5.5). Every test creates its own patient and asserts on it only. */
class DeskConsentTests extends IntegrationTest {

    private MvcResult putConsent(long patientId, String body, AccessRole role) throws Exception {
        return as(asRole(role), put("/api/patients/" + patientId + "/contact-consent")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private JsonNode prefs(long p) throws Exception {
        return json(call(get("/api/patients/" + p + "/contact-preferences")));
    }

    @Test
    void grantedSetsConsentAuditsOnceAndLeavesChannelAndLanguageAlone() throws Exception {
        long p = newPatient();
        consent(p, "UNKNOWN", "SMS", "EN"); // unknown on UNKNOWN: only channel and language change
        MvcResult r = putConsent(p, "{\"contactConsent\":\"GRANTED\"}", AccessRole.RECEPTION);
        assertEquals(200, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        assertEquals("GRANTED", json(r).get("contactConsent").asText());
        assertTrue(r.getResponse().getHeader("Cache-Control").contains("no-store"));

        JsonNode after = prefs(p);
        assertEquals("GRANTED", after.get("contactConsent").asText());
        assertEquals("SMS", after.get("preferredChannel").asText());
        assertEquals("EN", after.get("language").asText());
        assertEquals("Test Reception", after.get("consentUpdatedByName").asText());

        Map<String, Object> audit = jdbc.queryForMap("select detail, resource_type, resource_id, actor_sub, actor_role from audit_events "
                + "where patient_id = ? and action = 'CONTACT_PREFERENCES_UPDATED' and detail like 'contactConsent; via=desk%'", p);
        assertEquals("contactConsent; via=desk; from=UNKNOWN", audit.get("detail"));
        assertEquals("PATIENT", audit.get("resource_type"));
        assertEquals(p, ((Number) audit.get("resource_id")).longValue());
        assertEquals(SUB_RECEPTION, audit.get("actor_sub"));
        assertEquals("RECEPTION", audit.get("actor_role"));
    }

    @Test
    void theSameValueAgainWritesNothing() throws Exception {
        long p = newPatient();
        assertEquals(200, putConsent(p, "{\"contactConsent\":\"GRANTED\"}", AccessRole.NURSE).getResponse().getStatus());
        long audits = auditCount(p, "CONTACT_PREFERENCES_UPDATED");
        clock.plus(java.time.Duration.ofMinutes(5));
        MvcResult again = putConsent(p, "{\"contactConsent\":\"GRANTED\"}", AccessRole.RECEPTION);
        assertEquals(200, again.getResponse().getStatus());
        assertEquals("GRANTED", json(again).get("contactConsent").asText());
        assertEquals(audits, auditCount(p, "CONTACT_PREFERENCES_UPDATED"));
        assertEquals("Test Nurse", prefs(p).get("consentUpdatedByName").asText(), "the first stamp is kept");
    }

    @Test
    void anAnswerAlreadyGivenIsNeverOverriddenAtTheDesk() throws Exception {
        for (String[] pair : new String[][]{{"GRANTED", "WITHDRAWN"}, {"WITHDRAWN", "GRANTED"}}) {
            long p = newPatient();
            assertEquals(200, putConsent(p, "{\"contactConsent\":\"" + pair[0] + "\"}", AccessRole.RECEPTION).getResponse().getStatus());
            MvcResult r = putConsent(p, "{\"contactConsent\":\"" + pair[1] + "\"}", AccessRole.ADMIN);
            assertEquals(409, r.getResponse().getStatus(), pair[0] + "->" + pair[1]);
            assertEquals("INVALID_STATE", json(r).get("error").asText());
            assertEquals("Consent is already recorded; change it in the patient's contact preferences", json(r).get("message").asText());
            assertEquals(pair[0], prefs(p).get("contactConsent").asText());
            assertEquals(1, auditCount(p, "CONTACT_PREFERENCES_UPDATED"));
            // the patient file (contact preferences) can still change it
            consent(p, pair[1], "EMAIL", "FR");
            assertEquals(pair[1], prefs(p).get("contactConsent").asText());
        }
    }

    @Test
    void aConsentResetByAContactChangeIsNotReGrantedAtTheDesk() throws Exception {
        long p = newPatient();
        assertEquals(200, putConsent(p, "{\"contactConsent\":\"GRANTED\"}", AccessRole.RECEPTION).getResponse().getStatus());
        // a contact change resets the consent to UNKNOWN (stamped system:contact-change)
        String body = "{\"firstName\":\"Test\",\"lastName\":\"Patient\",\"email\":\"zz-changed@example.com\",\"phone\":\"514-555-0100\","
                + "\"gender\":\"female\",\"address\":{\"city\":\"Montreal\",\"state\":\"QC\",\"zip\":\"H2X 1Y4\"}}";
        MvcResult upd = as(asRole(AccessRole.RECEPTION), put("/api/patients/" + p).contentType(MediaType.APPLICATION_JSON).content(body));
        assertEquals(200, upd.getResponse().getStatus(), upd.getResponse().getContentAsString());
        assertEquals("UNKNOWN", prefs(p).get("contactConsent").asText());
        long audits = auditCount(p, "CONTACT_PREFERENCES_UPDATED");

        MvcResult r = putConsent(p, "{\"contactConsent\":\"GRANTED\"}", AccessRole.RECEPTION);
        assertEquals(409, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        assertEquals("Consent was reset by a contact change; record it in the patient's contact preferences", json(r).get("message").asText());
        assertEquals("UNKNOWN", prefs(p).get("contactConsent").asText());
        assertEquals(audits, auditCount(p, "CONTACT_PREFERENCES_UPDATED"));
    }

    @Test
    void unknownMissingAndUnrecognisedValuesAre400BeforeThePatientLookup() throws Exception {
        long p = newPatient();
        for (String body : new String[]{"{\"contactConsent\":\"UNKNOWN\"}", "{}", "{\"contactConsent\":null}",
                "{\"contactConsent\":\"MAYBE\"}", "{\"contactConsent\":5}"}) {
            for (long id : new long[]{p, 987654321L}) {
                MvcResult r = putConsent(id, body, AccessRole.RECEPTION);
                assertEquals(400, r.getResponse().getStatus(), body + " on " + id);
                JsonNode e = json(r);
                assertEquals("VALIDATION_FAILED", e.get("error").asText());
                assertEquals("must be GRANTED or WITHDRAWN", e.get("fieldErrors").get("contactConsent").asText());
            }
        }
        assertEquals("UNKNOWN", prefs(p).get("contactConsent").asText());
        assertEquals(0, auditCount(p, "CONTACT_PREFERENCES_UPDATED"));
        // no body at all is also a validation error, not a 500
        assertEquals(400, as(asRole(AccessRole.RECEPTION), put("/api/patients/" + p + "/contact-consent")).getResponse().getStatus());
    }

    @Test
    void anUnknownPatientIs404() throws Exception {
        MvcResult r = putConsent(987654321L, "{\"contactConsent\":\"GRANTED\"}", AccessRole.RECEPTION);
        assertEquals(404, r.getResponse().getStatus());
        assertEquals("NOT_FOUND", json(r).get("error").asText());
    }

    @Test
    void everyStaffRoleMayRecordConsentAndAnonymousMayNot() throws Exception {
        for (AccessRole role : AccessRole.values()) {
            long p = newPatient();
            assertEquals(200, putConsent(p, "{\"contactConsent\":\"GRANTED\"}", role).getResponse().getStatus(), role.name());
        }
        long p = newPatient();
        assertEquals(401, mockMvc.perform(put("/api/patients/" + p + "/contact-consent").contentType(MediaType.APPLICATION_JSON)
                .content("{\"contactConsent\":\"GRANTED\"}")).andReturn().getResponse().getStatus());
    }

    @Test
    void afterGrantedSendLinkNoLongerAnswersNoConsent() throws Exception {
        settings(true, false);
        long p = newPatient();
        long ap = newAppointment(p, "GENERAL_CONSULT", "ORTHOPEDIC_SURGERY", "2026-10-28T09:00:00").get("appointment").get("id").asLong();
        MvcResult before = as(asRole(AccessRole.RECEPTION), post("/api/appointments/" + ap + "/send-link")
                .contentType(MediaType.APPLICATION_JSON).content("{\"channel\":\"EMAIL\"}"));
        assertEquals(409, before.getResponse().getStatus(), before.getResponse().getContentAsString());
        assertEquals("NO_CONSENT", json(before).get("error").asText());

        assertEquals(200, putConsent(p, "{\"contactConsent\":\"GRANTED\"}", AccessRole.RECEPTION).getResponse().getStatus());
        MvcResult after = as(asRole(AccessRole.RECEPTION), post("/api/appointments/" + ap + "/send-link")
                .contentType(MediaType.APPLICATION_JSON).content("{\"channel\":\"EMAIL\"}"));
        assertEquals(202, after.getResponse().getStatus(), after.getResponse().getContentAsString());
    }
}
