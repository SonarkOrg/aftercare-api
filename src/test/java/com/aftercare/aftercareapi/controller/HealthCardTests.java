package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Models.Dto.HealthCardRequest;
import com.aftercare.aftercareapi.Models.Dto.PatientSearchRequest;
import com.aftercare.aftercareapi.Models.Dto.QuickPatientRequest;
import com.aftercare.aftercareapi.Services.Actor;
import com.aftercare.aftercareapi.Services.PatientDeskService;
import com.aftercare.aftercareapi.Services.PatientSearchService;
import com.aftercare.aftercareapi.Services.PhiCrypto;
import com.aftercare.aftercareapi.support.DeskTestData;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** PUT / DELETE /api/patients/{id}/health-card (spec 11.3). Test data: « Zzz-Test … » names, numbers from namFor(). */
class HealthCardTests extends DeskTestData {

    @Autowired
    PhiCrypto crypto;
    @Autowired
    PatientSearchService searchService;
    @Autowired
    PatientDeskService deskService;

    private MvcResult put(String sub, long id, String body) throws Exception {
        return send(staffAs(sub), "PUT", "/api/patients/" + id + "/health-card", body);
    }

    private MvcResult del(String sub, long id) throws Exception {
        return send(staffAs(sub), "DELETE", "/api/patients/" + id + "/health-card", null);
    }

    private Map<String, Object> row(long id) {
        return jdbc.queryForMap("select health_number_enc, health_number_hash, health_number_set_source, health_number_set_by_sub, health_number_set_at, health_number_shared_reason, health_card_seen_at, health_card_seen_by_sub, health_card_expiry_year, health_card_expiry_month, health_card_expiry_source from patients where id = ?", id);
    }

    @Test
    void anEmptyFileGetsTheNumberEncryptedIndexedStampedAndAudited() throws Exception {
        LocalDate dob = LocalDate.of(1950, 1, 2);
        long id = newPatientWith("Zzz-Test Attach", "Attach" + letters(), dob.toString(), null);
        String sub = newStaffSub("RECEPTION");
        String nam = namFor(dob, false);
        MvcResult r = put(sub, id, "{\"healthNumber\":\"" + nam.toLowerCase() + "\"}");
        assertEquals(200, r.getResponse().getStatus(), raw(r));
        assertEquals("no-store", r.getResponse().getHeader("Cache-Control"));
        JsonNode j = json(r);
        assertTrue(j.get("card").get("onFile").asBoolean());
        assertEquals("UNKNOWN", j.get("card").get("status").asText());
        assertEquals(0, j.get("warnings").size());
        assertFalse(raw(r).contains(nam));
        assertFalse(raw(r).contains("masked"));

        Map<String, Object> row = row(id);
        assertEquals(nam, crypto.decrypt((String) row.get("health_number_enc"), id));
        assertEquals(crypto.blindIndex(nam), row.get("health_number_hash"));
        assertEquals("DESK", row.get("health_number_set_source"));
        assertEquals(sub, row.get("health_number_set_by_sub"));
        assertNotNull(row.get("health_card_seen_at"));
        Map<String, Object> audit = jdbc.queryForMap("select detail, resource_type, actor_role from audit_events where patient_id = ? and action = 'HEALTH_NUMBER_SET'", id);
        assertEquals("source=desk", audit.get("detail"));
        assertEquals("HEALTH_NUMBER", audit.get("resource_type"));
        assertEquals("RECEPTION", audit.get("actor_role"));
    }

    @Test
    void theSameNumberAgainChangesNothingButRefreshesSeenAndAlsoWritesAMissingIndex() throws Exception {
        LocalDate dob = LocalDate.of(1950, 2, 3);
        long id = newPatientWith("Zzz-Test Same", "Same" + letters(), dob.toString(), null);
        String sub = newStaffSub("RECEPTION");
        String nam = namFor(dob, false);
        assertEquals(200, put(sub, id, "{\"healthNumber\":\"" + nam + "\"}").getResponse().getStatus());
        Object seen1 = row(id).get("health_card_seen_at");
        String enc1 = (String) row(id).get("health_number_enc");
        clock.plus(Duration.ofMinutes(5));
        assertEquals(200, put(sub, id, "{\"healthNumber\":\"" + nam.substring(0, 4) + " " + nam.substring(4) + "\"}").getResponse().getStatus());
        assertEquals(enc1, row(id).get("health_number_enc"));
        assertTrue(instant(row(id).get("health_card_seen_at")).isAfter(instant(seen1)));
        assertEquals(1, auditCount(id, "HEALTH_NUMBER_SET"));

        jdbc.update("update patients set health_number_hash = null where id = ?", id);
        assertEquals(200, put(sub, id, "{\"healthNumber\":\"" + nam + "\"}").getResponse().getStatus());
        assertEquals(crypto.blindIndex(nam), row(id).get("health_number_hash"));
        assertEquals(1, auditCount(id, "HEALTH_NUMBER_SET"));
    }

    @Test
    void aDifferentNumberOnFileAnswers409AndChangesNothingNotEvenTheExpiry() throws Exception {
        LocalDate dob = LocalDate.of(1950, 3, 4);
        long id = newPatientWith("Zzz-Test Mismatch", "Mism" + letters(), dob.toString(), null);
        clinicalNumber(id, namFor(dob, false));
        String enc = (String) row(id).get("health_number_enc");
        String sub = newStaffSub("RECEPTION");
        MvcResult r = put(sub, id, "{\"healthNumber\":\"" + namFor(dob, false) + "\",\"cardExpiry\":\"2029-01\"}");
        assertEquals(409, r.getResponse().getStatus(), raw(r));
        JsonNode j = json(r);
        assertEquals("HEALTH_NUMBER_MISMATCH", j.get("error").asText());
        assertEquals("A different health number is on file", j.get("message").asText());
        assertEquals(enc, row(id).get("health_number_enc"));
        assertNull(row(id).get("health_card_expiry_year"));
        assertEquals(0, auditCount(id, "HEALTH_CARD_UPDATED"));
    }

    @Test
    void confirmReplaceFalseKeepsTheMismatchAnd409AndAuditsOneProbe() throws Exception {
        LocalDate dob = LocalDate.of(1950, 3, 5);
        long id = newPatientWith("Zzz-Test Mismatch", "Mism" + letters(), dob.toString(), null);
        clinicalNumber(id, namFor(dob, false));
        String enc = (String) row(id).get("health_number_enc");
        String hash = (String) row(id).get("health_number_hash");
        String sub = newStaffSub("RECEPTION");
        MvcResult r = put(sub, id, "{\"healthNumber\":\"" + namFor(dob, false) + "\",\"confirmReplace\":false}");
        assertEquals(409, r.getResponse().getStatus(), raw(r));
        assertEquals("HEALTH_NUMBER_MISMATCH", json(r).get("error").asText());
        assertEquals(enc, row(id).get("health_number_enc"));
        assertEquals(hash, row(id).get("health_number_hash"));
        assertEquals(1, jdbc.queryForObject("select count(*) from audit_events where patient_id = ? and action = 'PATIENT_SEARCHED' and detail = 'by=HEALTH_NUMBER; check=mismatch'", Long.class, id));
    }

    @Test
    void theInfantRuleReplacesAParentCardOnlyWithANumberThatFitsTheBirthDate() throws Exception {
        LocalDate parentDob = LocalDate.of(1985, 5, 6);
        long parent = newPatientWith("Zzz-Test Parent", "Par" + letters(), parentDob.toString(), null);
        String parentNam = namFor(parentDob, true);
        clinicalNumber(parent, parentNam);
        LocalDate babyDob = LocalDate.of(2026, 7, 7);
        String sub = newStaffSub("RECEPTION");
        MvcResult created = send(staffAs(sub), "POST", "/api/patients/quick", "{\"firstName\":\"Zzz-Test Infant\",\"lastName\":\"Inf" + letters()
                + "\",\"dateOfBirth\":\"" + babyDob + "\",\"healthNumber\":\"" + parentNam + "\",\"sharedCardReason\":\"PARENT_CARD_CHILD_UNDER_1\"}");
        assertEquals(201, created.getResponse().getStatus(), raw(created));
        long baby = json(created).get("patient").get("id").asLong();

        MvcResult wrong = put(sub, baby, "{\"healthNumber\":\"" + namFor(LocalDate.of(2026, 7, 8), false) + "\"}");
        assertEquals(409, wrong.getResponse().getStatus());
        assertEquals("HEALTH_NUMBER_MISMATCH", json(wrong).get("error").asText());
        assertEquals("PARENT_CARD_CHILD_UNDER_1", row(baby).get("health_number_shared_reason"));

        String own = namFor(babyDob, false);
        MvcResult ok = put(sub, baby, "{\"healthNumber\":\"" + own + "\"}");
        assertEquals(200, ok.getResponse().getStatus(), raw(ok));
        assertEquals(own, crypto.decrypt((String) row(baby).get("health_number_enc"), baby));
        assertEquals(crypto.blindIndex(own), row(baby).get("health_number_hash"));
        assertNull(row(baby).get("health_number_shared_reason"));
        assertEquals("source=desk; replaced=parent-card", jdbc.queryForObject("select detail from audit_events where patient_id = ? and action = 'HEALTH_NUMBER_SET' order by id desc limit 1", String.class, baby));
    }

    @Test
    void aNumberOnAnotherFileAnswers409UnlessAnAllowedReasonIsGiven() throws Exception {
        LocalDate dob = LocalDate.of(1951, 4, 5);
        long holder = newPatientWith("Zzz-Test Holder", "Hold" + letters(), dob.toString(), null);
        String nam = namFor(dob, false);
        clinicalNumber(holder, nam);
        long other = newPatientWith("Zzz-Test Other", "Oth" + letters(), "1951-04-06", null);
        String sub = newStaffSub("RECEPTION");

        MvcResult r = put(sub, other, "{\"healthNumber\":\"" + nam + "\"}");
        assertEquals(409, r.getResponse().getStatus(), raw(r));
        JsonNode j = json(r);
        assertEquals("HEALTH_NUMBER_IN_USE", j.get("error").asText());
        assertEquals(holder, j.get("details").get("candidates").get(0).get("patient").get("id").asLong());
        assertNull(row(other).get("health_number_enc"));

        assertEquals(403, put(sub, other, "{\"healthNumber\":\"" + nam + "\",\"sharedCardReason\":\"OTHER\"}").getResponse().getStatus());
        MvcResult tooOld = put(sub, other, "{\"healthNumber\":\"" + nam + "\",\"sharedCardReason\":\"PARENT_CARD_CHILD_UNDER_1\"}");
        assertEquals(400, tooOld.getResponse().getStatus());
        assertTrue(json(tooOld).get("fieldErrors").has("sharedCardReason"));

        long infant = newPatientWith("Zzz-Test Infant", "Inf" + letters(), "2026-08-01", null);
        MvcResult ok = put(sub, infant, "{\"healthNumber\":\"" + nam + "\",\"sharedCardReason\":\"PARENT_CARD_CHILD_UNDER_1\"}");
        assertEquals(200, ok.getResponse().getStatus(), raw(ok));
        assertEquals("PARENT_CARD_CHILD_UNDER_1", row(infant).get("health_number_shared_reason"));
        assertEquals("kind=HEALTH_NUMBER; reason=PARENT_CARD_CHILD_UNDER_1",
                jdbc.queryForObject("select detail from audit_events where patient_id = ? and action = 'DUPLICATE_OVERRIDDEN'", String.class, infant));
        // the birth date of the infant does not fit the parent's number: a warning, not a rejection
        assertEquals("CARD_BIRTH_DATE_MISMATCH", json(ok).get("warnings").get(0).asText());
    }

    @Test
    void theExpiryIsStoredByDateAuditedOnlyWhenItChangesAndAPastDateIsAccepted() throws Exception {
        long id = newPatientWith("Zzz-Test Expiry", "Exp" + letters(), "1952-05-06", null);
        String sub = newStaffSub("RECEPTION");
        MvcResult r = put(sub, id, "{\"cardExpiry\":\"2027-03\"}");
        assertEquals(200, r.getResponse().getStatus(), raw(r));
        JsonNode card = json(r).get("card");
        assertFalse(card.get("onFile").asBoolean());
        assertEquals("2027-03", card.get("expiry").asText());
        assertEquals("OK", card.get("status").asText());
        assertEquals("STAFF", card.get("expirySource").asText());
        assertEquals(1, auditCount(id, "HEALTH_CARD_UPDATED"));
        assertEquals("expiry", jdbc.queryForObject("select detail from audit_events where patient_id = ? and action = 'HEALTH_CARD_UPDATED'", String.class, id));

        assertEquals(200, put(sub, id, "{\"cardExpiry\":\"2027-03\"}").getResponse().getStatus());
        assertEquals(1, auditCount(id, "HEALTH_CARD_UPDATED"));

        MvcResult past = put(sub, id, "{\"cardExpiry\":\"2020-01\"}");
        assertEquals(200, past.getResponse().getStatus());
        assertEquals("EXPIRED", json(past).get("card").get("status").asText());
        assertEquals(2, auditCount(id, "HEALTH_CARD_UPDATED"));

        MvcResult last = put(sub, id, "{\"cardExpiry\":\"2026-10\"}"); // clock: 2026-10-14, valid through the end of October
        assertEquals("EXPIRING", json(last).get("card").get("status").asText());

        for (String bad : new String[]{"03/27", "2027-13", "1999-12", "27-03", "2027-3"}) {
            MvcResult b = put(sub, id, "{\"cardExpiry\":\"" + bad + "\"}");
            assertEquals(400, b.getResponse().getStatus(), bad);
            assertEquals("must be YYYY-MM", json(b).get("fieldErrors").get("cardExpiry").asText());
        }
    }

    @Test
    void seenAloneStampsTheFileAndAnEmptyBodyIs400EvenForAnUnknownPatient() throws Exception {
        long id = newPatientWith("Zzz-Test Seen", "Seen" + letters(), "1953-06-07", null);
        String sub = newStaffSub("RECEPTION");
        assertEquals(200, put(sub, id, "{\"seen\":true}").getResponse().getStatus());
        assertEquals(sub, row(id).get("health_card_seen_by_sub"));
        assertEquals(0, auditCount(id, "HEALTH_NUMBER_SET"));

        MvcResult empty = put(sub, 999999, "{}");
        assertEquals(400, empty.getResponse().getStatus());
        assertEquals("healthNumber, cardExpiry or seen is required", json(empty).get("fieldErrors").get("healthNumber").asText());
        assertEquals(400, put(sub, id, "{\"seen\":false}").getResponse().getStatus());
        MvcResult bad = put(sub, 999999, "{\"healthNumber\":\"ZZZ9999\"}");
        assertEquals(400, bad.getResponse().getStatus());
        assertFalse(raw(bad).contains("ZZZ9999"));
        assertEquals(404, put(sub, 987654321, "{\"seen\":true}").getResponse().getStatus());
    }

    @Test
    void theUndoWorksForTheSameSubjectWithinTenMinutesAndOnlyThen() throws Exception {
        LocalDate dob = LocalDate.of(1954, 7, 8);
        long id = newPatientWith("Zzz-Test Undo", "Undo" + letters(), dob.toString(), null);
        String sub = newStaffSub("RECEPTION");
        String other = newStaffSub("RECEPTION");
        String nam = namFor(dob, false);
        assertEquals(200, put(sub, id, "{\"healthNumber\":\"" + nam + "\",\"cardExpiry\":\"2028-02\"}").getResponse().getStatus());

        assertEquals(409, del(other, id).getResponse().getStatus());
        MvcResult ok = del(sub, id);
        assertEquals(200, ok.getResponse().getStatus(), raw(ok));
        JsonNode card = json(ok).get("card");
        assertFalse(card.get("onFile").asBoolean());
        assertEquals("2028-02", card.get("expiry").asText());
        Map<String, Object> row = row(id);
        assertNull(row.get("health_number_enc"));
        assertNull(row.get("health_number_hash"));
        assertNull(row.get("health_number_set_source"));
        assertNull(row.get("health_card_seen_at"));
        assertEquals(2028, ((Number) row.get("health_card_expiry_year")).intValue());
        assertEquals("source=desk-undo", jdbc.queryForObject("select detail from audit_events where patient_id = ? and action = 'HEALTH_NUMBER_CLEARED'", String.class, id));

        // after ten minutes
        assertEquals(200, put(sub, id, "{\"healthNumber\":\"" + nam + "\"}").getResponse().getStatus());
        clock.plus(Duration.ofMinutes(9));
        assertEquals(200, del(sub, id).getResponse().getStatus());
        assertEquals(200, put(sub, id, "{\"healthNumber\":\"" + nam + "\"}").getResponse().getStatus());
        clock.plus(Duration.ofMinutes(11));
        MvcResult late = del(sub, id);
        assertEquals(409, late.getResponse().getStatus());
        assertEquals("Only a card you attached in the last 10 minutes can be removed", json(late).get("message").asText());
        assertNotNull(row(id).get("health_number_enc"));

        // a number set clinically cannot be removed from the desk; an unknown patient is a 404
        long clinical = newPatientWith("Zzz-Test Clin", "Clin" + letters(), "1954-07-09", null);
        clinicalNumber(clinical, namFor(LocalDate.of(1954, 7, 9), false));
        assertEquals(409, del(sub, clinical).getResponse().getStatus());
        assertEquals(404, del(sub, 987654321).getResponse().getStatus());
        assertEquals(409, del(sub, newPatientWith("Zzz-Test None", "None" + letters(), null, null)).getResponse().getStatus());
    }

    @Test
    void receptionCannotRevealOrUseTheClinicalNumberEndpoints() throws Exception {
        long id = newPatientWith("Zzz-Test Guard", "Guard" + letters(), "1955-08-09", null);
        clinicalNumber(id, namFor(LocalDate.of(1955, 8, 9), false));
        String sub = newStaffSub("RECEPTION");
        assertEquals(403, send(staffAs(sub), "POST", "/api/patients/" + id + "/health-number/reveal", "{\"reason\":\"Billing check\"}").getResponse().getStatus());
        assertEquals(403, send(staffAs(sub), "PUT", "/api/patients/" + id + "/health-number", "{\"healthNumber\":\"" + namFor(LocalDate.of(1955, 8, 9), false) + "\"}").getResponse().getStatus());
        assertEquals(403, send(staffAs(sub), "DELETE", "/api/patients/" + id + "/health-number", null).getResponse().getStatus());
        assertEquals(409, del(sub, id).getResponse().getStatus());
    }

    @Test
    void everyClinicalRoleAlsoMayUseTheDeskEndpoints() throws Exception {
        LocalDate dob = LocalDate.of(1956, 9, 10);
        for (AccessRole role : AccessRole.values()) {
            long id = newPatientWith("Zzz-Test Role" + letters(), "Role" + letters(), dob.toString(), null);
            MvcResult r = as(asRole(role), org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/patients/" + id + "/health-card")
                    .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"healthNumber\":\"" + namFor(dob, false) + "\"}"));
            assertEquals(200, r.getResponse().getStatus(), role + " " + raw(r));
        }
    }

    // ---- the 403 branch of a caller without HEALTH_CARD_CAPTURE (no such role exists today): service level

    @Test
    void withoutHealthCardCaptureTheServicesRefuseANumber() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("test|nocapture", "n",
                "ROLE_X", "PERM_PATIENT_READ", "PERM_PATIENT_WRITE"));
        try {
            ApiException search = assertThrows(ApiException.class, () -> searchService.parse(
                    new PatientSearchRequest(namFor(LocalDate.of(1957, 1, 1), false), null, null, null)));
            assertEquals(403, search.getStatus().value());
            assertEquals("FORBIDDEN", search.getError());
            // a name search needs only PATIENT_READ
            assertDoesNotThrow(() -> searchService.parse(new PatientSearchRequest(null, "abc", null, null)));

            QuickPatientRequest quick = new QuickPatientRequest("Zzz-Test", "Nocapture", LocalDate.of(1957, 1, 1), null, null, null, null,
                    null, namFor(LocalDate.of(1957, 1, 1), false), null, null, null);
            ApiException q = assertThrows(ApiException.class, () -> deskService.quick(quick, new Actor("test|nocapture", "N")));
            assertEquals(403, q.getStatus().value());
            assertEquals(0, jdbc.queryForObject("select count(*) from patients where last_name = 'Nocapture'", Integer.class));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void theRequestRecordNeverPrintsItsContent() {
        assertEquals("HealthCardRequest[***]", new HealthCardRequest("TREM68541212", "2027-03", true, null, Boolean.TRUE).toString());
    }
}
