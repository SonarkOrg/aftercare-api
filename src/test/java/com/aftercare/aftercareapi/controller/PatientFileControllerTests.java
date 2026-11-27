package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

class PatientFileControllerTests extends IntegrationTest {

    private static String patientBody(String last, String dob) {
        return """
                {"firstName":"Test","lastName":"%s","email":"t@example.com","phone":"514-555-0100"%s}""".formatted(last, dob == null ? "" : ",\"dateOfBirth\":\"" + dob + "\"");
    }

    private MvcResult doPut(String url, String body) throws Exception {
        return call(put(url).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private MvcResult doPost(String url, String body) throws Exception {
        return call(post(url).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void putUpdatesDateOfBirthAndAuditsFieldNames() throws Exception {
        long id = newPatient();
        MvcResult r = doPut("/api/patients/" + id, patientBody("Patient", "1980-05-05"));
        assertEquals(200, r.getResponse().getStatus());
        assertEquals("1980-05-05", json(r).get("dateOfBirth").asText());
        assertEquals("1980-05-05", json(call(get("/api/patients/" + id))).get("dateOfBirth").asText());
        assertEquals(200, doPut("/api/patients/" + id, patientBody("Renamed", "1980-05-05")).getResponse().getStatus());
        // PRIV-A-02: the GET of the file is audited too (PATIENT_FILE_VIEWED); this test is about the update rows
        List<Map<String, Object>> rows = auditRows(id).stream().filter(row -> !"PATIENT_FILE_VIEWED".equals(row.get("action"))).toList();
        assertEquals("source=form", rows.get(0).get("detail")); // registration is audited since phase 1B
        assertEquals("dateOfBirth", rows.get(1).get("detail"));
        assertEquals("lastName", rows.get(2).get("detail"));
        assertEquals(404, doPut("/api/patients/987654321", patientBody("X", null)).getResponse().getStatus());
    }

    @Test
    void futureOrTodayDateOfBirthIsRejected() throws Exception {
        long id = newPatient();
        for (String dob : new String[]{"2027-01-01", "2026-10-14", "1899-12-31"}) {
            MvcResult r = doPut("/api/patients/" + id, patientBody("Patient", dob));
            assertEquals(400, r.getResponse().getStatus(), dob);
            assertTrue(json(r).get("fieldErrors").has("dateOfBirth"));
        }
    }

    @Test
    void healthNumberLifecycle() throws Exception {
        long id = newPatient();
        // a number unique to this test: the same number on two files is refused (HEALTH_NUMBER_IN_USE) since phase 1B
        String nam = uniqueNam();
        assertFalse(json(call(get("/api/patients/" + id + "/medical"))).get("healthNumberOnFile").asBoolean());

        MvcResult set = doPut("/api/patients/" + id + "/health-number", "{\"healthNumber\":\"" + nam.substring(0, 4).toLowerCase() + " " + nam.substring(4, 8) + "-" + nam.substring(8) + "\"}");
        assertEquals(200, set.getResponse().getStatus());
        assertEquals("{\"healthNumberOnFile\":true}", set.getResponse().getContentAsString());
        String enc = jdbc.queryForObject("select health_number_enc from patients where id = ?", String.class, id);
        assertTrue(enc.startsWith("v1:"));
        assertFalse(enc.contains(nam));
        assertTrue(json(call(get("/api/patients/" + id + "/medical"))).get("healthNumberOnFile").asBoolean());

        MvcResult bad = doPut("/api/patients/" + id + "/health-number", "{\"healthNumber\":\"ZZZ9999\"}");
        assertEquals(400, bad.getResponse().getStatus());
        assertEquals("must be a valid RAMQ number (4 letters, 8 digits)", json(bad).get("fieldErrors").get("healthNumber").asText());
        assertFalse(bad.getResponse().getContentAsString().contains("ZZZ9999"));

        assertEquals(400, doPost("/api/patients/" + id + "/health-number/reveal", "{\"reason\":\"\"}").getResponse().getStatus());
        assertEquals(400, doPost("/api/patients/" + id + "/health-number/reveal", "{}").getResponse().getStatus());
        MvcResult reveal = doPost("/api/patients/" + id + "/health-number/reveal", "{\"reason\":\"Billing check\"}");
        assertEquals(200, reveal.getResponse().getStatus());
        assertEquals(nam, json(reveal).get("healthNumber").asText());
        assertEquals("no-store", reveal.getResponse().getHeader("Cache-Control"));
        Map<String, Object> row = auditRows(id).stream().filter(x -> "HEALTH_NUMBER_REVEALED".equals(x.get("action"))).findFirst().orElseThrow();
        assertEquals("reason: Billing check", row.get("detail"));
        for (Map<String, Object> a : auditRows(id)) {
            assertFalse(String.valueOf(a.get("detail")).contains(nam.substring(0, 8)));
        }

        assertEquals(204, call(delete("/api/patients/" + id + "/health-number")).getResponse().getStatus());
        MvcResult gone = doPost("/api/patients/" + id + "/health-number/reveal", "{\"reason\":\"Billing check\"}");
        assertEquals(404, gone.getResponse().getStatus());
        assertEquals("No health number on file", json(gone).get("message").asText());
        assertEquals(1, auditCount(id, "HEALTH_NUMBER_CLEARED"));
    }

    @Test
    void medicalViewIsAuditedOnlyWhenPatientExists() throws Exception {
        long id = newPatient();
        assertEquals(200, call(get("/api/patients/" + id + "/medical")).getResponse().getStatus());
        assertEquals(1, auditCount(id, "PATIENT_FILE_VIEWED"));
        long missing = 987654321L;
        assertEquals(404, call(get("/api/patients/" + missing + "/medical")).getResponse().getStatus());
        assertEquals(0, jdbc.queryForObject("select count(*) from audit_events where patient_id = ?", Long.class, missing));
    }

    @Test
    void clinicalSetMaintainsTheBlindIndexAndTheSetFieldsAndDeleteClearsEverything() throws Exception {
        long id = newPatient();
        String nam = uniqueNam();
        MvcResult set = doPut("/api/patients/" + id + "/health-number", "{\"healthNumber\":\"" + nam + "\"}");
        assertEquals(200, set.getResponse().getStatus());
        java.util.Map<String, Object> row = jdbc.queryForMap("select health_number_hash, health_number_set_source, health_number_set_by_sub, health_number_set_at, health_number_shared_reason from patients where id = ?", id);
        assertEquals(64, ((String) row.get("health_number_hash")).length());
        assertEquals("CLINICAL", row.get("health_number_set_source"));
        assertEquals("auth0|nurse-a", row.get("health_number_set_by_sub"));
        assertNotNull(row.get("health_number_set_at"));
        assertNull(row.get("health_number_shared_reason"));
        // the clinical audit row keeps its null detail
        assertNull(jdbc.queryForObject("select detail from audit_events where patient_id = ? and action = 'HEALTH_NUMBER_SET'", String.class, id));

        // desk attributes that the clinical delete must clear too
        jdbc.update("update patients set health_card_expiry_year = 2028, health_card_expiry_month = 2, health_card_expiry_source = 'STAFF', "
                + "health_card_seen_at = now(), health_card_seen_by_sub = 'x', health_number_shared_reason = 'OTHER' where id = ?", id);
        assertEquals(204, call(delete("/api/patients/" + id + "/health-number")).getResponse().getStatus());
        java.util.Map<String, Object> cleared = jdbc.queryForMap("select health_number_enc, health_number_hash, health_number_set_source, health_number_shared_reason, health_card_expiry_year, health_card_expiry_month, health_card_expiry_source, health_card_seen_at, health_card_seen_by_sub from patients where id = ?", id);
        for (var e : cleared.entrySet()) {
            assertNull(e.getValue(), e.getKey());
        }
    }

    @Test
    void clinicalSetOfANumberOnAnotherFileAnswers409UnlessASharedReasonIsGiven() throws Exception {
        long a = newPatient();
        long b = newPatient();
        String nam = uniqueNam();
        assertEquals(200, doPut("/api/patients/" + a + "/health-number", "{\"healthNumber\":\"" + nam + "\"}").getResponse().getStatus());
        MvcResult r = doPut("/api/patients/" + b + "/health-number", "{\"healthNumber\":\"" + nam + "\"}");
        assertEquals(409, r.getResponse().getStatus());
        assertEquals("HEALTH_NUMBER_IN_USE", json(r).get("error").asText());
        assertEquals(a, json(r).get("details").get("candidates").get(0).get("patient").get("id").asLong());
        assertFalse(r.getResponse().getContentAsString().contains(nam));
        assertNull(jdbc.queryForObject("select health_number_enc from patients where id = ?", String.class, b));
        // setting the same number on its own file again is not "in use"
        assertEquals(200, doPut("/api/patients/" + a + "/health-number", "{\"healthNumber\":\"" + nam + "\"}").getResponse().getStatus());

        MvcResult ok = doPut("/api/patients/" + b + "/health-number", "{\"healthNumber\":\"" + nam + "\",\"sharedCardReason\":\"OTHER\"}");
        assertEquals(200, ok.getResponse().getStatus(), ok.getResponse().getContentAsString());
        assertEquals("OTHER", jdbc.queryForObject("select health_number_shared_reason from patients where id = ?", String.class, b));
        assertEquals("kind=HEALTH_NUMBER; reason=OTHER", jdbc.queryForObject("select detail from audit_events where patient_id = ? and action = 'DUPLICATE_OVERRIDDEN'", String.class, b));
    }

    @Test
    void medicalCarriesTheCardExpiryStatusAndSeenTime() throws Exception {
        long id = newPatient();
        JsonNode none = json(call(get("/api/patients/" + id + "/medical")));
        assertTrue(none.get("cardExpiry").isNull());
        assertEquals("NONE", none.get("cardStatus").asText());
        assertEquals(200, doPut("/api/patients/" + id + "/health-number", "{\"healthNumber\":\"" + uniqueNam() + "\"}").getResponse().getStatus());
        assertEquals("UNKNOWN", json(call(get("/api/patients/" + id + "/medical"))).get("cardStatus").asText());
        jdbc.update("update patients set health_card_expiry_year = 2027, health_card_expiry_month = 3, health_card_seen_at = now() where id = ?", id);
        JsonNode m = json(call(get("/api/patients/" + id + "/medical")));
        assertEquals("2027-03", m.get("cardExpiry").asText());
        assertEquals("OK", m.get("cardStatus").asText());
        assertFalse(m.get("cardSeenAt").isNull());
    }
}
