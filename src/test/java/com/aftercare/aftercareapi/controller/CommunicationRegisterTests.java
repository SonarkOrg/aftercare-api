package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.support.IntegrationTest;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CommunicationRegisterTests extends IntegrationTest {

    @Test
    void thereIsNoUpdateOrDeletePathEvenForAdmin() throws Exception {
        mockMvc.perform(put("/api/patients/999999/communications/1").with(asRole(AccessRole.ADMIN))
                .contentType("application/json").content("{}")).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/patients/999999/communications/1").with(asRole(AccessRole.ADMIN))).andExpect(status().isForbidden());
    }

    private final java.util.List<Long> patients = new java.util.ArrayList<>();

    @AfterEach
    void cleanup() {
        for (long p : patients) {
            jdbc.update("delete from communication_register where patient_id = ?", p);
        }
    }

    private long patient(String last) throws Exception {
        long id = newPatientMinimal("Zzz-Test", last + "-" + uniq().replaceAll("[0-9]", "x"));
        patients.add(id);
        return id;
    }

    private static String body(String date) {
        return "{\"communicatedOn\":\"" + date + "\",\"nature\":\"DOCUMENT\",\"recipientKind\":\"INSURER\","
                + "\"recipientName\":\"Zzz-Test Assureur Secret\",\"purpose\":\"Zzz but secret\",\"justification\":\"Zzz base secret\"}";
    }

    @Test
    void aNursePostsAnEntryAndOneAuditRowWithoutPhiIsWritten() throws Exception {
        long p = patient("Post");
        var r = mockMvc.perform(post("/api/patients/" + p + "/communications").with(asRole(AccessRole.NURSE))
                .contentType("application/json").content(body("2026-10-01"))).andExpect(status().isCreated()).andReturn();
        JsonNode out = om.readTree(r.getResponse().getContentAsString());
        assertEquals("MANUAL", out.get("source").asText());
        assertEquals("DOCUMENT", out.get("nature").asText());
        assertEquals("Zzz-Test Assureur Secret", out.get("recipientName").asText());
        assertNull(out.get("recordedBySub"));
        Map<String, Object> row = jdbc.queryForMap("select source, recorded_by_sub, recorded_by_name from communication_register where id = ?", out.get("id").asLong());
        assertEquals("MANUAL", row.get("SOURCE"));
        assertEquals(SUB_NURSE, row.get("RECORDED_BY_SUB"));
        List<Map<String, Object>> audit = jdbc.queryForList("select detail, resource_type, resource_id from audit_events where action = 'COMMUNICATION_RECORDED' and patient_id = ?", p);
        assertEquals(1, audit.size());
        assertEquals("nature=DOCUMENT; recipient=INSURER", audit.get(0).get("DETAIL"));
        assertEquals("COMMUNICATION", audit.get(0).get("RESOURCE_TYPE"));
        assertEquals(out.get("id").asLong(), ((Number) audit.get(0).get("RESOURCE_ID")).longValue());
    }

    @Test
    void anEmptyBodyIs400EvenForAnUnknownPatientButAValidBodyOnAnUnknownPatientIs404() throws Exception {
        mockMvc.perform(post("/api/patients/999999/communications").with(asRole(AccessRole.NURSE)).contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/patients/999999/communications").with(asRole(AccessRole.NURSE)).contentType("application/json").content(body("2026-10-01")))
                .andExpect(status().isNotFound());
    }

    @Test
    void allFieldErrorsAreListedAtOnceAndNothingIsWritten() throws Exception {
        long p = patient("Bad");
        String bad = "{\"communicatedOn\":\"2099-01-01\",\"nature\":\"OTHER\",\"recipientKind\":\"INSURER\",\"recipientName\":\"\","
                + "\"purpose\":\"ok purpose\",\"justification\":\"ok basis\",\"correctsId\":123456789}";
        var r = mockMvc.perform(post("/api/patients/" + p + "/communications").with(asRole(AccessRole.NURSE)).contentType("application/json").content(bad))
                .andExpect(status().isBadRequest()).andReturn();
        JsonNode fe = om.readTree(r.getResponse().getContentAsString()).get("fieldErrors");
        assertTrue(fe.has("communicatedOn") && fe.has("natureDetail") && fe.has("recipientName"), fe.toString());
        assertEquals(0, jdbc.queryForObject("select count(*) from communication_register where patient_id = ?", Integer.class, p));
        assertEquals(0, jdbc.queryForObject("select count(*) from audit_events where action = 'COMMUNICATION_RECORDED' and patient_id = ?", Integer.class, p));
    }

    @Test
    void aCorrectionOfAnotherPatientsEntryIsRefused() throws Exception {
        long p1 = patient("Un");
        long p2 = patient("Deux");
        long other = om.readTree(mockMvc.perform(post("/api/patients/" + p2 + "/communications").with(asRole(AccessRole.NURSE))
                .contentType("application/json").content(body("2026-10-01"))).andReturn().getResponse().getContentAsString()).get("id").asLong();
        String corr = body("2026-10-01").replace("}", ",\"correctsId\":" + other + "}");
        var r = mockMvc.perform(post("/api/patients/" + p1 + "/communications").with(asRole(AccessRole.NURSE)).contentType("application/json").content(corr))
                .andExpect(status().isBadRequest()).andReturn();
        assertTrue(om.readTree(r.getResponse().getContentAsString()).get("fieldErrors").has("correctsId"));
    }

    private long postEntry(long p, String date, Long corrects) throws Exception {
        String b = corrects == null ? body(date) : body(date).replace("}", ",\"correctsId\":" + corrects + "}");
        return om.readTree(mockMvc.perform(post("/api/patients/" + p + "/communications").with(asRole(AccessRole.NURSE))
                .contentType("application/json").content(b)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
    }

    @Test
    void theListIsNewestFirstShowsOriginalAndCorrectionAndIsAudited() throws Exception {
        long p = patient("Liste");
        long a = postEntry(p, "2026-10-01", null);
        long b = postEntry(p, "2026-10-05", null);
        long c = postEntry(p, "2026-10-05", a);
        jdbc.update("delete from audit_events where action = 'PATIENT_DATA_VIEWED' and patient_id = ?", p);
        var r = mockMvc.perform(get("/api/patients/" + p + "/communications").with(asRole(AccessRole.NURSE))).andExpect(status().isOk()).andReturn();
        JsonNode list = om.readTree(r.getResponse().getContentAsString());
        assertEquals(List.of(c, b, a), java.util.stream.StreamSupport.stream(list.spliterator(), false).map(n -> n.get("id").asLong()).toList());
        assertEquals(a, list.get(0).get("correctsId").asLong());
        List<Map<String, Object>> audit = jdbc.queryForList("select detail, resource_type from audit_events where action = 'PATIENT_DATA_VIEWED' and patient_id = ?", p);
        assertEquals(1, audit.size());
        assertEquals("section=communications", audit.get(0).get("DETAIL"));
        assertEquals("COMMUNICATION", audit.get(0).get("RESOURCE_TYPE"));
    }

    @Test
    void theListIsCappedAt200() throws Exception {
        long p = patient("Cap");
        for (int i = 0; i < 205; i++) {
            jdbc.update("insert into communication_register (patient_id, communicated_on, nature, recipient_kind, recipient_name, purpose, "
                    + "justification, source, recorded_at, recorded_by_sub) values (?, date '2026-10-01', 'OTHER', 'OTHER', 'z', 'zzz', 'zzz', 'MANUAL', timestamp '2026-10-14 12:00:00', 'zzz|actor')", p);
        }
        var r = mockMvc.perform(get("/api/patients/" + p + "/communications").with(asRole(AccessRole.NURSE))).andExpect(status().isOk()).andReturn();
        assertEquals(200, om.readTree(r.getResponse().getContentAsString()).size());
    }

    @Test
    void anUnknownPatientIs404AndNothingIsAudited() throws Exception {
        long before = jdbc.queryForObject("select count(*) from audit_events where resource_type = 'COMMUNICATION'", Long.class);
        mockMvc.perform(get("/api/patients/999999999/communications").with(asRole(AccessRole.NURSE))).andExpect(status().isNotFound());
        assertEquals(before, jdbc.queryForObject("select count(*) from audit_events where resource_type = 'COMMUNICATION'", Long.class));
    }

    // ---- report ----

    private JsonNode report(org.springframework.test.web.servlet.request.RequestPostProcessor who, String query) throws Exception {
        var r = mockMvc.perform(get("/api/reports/communications" + query).with(who)).andExpect(status().isOk()).andReturn();
        assertEquals("no-store", r.getResponse().getHeader("Cache-Control"));
        return om.readTree(r.getResponse().getContentAsString());
    }

    private static java.util.Set<Long> ids(JsonNode rows) {
        java.util.Set<Long> out = new java.util.HashSet<>();
        rows.forEach(n -> out.add(n.get("id").asLong()));
        return out;
    }

    @Test
    void theReportListsOriginalAndCorrectionWithPatientNameAndBirthDate() throws Exception {
        long p = patient("Rapport");
        jdbc.update("update patients set date_of_birth = date '1980-02-03' where id = ?", p);
        long a = postEntry(p, "2026-10-01", null);
        long c = postEntry(p, "2026-10-02", a);
        jdbc.update("delete from audit_events where action = 'AUDIT_LOG_VIEWED' and actor_sub = ?", SUB_ADMIN);
        JsonNode out = report(asRole(AccessRole.ADMIN), "");
        assertEquals("2026-10-14", out.get("to").asText());
        assertEquals("2025-10-14", out.get("from").asText());
        JsonNode rows = out.get("rows");
        assertTrue(ids(rows).containsAll(List.of(a, c)));
        JsonNode row = null;
        for (JsonNode n : rows) if (n.get("id").asLong() == c) row = n;
        assertEquals(a, row.get("correctsId").asLong());
        assertEquals("Zzz-Test", row.get("patientFirstName").asText());
        assertTrue(row.get("patientLastName").asText().startsWith("Rapport-"));
        assertEquals("1980-02-03", row.get("patientDateOfBirth").asText());
        assertEquals(p, row.get("patientId").asLong());
        List<Map<String, Object>> audit = jdbc.queryForList("select detail, resource_type, patient_id from audit_events where action = 'AUDIT_LOG_VIEWED' and actor_sub = ?", SUB_ADMIN);
        assertEquals(1, audit.size());
        assertEquals("communications; format=json; rows=" + rows.size(), audit.get(0).get("DETAIL"));
        assertNull(audit.get(0).get("PATIENT_ID"));
    }

    @Test
    void theReportRespectsTheDateWindow() throws Exception {
        long p = patient("Fenetre");
        long inside = postEntry(p, "2026-09-10", null);
        long outside = postEntry(p, "2026-06-01", null);
        java.util.Set<Long> got = ids(report(asRole(AccessRole.ADMIN), "?from=2026-09-01&to=2026-09-30").get("rows"));
        assertTrue(got.contains(inside));
        assertFalse(got.contains(outside));
    }

    @Test
    void theReportRefusesABadWindowAndAnUnknownFormat() throws Exception {
        for (String q : List.of("?from=2026-10-02&to=2026-10-01", "?from=2025-01-01&to=2026-10-01", "?from=nope", "?format=xml", "?format=CSV")) {
            mockMvc.perform(get("/api/reports/communications" + q).with(asRole(AccessRole.ADMIN))).andExpect(status().isBadRequest());
        }
        // exactly 400 days is allowed
        mockMvc.perform(get("/api/reports/communications?from=2025-08-29&to=2026-10-01").with(asRole(AccessRole.ADMIN))).andExpect(status().isOk());
    }

    @Test
    void aNurseIsRefusedButAFlaggedPrivacyOfficerReadsTheReport() throws Exception {
        mockMvc.perform(get("/api/reports/communications").with(asRole(AccessRole.NURSE))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/reports/communications").with(asRole(AccessRole.RECEPTION))).andExpect(status().isForbidden());
        String u = uniq();
        String sub = "test|comm-po-" + u;
        long id = newStaff("Zzz-Test Officer " + u, "NURSE", "NURSE", null, sub);
        mockMvc.perform(get("/api/reports/communications").with(staffAs(sub))).andExpect(status().isForbidden());
        mockMvc.perform(put("/api/staff/" + id).with(asRole(AccessRole.ADMIN)).contentType("application/json")
                .content(om.writeValueAsString(Map.of("displayName", "Zzz-Test Officer " + u, "role", "NURSE", "accessRole", "NURSE",
                        "auth0Subject", sub, "privacyOfficer", true)))).andExpect(status().isOk());
        mockMvc.perform(get("/api/reports/communications").with(staffAs(sub))).andExpect(status().isOk());
    }

    // ---- csv ----

    @Test
    void theCsvIsAnAttachmentWithBomNoStoreAndSemicolonsForFrench() throws Exception {
        long p = patient("Csv");
        long a = postEntry(p, "2026-10-01", null);
        jdbc.update("delete from audit_events where action = 'AUDIT_LOG_VIEWED' and actor_sub = ?", SUB_ADMIN);
        var r = mockMvc.perform(get("/api/reports/communications?format=csv").with(asRole(AccessRole.ADMIN))).andExpect(status().isOk()).andReturn();
        var resp = r.getResponse();
        assertTrue(resp.getContentType().startsWith("text/csv"), resp.getContentType());
        assertTrue(resp.getHeader("Content-Disposition").startsWith("attachment; filename=\"communications-register-2025-10-14_2026-10-14.csv\""), resp.getHeader("Content-Disposition"));
        assertEquals("no-store", resp.getHeader("Cache-Control"));
        byte[] bytes = resp.getContentAsByteArray();
        assertEquals((byte) 0xEF, bytes[0]);
        String text = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
        String[] lines = text.split("\r\n");
        assertTrue(lines[0].startsWith("\uFEFFNo;"), lines[0]);
        assertTrue(lines[0].contains(";Date de la communication;"), lines[0]);
        assertTrue(text.contains("\r\n" + a + ";"), text);
        assertTrue(text.contains("Zzz-Test Assureur Secret"));
        assertEquals("communications; format=csv; rows=" + (lines.length - 1), jdbc.queryForObject("select detail from audit_events where action = 'AUDIT_LOG_VIEWED' and actor_sub = ?", String.class, SUB_ADMIN));
    }

    @Test
    void theCsvUsesCommasAndEnglishHeadersForAnEnglishStaffMember() throws Exception {
        String u = uniq();
        String sub = "test|csv-en-" + u;
        long id = newStaff("Zzz-Test Officer " + u, "NURSE", "NURSE", null, sub);
        mockMvc.perform(put("/api/staff/" + id).with(asRole(AccessRole.ADMIN)).contentType("application/json")
                .content(om.writeValueAsString(Map.of("displayName", "Zzz-Test Officer " + u, "role", "NURSE", "accessRole", "NURSE",
                        "auth0Subject", sub, "privacyOfficer", true)))).andExpect(status().isOk());
        jdbc.update("update staff_members set ui_language = 'EN' where id = ?", id);
        String text = mockMvc.perform(get("/api/reports/communications?format=csv").with(staffAs(sub))).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(text.split("\r\n")[0].startsWith("\uFEFFNo,"), text.split("\r\n")[0]);
        assertTrue(text.split("\r\n")[0].contains(",Date of the communication,"));
    }

    // ---- patient delete ----

    @Test
    void deletingAnEmptyPatientFileRemovesItsRegisterRowsAndWritesTheDeleteAudit() throws Exception {
        long p = patient("Suppr");
        long other = patient("Reste");
        postEntry(p, "2026-10-01", null);
        postEntry(p, "2026-10-02", null);
        postEntry(other, "2026-10-02", null);
        mockMvc.perform(delete("/api/patients/" + p).with(asRole(AccessRole.ADMIN))).andExpect(status().is2xxSuccessful());
        assertEquals(0, jdbc.queryForObject("select count(*) from communication_register where patient_id = ?", Integer.class, p));
        assertEquals(1, jdbc.queryForObject("select count(*) from communication_register where patient_id = ?", Integer.class, other));
        assertEquals(1, jdbc.queryForObject("select count(*) from audit_events where action = 'PATIENT_DELETED' and patient_id = ?", Integer.class, p));
    }

    @Test
    void aFileWithARecordStillRefusesDeletionAndKeepsItsRegisterRows() throws Exception {
        long p = patient("Garde");
        postEntry(p, "2026-10-01", null);
        mockMvc.perform(post("/api/patients/" + p + "/notes").with(asRole(AccessRole.ADMIN)).contentType("application/json")
                .content("{\"body\":\"hello\"}")).andExpect(status().isCreated());
        mockMvc.perform(delete("/api/patients/" + p).with(asRole(AccessRole.ADMIN))).andExpect(status().isConflict());
        assertEquals(1, jdbc.queryForObject("select count(*) from communication_register where patient_id = ?", Integer.class, p));
        jdbc.update("delete from care_notes where patient_id = ?", p);
    }
}
