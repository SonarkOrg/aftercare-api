package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Models.Dto.QuickPatientRequest;
import com.aftercare.aftercareapi.Services.PhiCrypto;
import com.aftercare.aftercareapi.support.DeskTestData;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** POST /api/patients/quick (spec 11.3). Test data: « Zzz-Test … » names, numbers from namFor()/uniqueNam(). */
class QuickPatientTests extends DeskTestData {

    @Autowired
    PhiCrypto crypto;

    private String sub;

    private MvcResult quick(String body) throws Exception {
        if (sub == null) {
            sub = newStaffSub("RECEPTION");
        }
        return send(staffAs(sub), "POST", "/api/patients/quick", body);
    }

    private static String body(String first, String last, String dob, String extra) {
        return "{\"firstName\":\"" + first + "\",\"lastName\":\"" + last + "\",\"dateOfBirth\":\"" + dob + "\""
                + (extra == null ? "" : "," + extra) + "}";
    }

    private long countByLast(String last) {
        return jdbc.queryForObject("select count(*) from patients where last_name = ?", Long.class, last);
    }

    @Test
    void threeFieldsCreateAPatientWithKeysAndAuditNoCardNoNumberInTheResponse() throws Exception {
        String last = "Quick" + letters();
        MvcResult r = quick(body("Zzz-Test Quick", last, "1940-02-02", null));
        assertEquals(201, r.getResponse().getStatus(), raw(r));
        assertEquals("no-store", r.getResponse().getHeader("Cache-Control"));
        JsonNode j = json(r);
        long id = j.get("patient").get("id").asLong();
        assertEquals("Zzz-Test Quick", j.get("patient").get("firstName").asText());
        assertEquals("UNKNOWN", j.get("patient").get("contactConsent").asText());
        assertFalse(j.get("patient").get("card").get("onFile").asBoolean());
        assertEquals("NONE", j.get("patient").get("card").get("status").asText());
        assertFalse(j.get("patient").get("possibleDuplicate").asBoolean());
        assertEquals(0, j.get("warnings").size());
        assertFalse(raw(r).contains("healthNumber"));

        Map<String, Object> row = jdbc.queryForMap("select first_name_key, last_name_key, name_tokens, preferred_channel, contact_consent, health_number_enc, health_number_hash from patients where id = ?", id);
        assertEquals("ZZZTESTQUICK", row.get("first_name_key"));
        assertEquals(last.toUpperCase(), row.get("last_name_key"));
        assertTrue(((String) row.get("name_tokens")).startsWith(" " + last.toUpperCase() + " "));
        assertEquals("EMAIL", row.get("preferred_channel"));
        assertNull(row.get("health_number_enc"));
        Map<String, Object> audit = jdbc.queryForMap("select detail, resource_type, actor_role from audit_events where patient_id = ? and action = 'PATIENT_CREATED'", id);
        assertEquals("source=desk", audit.get("detail"));
        assertEquals("PATIENT", audit.get("resource_type"));
        assertEquals("RECEPTION", audit.get("actor_role"));
    }

    @Test
    void aNumberIsEncryptedWithTheNewIdIndexedAndStampedAndTheExpiryIsStored() throws Exception {
        LocalDate dob = LocalDate.of(1941, 3, 5);
        String nam = namFor(dob, false);
        MvcResult r = quick(body("Zzz-Test Card", "Card" + letters(), dob.toString(),
                "\"healthNumber\":\"" + nam + "\",\"cardExpiry\":\"2027-03\""));
        assertEquals(201, r.getResponse().getStatus(), raw(r));
        JsonNode j = json(r);
        long id = j.get("patient").get("id").asLong();
        assertTrue(j.get("patient").get("card").get("onFile").asBoolean());
        assertEquals("2027-03", j.get("patient").get("card").get("expiry").asText());
        assertEquals("OK", j.get("patient").get("card").get("status").asText());
        assertEquals("STAFF", j.get("patient").get("card").get("expirySource").asText());
        assertFalse(raw(r).contains(nam));
        assertFalse(raw(r).contains("••"));

        Map<String, Object> row = jdbc.queryForMap("select health_number_enc, health_number_hash, health_number_set_source, health_number_set_by_sub, health_card_seen_at, health_card_seen_by_sub, health_card_expiry_year, health_card_expiry_month, health_card_expiry_source from patients where id = ?", id);
        assertEquals(nam, crypto.decrypt((String) row.get("health_number_enc"), id));
        assertThrows(IllegalStateException.class, () -> crypto.decrypt((String) row.get("health_number_enc"), id + 1));
        assertEquals(crypto.blindIndex(nam), row.get("health_number_hash"));
        assertEquals("DESK", row.get("health_number_set_source"));
        assertEquals(sub, row.get("health_number_set_by_sub"));
        assertNotNull(row.get("health_card_seen_at"));
        assertEquals(sub, row.get("health_card_seen_by_sub"));
        assertEquals(2027, ((Number) row.get("health_card_expiry_year")).intValue());
        assertEquals(3, ((Number) row.get("health_card_expiry_month")).intValue());
        assertEquals("STAFF", row.get("health_card_expiry_source"));
        assertEquals("source=desk", jdbc.queryForObject("select detail from audit_events where patient_id = ? and action = 'HEALTH_NUMBER_SET'", String.class, id));
        assertEquals("expiry", jdbc.queryForObject("select detail from audit_events where patient_id = ? and action = 'HEALTH_CARD_UPDATED'", String.class, id));
    }

    @Test
    void aNumberThatDoesNotFitTheBirthDateIsAWarningNeverARejection() throws Exception {
        MvcResult r = quick(body("Zzz-Test Warn", "Warn" + letters(), "1942-04-06",
                "\"healthNumber\":\"" + namFor(LocalDate.of(1942, 4, 7), false) + "\""));
        assertEquals(201, r.getResponse().getStatus(), raw(r));
        assertEquals("CARD_BIRTH_DATE_MISMATCH", json(r).get("warnings").get(0).asText());
    }

    @Test
    void ruleAOneNameAndTheSameBirthDateAnswers409WithCandidatesAndWritesNothing() throws Exception {
        String last = "Dupa" + letters();
        long existing = newPatientWith("Zzz-Test Alpha", last, "1943-05-06", null);
        // same birth date and last name
        MvcResult r = quick(body("Zzz-Test Other" + letters(), last, "1943-05-06", null));
        assertEquals(409, r.getResponse().getStatus(), raw(r));
        JsonNode j = json(r);
        assertEquals("POSSIBLE_DUPLICATE", j.get("error").asText());
        assertEquals(existing, j.get("details").get("candidates").get(0).get("patient").get("id").asLong());
        assertFalse(raw(r).contains("healthNumber"));
        assertEquals(1, countByLast(last));
        // same birth date and first name
        MvcResult byFirst = quick(body("Zzz-Test Alpha", "Zzz" + letters(), "1943-05-06", null));
        assertEquals(409, byFirst.getResponse().getStatus());
        assertEquals(existing, json(byFirst).get("details").get("candidates").get(0).get("patient").get("id").asLong());
        // a different birth date with only one name equal is not a duplicate
        assertEquals(201, quick(body("Zzz-Test Alpha", "Fine" + letters(), "1943-05-07", null)).getResponse().getStatus());
    }

    @Test
    void ruleBDayAndMonthSwappedWithTheSameNamesAnswers409() throws Exception {
        String last = "Dupb" + letters();
        long existing = newPatientWith("Zzz-Test Beta", last, "1944-03-05", null);
        MvcResult r = quick(body("Zzz-Test Beta", last, "1944-05-03", null));
        assertEquals(409, r.getResponse().getStatus(), raw(r));
        JsonNode c = json(r).get("details").get("candidates").get(0);
        assertEquals(existing, c.get("patient").get("id").asLong());
        assertEquals("NAME", c.get("matchedBy").asText());
        // swapped dates with a different first name do not trigger the rule
        assertEquals(201, quick(body("Zzz-Test Other" + letters(), last, "1944-05-03", null)).getResponse().getStatus());
    }

    @Test
    void ruleCSamePhoneAndSameFirstNameOrBirthDateAnswers409ButASiblingDoesNot() throws Exception {
        String phone = "450-555-" + String.format("%04d", (int) (Math.random() * 10000));
        String first = "Zzz-Test Gamma" + letters();
        long parent = newPatientWith(first, "Dupc" + letters(), "1945-06-07", phone);
        MvcResult byFirst = quick(body(first, "Different" + letters(), "2010-01-01", "\"phone\":\"" + phone + "\""));
        assertEquals(409, byFirst.getResponse().getStatus(), raw(byFirst));
        JsonNode c = json(byFirst).get("details").get("candidates").get(0);
        assertEquals(parent, c.get("patient").get("id").asLong());
        assertEquals("PHONE", c.get("matchedBy").asText());
        MvcResult byDob = quick(body("Zzz-Test Delta" + letters(), "Other" + letters(), "1945-06-07", "\"phone\":\"" + phone + "\""));
        assertEquals(409, byDob.getResponse().getStatus());
        // a sibling: the parent's phone, another first name, another birth date
        MvcResult sibling = quick(body("Zzz-Test Cadet" + letters(), "Other" + letters(), "2019-06-03", "\"phone\":\"" + phone + "\""));
        assertEquals(201, sibling.getResponse().getStatus(), raw(sibling));
    }

    @Test
    void confirmNewCreatesAndWritesOneDuplicateOverriddenRow() throws Exception {
        String last = "Conf" + letters();
        newPatientWith("Zzz-Test Conf", last, "1946-07-08", null);
        String payload = body("Zzz-Test Conf", last, "1946-07-08", "\"confirmNew\":true");
        MvcResult r = quick(payload);
        assertEquals(201, r.getResponse().getStatus(), raw(r));
        long id = json(r).get("patient").get("id").asLong();
        assertEquals(1, auditCount(id, "DUPLICATE_OVERRIDDEN"));
        assertEquals("kind=NAME_DOB", jdbc.queryForObject("select detail from audit_events where patient_id = ? and action = 'DUPLICATE_OVERRIDDEN'", String.class, id));
        assertEquals(2, countByLast(last));
        // a non-duplicate with confirmNew writes no override row
        long clean = json(quick(body("Zzz-Test Clean", "Clean" + letters(), "1946-07-09", "\"confirmNew\":true"))).get("patient").get("id").asLong();
        assertEquals(0, auditCount(clean, "DUPLICATE_OVERRIDDEN"));
    }

    @Test
    void aNumberOnAnotherFileAnswers409UnlessTheReasonOverridesIt() throws Exception {
        LocalDate parentDob = LocalDate.of(1980, 1, 20);
        long parent = newPatientWith("Zzz-Test Parent", "Par" + letters(), parentDob.toString(), null);
        String nam = namFor(parentDob, true);
        clinicalNumber(parent, nam);

        MvcResult inUse = quick(body("Zzz-Test Baby", "Baby" + letters(), "2026-06-01", "\"healthNumber\":\"" + nam + "\""));
        assertEquals(409, inUse.getResponse().getStatus(), raw(inUse));
        JsonNode j = json(inUse);
        assertEquals("HEALTH_NUMBER_IN_USE", j.get("error").asText());
        assertEquals(parent, j.get("details").get("candidates").get(0).get("patient").get("id").asLong());
        assertEquals("HEALTH_NUMBER", j.get("details").get("candidates").get(0).get("matchedBy").asText());
        assertFalse(raw(inUse).contains(nam));

        // a receptionist may use the infant reason, only for a child under one year
        MvcResult ok = quick(body("Zzz-Test Baby", "Baby" + letters(), "2026-06-01",
                "\"healthNumber\":\"" + nam + "\",\"sharedCardReason\":\"PARENT_CARD_CHILD_UNDER_1\""));
        assertEquals(201, ok.getResponse().getStatus(), raw(ok));
        long baby = json(ok).get("patient").get("id").asLong();
        assertEquals("PARENT_CARD_CHILD_UNDER_1", jdbc.queryForObject("select health_number_shared_reason from patients where id = ?", String.class, baby));
        assertEquals("kind=HEALTH_NUMBER; reason=PARENT_CARD_CHILD_UNDER_1",
                jdbc.queryForObject("select detail from audit_events where patient_id = ? and action = 'DUPLICATE_OVERRIDDEN'", String.class, baby));

        MvcResult tooOld = quick(body("Zzz-Test Kid", "Kid" + letters(), "2023-06-01",
                "\"healthNumber\":\"" + nam + "\",\"sharedCardReason\":\"PARENT_CARD_CHILD_UNDER_1\""));
        assertEquals(400, tooOld.getResponse().getStatus());
        assertEquals("allowed only for a child under one year", json(tooOld).get("fieldErrors").get("sharedCardReason").asText());
        MvcResult other = quick(body("Zzz-Test Kid", "Kid" + letters(), "2023-06-01",
                "\"healthNumber\":\"" + nam + "\",\"sharedCardReason\":\"OTHER\""));
        assertEquals(403, other.getResponse().getStatus());
        // a clinical role may use OTHER
        MvcResult admin = as(asRole(com.aftercare.aftercareapi.Enums.AccessRole.ADMIN), org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/patients/quick")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(body("Zzz-Test Kid", "Kid" + letters(), "2023-06-01", "\"healthNumber\":\"" + nam + "\",\"sharedCardReason\":\"OTHER\"")));
        assertEquals(201, admin.getResponse().getStatus(), raw(admin));
    }

    @Test
    void copyContactFromCopiesPhoneEmailLanguageAndConsentAndAColdSiblingGetsNoDuplicateWarning() throws Exception {
        String phone = "514-555-" + String.format("%04d", (int) (Math.random() * 10000));
        MvcResult reg = call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/patients/register")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content("{\"firstName\":\"Zzz-Test Elder\",\"lastName\":\"Fam" + letters() + "\",\"email\":\"zzz.fam@example.com\",\"phone\":\"" + phone + "\",\"dateOfBirth\":\"2015-02-02\"}"));
        long source = json(reg).get("id").asLong();
        consent(source, "GRANTED", "SMS", "EN");

        MvcResult r = quick(body("Zzz-Test Cadet", "Fam" + letters(), "2019-06-03", "\"copyContactFrom\":" + source));
        assertEquals(201, r.getResponse().getStatus(), raw(r));
        long id = json(r).get("patient").get("id").asLong();
        JsonNode copy = json(call(get("/api/patients/" + id)));
        assertEquals(phone, copy.get("phone").asText());
        assertEquals("zzz.fam@example.com", copy.get("email").asText());
        JsonNode prefs = json(call(get("/api/patients/" + id + "/contact-preferences")));
        assertEquals("GRANTED", prefs.get("contactConsent").asText());
        assertEquals("EN", prefs.get("language").asText());
        assertEquals("source=desk; copiedContact", jdbc.queryForObject("select detail from audit_events where patient_id = ? and action = 'PATIENT_CREATED'", String.class, id));
        assertEquals("contactConsent; via=desk", jdbc.queryForObject("select detail from audit_events where patient_id = ? and action = 'CONTACT_PREFERENCES_UPDATED'", String.class, id));

        // explicit request values win
        long other = json(quick(body("Zzz-Test Third", "Fam" + letters(), "2021-01-04",
                "\"copyContactFrom\":" + source + ",\"phone\":\"418-555-0177\",\"contactConsent\":\"WITHDRAWN\""))).get("patient").get("id").asLong();
        assertEquals("418-555-0177", json(call(get("/api/patients/" + other))).get("phone").asText());
        assertEquals("WITHDRAWN", json(call(get("/api/patients/" + other + "/contact-preferences"))).get("contactConsent").asText());

        MvcResult missing = quick(body("Zzz-Test Lost", "Lost" + letters(), "2020-02-02", "\"copyContactFrom\":987654321"));
        assertEquals(400, missing.getResponse().getStatus());
        assertEquals("not found", json(missing).get("fieldErrors").get("copyContactFrom").asText());
    }

    @Test
    void consentFromTheRequestIsRecordedAsAFirstAnswerAndAPhoneOnlyFileGetsSms() throws Exception {
        MvcResult r = quick(body("Zzz-Test Consent", "Cons" + letters(), "1947-08-09", "\"phone\":\"514-555-0188\",\"contactConsent\":\"GRANTED\""));
        assertEquals(201, r.getResponse().getStatus(), raw(r));
        JsonNode p = json(r).get("patient");
        assertEquals("GRANTED", p.get("contactConsent").asText());
        assertEquals("SMS", p.get("preferredChannel").asText());
        long id = p.get("id").asLong();
        Map<String, Object> row = jdbc.queryForMap("select contact_consent_updated_by_sub from patients where id = ?", id);
        assertEquals(sub, row.get("contact_consent_updated_by_sub"));
        // A-45: a first collection at creation is not a contact change: no re-grant row, no notice to an "old" contact
        assertEquals(0, (long) jdbc.queryForObject("select count(*) from audit_events where patient_id = ? and action = 'CONTACT_CONSENT_REGRANTED'", Long.class, id));
        assertEquals(0, (long) jdbc.queryForObject("select count(*) from notification_outbox where patient_id = ? and template_key = 'CONTACT_CHANGED_NOTICE'", Long.class, id));
        MvcResult bad = quick(body("Zzz-Test Consent", "Cons" + letters(), "1947-08-09", "\"contactConsent\":\"UNKNOWN\""));
        assertEquals(400, bad.getResponse().getStatus());
        assertTrue(json(bad).get("fieldErrors").has("contactConsent"));
    }

    @Test
    void everyFieldErrorIsReportedAtOnceAndNothingIsEchoed() throws Exception {
        String payload = "{\"firstName\":\"TREM 6854 1212\",\"lastName\":\"\",\"phone\":\"abc\",\"email\":\"nope\","
                + "\"healthNumber\":\"ZZZ9999\",\"cardExpiry\":\"03/27\"}";
        MvcResult r = quick(payload);
        assertEquals(400, r.getResponse().getStatus());
        JsonNode f = json(r).get("fieldErrors");
        for (String k : List.of("firstName", "lastName", "dateOfBirth", "phone", "email", "healthNumber", "cardExpiry")) {
            assertTrue(f.has(k), k + " in " + f);
        }
        assertEquals("looks like a health number", f.get("firstName").asText());
        assertEquals("is required", f.get("dateOfBirth").asText());
        assertEquals("must be YYYY-MM", f.get("cardExpiry").asText());
        assertFalse(raw(r).contains("TREM 6854"));
        assertFalse(raw(r).contains("ZZZ9999"));

        for (String dob : new String[]{"2099-01-01", "1899-12-31"}) {
            MvcResult d = quick(body("Zzz-Test Dob", "Dob" + letters(), dob, null));
            assertEquals(400, d.getResponse().getStatus(), dob);
            assertTrue(json(d).get("fieldErrors").has("dateOfBirth"));
        }
        assertEquals(400, quick("{}").getResponse().getStatus());
    }

    @Test
    void aNumberShapedLastNameInAnyLayoutIsRefused() throws Exception {
        MvcResult r = quick(body("Zzz-Test Ok", "TREM68541212", "1948-09-10", null));
        assertEquals(400, r.getResponse().getStatus());
        assertEquals("looks like a health number", json(r).get("fieldErrors").get("lastName").asText());
    }

    @Test
    void theRequestRecordNeverPrintsItsContent() {
        QuickPatientRequest req = new QuickPatientRequest("A", "B", LocalDate.of(2000, 1, 1), null, null, null, null, null,
                "TREM68541212", "2027-03", null, null);
        assertEquals("QuickPatientRequest[***]", req.toString());
    }
}
