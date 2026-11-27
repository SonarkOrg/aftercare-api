package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Models.Patient;
import com.aftercare.aftercareapi.Enums.AppointmentStatus;
import com.aftercare.aftercareapi.Services.PhiCrypto;
import com.aftercare.aftercareapi.support.DeskTestData;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** POST /api/patients/search (spec 11.3). Every test creates its own « Zzz-Test » patients and asserts on their ids only. */
class PatientSearchTests extends DeskTestData {

    @Autowired
    PhiCrypto crypto;

    private MvcResult search(String sub, String body) throws Exception {
        return send(staffAs(sub), "POST", "/api/patients/search", body);
    }

    private static List<Long> ids(JsonNode list) {
        List<Long> out = new ArrayList<>();
        list.forEach(m -> out.add(m.get("patient").get("id").asLong()));
        return out;
    }

    @Test
    void aNumberFindsItsFileAndTheAuditRowHasNoQuery() throws Exception {
        LocalDate dob = LocalDate.of(1931, 3, 4);
        long id = newPatientWith("Zzz-Test Nam", "Search" + letters(), dob.toString(), null);
        String nam = namFor(dob, false);
        clinicalNumber(id, nam);
        String sub = newStaffSub("RECEPTION");

        MvcResult r = search(sub, "{\"healthNumber\":\"" + nam.substring(0, 4) + " " + nam.substring(4) + "\"}");
        assertEquals(200, r.getResponse().getStatus(), raw(r));
        assertEquals("no-store", r.getResponse().getHeader("Cache-Control"));
        JsonNode j = json(r);
        assertEquals("HEALTH_NUMBER", j.get("mode").asText());
        assertEquals(List.of(id), ids(j.get("matches")));
        assertEquals("HEALTH_NUMBER", j.get("matches").get(0).get("matchedBy").asText());
        assertEquals(0, j.get("candidates").size());
        assertEquals(0, j.get("warnings").size());
        assertTrue(j.get("matches").get(0).get("patient").get("card").get("onFile").asBoolean());

        List<Map<String, Object>> rows = jdbc.queryForList("select detail, patient_id, probe_hash, resource_type, action from audit_events where actor_sub = ?", sub);
        assertEquals(1, rows.size());
        assertEquals("PATIENT_SEARCHED", rows.get(0).get("action"));
        assertEquals("by=HEALTH_NUMBER; results=1", rows.get(0).get("detail"));
        assertEquals(id, ((Number) rows.get(0).get("patient_id")).longValue());
        assertNull(rows.get(0).get("probe_hash"));
    }

    @Test
    void anUnknownNumberKeepsTheShapeAndWritesOneProbeRowWithoutPatient() throws Exception {
        String nam = namFor(LocalDate.of(1932, 5, 6), false);
        String sub = newStaffSub("RECEPTION");
        MvcResult r = search(sub, "{\"healthNumber\":\"" + nam + "\"}");
        assertEquals(200, r.getResponse().getStatus());
        JsonNode j = json(r);
        assertEquals(0, j.get("matches").size());
        assertEquals(0, j.get("candidates").size());
        assertTrue(j.get("warnings").isArray());
        assertEquals("HEALTH_NUMBER", j.get("mode").asText());

        List<Map<String, Object>> rows = jdbc.queryForList("select patient_id, probe_hash, detail from audit_events where actor_sub = ?", sub);
        assertEquals(1, rows.size());
        assertNull(rows.get(0).get("patient_id"));
        assertEquals(crypto.keyedHash("aftercare/audit-probe/v1", nam), rows.get(0).get("probe_hash"));
        assertEquals("by=HEALTH_NUMBER; results=0", rows.get(0).get("detail"));
        assertFalse(rows.get(0).toString().contains(nam));
    }

    @Test
    void candidatesAreFilesWithoutANumberBornOnTheCardDateAtMostFive() throws Exception {
        LocalDate dob = LocalDate.of(1933, 7, 8);
        List<Long> without = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            without.add(newPatientWith("Zzz-Test Cand" + i, "Cand" + letters(), dob.toString(), null));
        }
        long withNumber = newPatientWith("Zzz-Test HasNam", "Cand" + letters(), dob.toString(), null);
        clinicalNumber(withNumber, namFor(dob, false));
        String sub = newStaffSub("RECEPTION");

        JsonNode j = json(search(sub, "{\"healthNumber\":\"" + namFor(dob, true) + "\"}"));
        assertEquals(0, j.get("matches").size());
        List<Long> cand = ids(j.get("candidates"));
        assertEquals(5, cand.size());
        assertTrue(without.containsAll(cand), "only files without a number: " + cand);
        assertFalse(cand.contains(withNumber));
        j.get("candidates").forEach(c -> assertEquals("CARD_BIRTH_DATE", c.get("matchedBy").asText()));
        assertEquals(5, jdbc.queryForObject("select count(*) from audit_events where actor_sub = ? and patient_id is not null", Integer.class, sub));
    }

    @Test
    void twoFilesWithOneNumberGiveSharedCardAndABirthDateMismatchIsAWarning() throws Exception {
        LocalDate dob = LocalDate.of(1934, 9, 10);
        long a = newPatientWith("Zzz-Test Shared", "A" + letters(), dob.toString(), null);
        long b = newPatientWith("Zzz-Test Shared", "B" + letters(), "2026-06-01", null);
        String nam = namFor(dob, false);
        clinicalNumber(a, nam);
        MvcResult second = call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/patients/" + b + "/health-number")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content("{\"healthNumber\":\"" + nam + "\",\"sharedCardReason\":\"OTHER\"}"));
        assertEquals(200, second.getResponse().getStatus(), raw(second));
        String sub = newStaffSub("RECEPTION");

        JsonNode j = json(search(sub, "{\"healthNumber\":\"" + nam + "\"}"));
        assertEquals(List.of(a, b), ids(j.get("matches")).stream().sorted().toList());
        assertEquals(List.of("SHARED_CARD"), List.of(j.get("warnings").get(0).asText()));
        assertEquals(1, j.get("warnings").size());

        // one file whose birth date does not fit the number
        LocalDate other = LocalDate.of(1935, 1, 2);
        long c = newPatientWith("Zzz-Test Mismatch", "C" + letters(), other.toString(), null);
        String nam2 = namFor(LocalDate.of(1935, 1, 3), false);
        clinicalNumber(c, nam2);
        JsonNode k = json(search(sub, "{\"healthNumber\":\"" + nam2 + "\"}"));
        assertEquals(List.of(c), ids(k.get("matches")));
        assertEquals("CARD_BIRTH_DATE_MISMATCH", k.get("warnings").get(0).asText());
    }

    @Test
    void namesAreFoundByPartsPrefixesAndAbbreviations() throws Exception {
        String s = letters();
        long hyphen = newPatientWith("Zzz-Test Marie", "Zzzgagnon" + s + "-Zzztremblay" + s, null, null);
        long particle = newPatientWith("Zzz-Test Paul", "De La Zzztour" + s, null, null);
        long compound = newPatientWith("Zzzjean" + s + "-François", "Zzz-Test", null, null);
        long saint = newPatientWith("Zzzsaintly" + s, "Saint-Pierre", null, null);
        String sub = newStaffSub("RECEPTION");

        assertTrue(ids(json(search(sub, "{\"query\":\"zzztremblay" + s + "\"}")).get("matches")).contains(hyphen));
        assertTrue(ids(json(search(sub, "{\"query\":\"zzzgagnon" + s + " zzztremblay" + s + "\"}")).get("matches")).contains(hyphen));
        assertTrue(ids(json(search(sub, "{\"query\":\"de la zzztour" + s + "\"}")).get("matches")).contains(particle));
        assertTrue(ids(json(search(sub, "{\"query\":\"zzzjean" + s + " fr\"}")).get("matches")).contains(compound));
        assertTrue(ids(json(search(sub, "{\"query\":\"zzzjean" + s + "fr\"}")).get("matches")).contains(compound));
        assertTrue(ids(json(search(sub, "{\"query\":\"st pierre zzzsaintly" + s + "\"}")).get("matches")).contains(saint));
        assertFalse(ids(json(search(sub, "{\"query\":\"zzztremblay" + s + " paul\"}")).get("matches")).contains(hyphen));
        JsonNode hit = json(search(sub, "{\"query\":\"zzzsaintly" + s + "\"}")).get("matches").get(0);
        assertEquals("NAME", hit.get("matchedBy").asText());
    }

    @Test
    void aBirthDateAloneAndWithANameWorkAndPhoneFindsByLastDigits() throws Exception {
        LocalDate dob = LocalDate.of(1936, 11, 12);
        String last = "Zzzdob" + letters();
        String phone = "438-555-" + String.format("%04d", (int) (Math.random() * 10000));
        long id = newPatientWith("Zzz-Test Dob", last, dob.toString(), phone);
        long other = newPatientWith("Zzz-Test Dob", last, "1936-11-13", null);
        String sub = newStaffSub("RECEPTION");

        JsonNode both = json(search(sub, "{\"query\":\"" + last + "\",\"dateOfBirth\":\"1936-11-12\"}"));
        assertEquals(List.of(id), ids(both.get("matches")));
        JsonNode dobOnly = json(search(sub, "{\"dateOfBirth\":\"1936-11-12\"}"));
        assertTrue(ids(dobOnly.get("matches")).contains(id));
        assertEquals("DOB", dobOnly.get("matches").get(0).get("matchedBy").asText());
        assertFalse(ids(dobOnly.get("matches")).contains(other));

        String digits = phone.replaceAll("\\D", "");
        JsonNode full = json(search(sub, "{\"phoneDigits\":\"" + digits + "\"}"));
        assertEquals("PHONE", full.get("mode").asText());
        assertEquals(List.of(id), ids(full.get("matches")));
        JsonNode last4 = json(search(sub, "{\"phoneDigits\":\"" + digits.substring(6) + "\"}"));
        assertTrue(ids(last4.get("matches")).contains(id));
        assertEquals("PHONE", last4.get("matches").get(0).get("matchedBy").asText());
    }

    @Test
    void aSearchReturnsAtMostEightAndOpenAppointmentsComeFirst() throws Exception {
        String last = "Zzzmany" + letters();
        List<Long> all = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            all.add(newPatientWith("Zzz-Test M" + i, last, null, null));
        }
        long lastOne = all.get(9);
        Patient ref = new Patient();
        ref.setId(lastOne);
        long appt = newTodayAppointment(ref, LocalTime.of(15, 0), AppointmentStatus.SCHEDULED);
        String sub = newStaffSub("RECEPTION");

        JsonNode j = json(search(sub, "{\"query\":\"" + last + "\"}"));
        assertEquals(8, j.get("matches").size());
        JsonNode first = j.get("matches").get(0);
        assertEquals(lastOne, first.get("patient").get("id").asLong());
        assertEquals(appt, first.get("todayAppointments").get(0).get("appointmentId").asLong());
        assertFalse(first.get("todayAppointments").get(0).get("arrived").asBoolean());
        assertEquals(0, j.get("matches").get(1).get("todayAppointments").size());
    }

    @Test
    void badRequestsAreRefusedWithoutEchoingTheirContent() throws Exception {
        String sub = newStaffSub("RECEPTION");
        for (String body : new String[]{"{}", "{\"query\":\"a\"}", "{\"query\":\"-\"}", "{\"phoneDigits\":\"12\"}",
                "{\"phoneDigits\":\"12345678901\"}", "{\"healthNumber\":\"ZZZ9999\"}",
                "{\"query\":\"abc\",\"phoneDigits\":\"1234\"}", "{\"healthNumber\":\"" + namFor(LocalDate.of(1937, 1, 1), false) + "\",\"query\":\"abc\"}"}) {
            MvcResult r = search(sub, body);
            assertEquals(400, r.getResponse().getStatus(), body);
            assertEquals("VALIDATION_FAILED", json(r).get("error").asText());
            assertFalse(raw(r).contains("ZZZ9999"));
        }
        assertEquals("query, dateOfBirth, phoneDigits or healthNumber is required",
                json(search(sub, "{}")).get("fieldErrors").get("query").asText());
        assertEquals("must be at least 2 characters", json(search(sub, "{\"query\":\"a\"}")).get("fieldErrors").get("query").asText());
        assertEquals("must be 4 to 10 digits", json(search(sub, "{\"phoneDigits\":\"12\"}")).get("fieldErrors").get("phoneDigits").asText());
        assertEquals("must be a valid RAMQ number (4 letters, 8 digits)",
                json(search(sub, "{\"healthNumber\":\"ZZZ9999\"}")).get("fieldErrors").get("healthNumber").asText());
    }

    @Test
    void theRequestRecordNeverPrintsItsContent() {
        var req = new com.aftercare.aftercareapi.Models.Dto.PatientSearchRequest("TREM68541212", "marie", LocalDate.of(1968, 4, 12), "0102");
        assertEquals("PatientSearchRequest[***]", req.toString());
    }

    @Test
    void theCardLookupLimitAnswers429WithRetryAfterAndOneAuditRowAndNameSearchStillWorks() throws Exception {
        String sub = newStaffSub("RECEPTION");
        String nam = namFor(LocalDate.of(1938, 2, 3), false);
        String body = "{\"healthNumber\":\"" + nam + "\"}";
        for (int i = 0; i < 120; i++) {
            assertEquals(200, search(sub, body).getResponse().getStatus(), "lookup " + i);
        }
        MvcResult limited = search(sub, body);
        assertEquals(429, limited.getResponse().getStatus());
        assertNotNull(limited.getResponse().getHeader("Retry-After"));
        JsonNode j = json(limited);
        assertEquals("RATE_LIMITED", j.get("error").asText());
        assertEquals("Too many card lookups; search by name", j.get("message").asText());
        assertEquals(Long.parseLong(limited.getResponse().getHeader("Retry-After")), j.get("details").get("retryAfterSeconds").asLong());
        assertEquals(429, search(sub, body).getResponse().getStatus());
        assertEquals(1, jdbc.queryForObject("select count(*) from audit_events where actor_sub = ? and action = 'SEARCH_LIMIT_REACHED'", Integer.class, sub));
        assertEquals("kind=card", jdbc.queryForObject("select detail from audit_events where actor_sub = ? and action = 'SEARCH_LIMIT_REACHED'", String.class, sub));
        assertEquals(200, search(sub, "{\"query\":\"zzzlimited\"}").getResponse().getStatus());
        // a different staff member has their own bucket
        assertEquals(200, search(newStaffSub("RECEPTION"), body).getResponse().getStatus());
    }

    @Test
    void theNameSearchLimitAnswers429AndTheCardLookupStillWorks() throws Exception {
        String sub = newStaffSub("RECEPTION");
        for (int i = 0; i < 300; i++) {
            assertEquals(200, search(sub, "{\"query\":\"zzzlimited\"}").getResponse().getStatus(), "search " + i);
        }
        MvcResult limited = search(sub, "{\"query\":\"zzzlimited\"}");
        assertEquals(429, limited.getResponse().getStatus());
        assertEquals("Too many searches; try again later", json(limited).get("message").asText());
        assertNotNull(limited.getResponse().getHeader("Retry-After"));
        assertEquals(1, jdbc.queryForObject("select count(*) from audit_events where actor_sub = ? and action = 'SEARCH_LIMIT_REACHED'", Integer.class, sub));
        assertEquals("kind=name", jdbc.queryForObject("select detail from audit_events where actor_sub = ? and action = 'SEARCH_LIMIT_REACHED'", String.class, sub));
        assertEquals(200, search(sub, "{\"healthNumber\":\"" + namFor(LocalDate.of(1938, 2, 4), false) + "\"}").getResponse().getStatus());
    }

    @Test
    void unauthenticatedAndDeniedCallersAreRefused() throws Exception {
        assertEquals(401, mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/patients/search")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"query\":\"abc\"}")).andReturn().getResponse().getStatus());
        assertEquals(403, search(SUB_UNLINKED, "{\"query\":\"abc\"}").getResponse().getStatus());
    }
}
