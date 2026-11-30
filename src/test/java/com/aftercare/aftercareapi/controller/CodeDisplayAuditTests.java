package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** PRIV-A-44 part 5: every staff display or copy of a plaintext link code is audited. */
@org.junit.jupiter.api.extension.ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
class CodeDisplayAuditTests extends DeskTestBase {

    private List<Map<String, Object>> rows(long patientId, String action) {
        return jdbc.queryForList("select resource_type, resource_id, detail from audit_events where patient_id = ? and action = ? order by id", patientId, action);
    }

    private MvcResult apptAs(AccessRole role, long p, String when) throws Exception {
        return mockMvc.perform(post("/api/appointments").with(asRole(role)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"patientId\":%d,\"type\":\"GENERAL_CONSULT\",\"specialty\":\"ORTHOPEDIC_SURGERY\",\"scheduledAt\":\"%s\",\"durationMinutes\":30}".formatted(p, when))).andReturn();
    }

    private long liveLinkId(String column, long targetId) {
        return jdbc.queryForObject("select max(id) from patient_access_links where " + column + " = ? and revoked_at is null", Long.class, targetId);
    }

    @Test
    void aFollowUpCodeShownOnCreateAndRegenerateIsAudited() throws Exception {
        long p = newPatient();
        JsonNode created = json(mockMvc.perform(post("/api/patients/" + p + "/follow-ups").with(asRole(AccessRole.NURSE))
                .contentType(MediaType.APPLICATION_JSON).content("{\"specialty\":\"VISCERAL_SURGERY\",\"dischargeDate\":\"2026-10-13\"}")).andReturn());
        long fu = created.get("followUp").get("id").asLong();
        var shown = rows(p, "ACCESS_LINK_CODE_SHOWN");
        assertEquals(1, shown.size());
        assertEquals("ACCESS_LINK", shown.get(0).get("resource_type"));
        assertEquals(liveLinkId("follow_up_id", fu), ((Number) shown.get(0).get("resource_id")).longValue());
        assertEquals("source=create", shown.get(0).get("detail"));
        assertEquals(200, mockMvc.perform(post("/api/follow-ups/" + fu + "/access-code").with(asRole(AccessRole.NURSE))).andReturn().getResponse().getStatus());
        shown = rows(p, "ACCESS_LINK_CODE_SHOWN");
        assertEquals(2, shown.size());
        assertEquals(liveLinkId("follow_up_id", fu), ((Number) shown.get(1).get("resource_id")).longValue());
        assertEquals("source=regenerate", shown.get(1).get("detail"));
    }

    @Test
    void anAppointmentCodeIsAuditedForAClinicianAndNeverForReception() throws Exception {
        long p = newPatient();
        JsonNode nurse = json(apptAs(AccessRole.NURSE, p, "2026-10-20T10:00:00"));
        long a = nurse.get("appointment").get("id").asLong();
        assertEquals(43, nurse.get("accessCode").asText().length());
        var shown = rows(p, "ACCESS_LINK_CODE_SHOWN");
        assertEquals(1, shown.size());
        assertEquals(liveLinkId("appointment_id", a), ((Number) shown.get(0).get("resource_id")).longValue());
        assertEquals("source=create", shown.get(0).get("detail"));
        assertEquals(200, mockMvc.perform(post("/api/appointments/" + a + "/access-code").with(asRole(AccessRole.PHYSICIAN))).andReturn().getResponse().getStatus());
        assertEquals(2, rows(p, "ACCESS_LINK_CODE_SHOWN").size());

        // reception: the response carries no code, so nothing was shown
        long q = newPatient();
        JsonNode rec = json(apptAs(AccessRole.RECEPTION, q, "2026-10-20T11:00:00"));
        assertTrue(rec.get("accessCode").isNull());
        long b = rec.get("appointment").get("id").asLong();
        MvcResult regen = mockMvc.perform(post("/api/appointments/" + b + "/access-code").with(asRole(AccessRole.RECEPTION))).andReturn();
        assertEquals(200, regen.getResponse().getStatus());
        assertTrue(json(regen).get("accessCode").isNull());
        assertEquals(0, rows(q, "ACCESS_LINK_CODE_SHOWN").size());
    }

    @Test
    void copiedEndpointsAuditEachCopyForClinicalRolesOnly() throws Exception {
        long p = newPatient();
        long fu = newFollowUp(p, "VISCERAL_SURGERY", "2026-10-13", null).get("followUp").get("id").asLong();
        long a = json(apptAs(AccessRole.NURSE, p, "2026-10-20T10:00:00")).get("appointment").get("id").asLong();
        for (String url : List.of("/api/follow-ups/" + fu + "/access-code/copied", "/api/appointments/" + a + "/access-code/copied")) {
            MvcResult r = mockMvc.perform(post(url).with(asRole(AccessRole.NURSE))).andReturn();
            assertEquals(204, r.getResponse().getStatus(), url);
            assertEquals(0, r.getResponse().getContentAsString().length());
            assertEquals(403, mockMvc.perform(post(url).with(asRole(AccessRole.RECEPTION))).andReturn().getResponse().getStatus(), url);
        }
        var copied = rows(p, "ACCESS_LINK_CODE_COPIED");
        assertEquals(2, copied.size());
        assertEquals("ACCESS_LINK", copied.get(0).get("resource_type"));
        assertEquals(liveLinkId("follow_up_id", fu), ((Number) copied.get(0).get("resource_id")).longValue());
        assertEquals(liveLinkId("appointment_id", a), ((Number) copied.get(1).get("resource_id")).longValue());
        // every copy is an event: a second call writes a second row
        assertEquals(204, mockMvc.perform(post("/api/appointments/" + a + "/access-code/copied").with(asRole(AccessRole.PHYSICIAN))).andReturn().getResponse().getStatus());
        assertEquals(3, rows(p, "ACCESS_LINK_CODE_COPIED").size());
        assertEquals(404, mockMvc.perform(post("/api/follow-ups/999999/access-code/copied").with(asRole(AccessRole.NURSE))).andReturn().getResponse().getStatus());
        assertEquals(404, mockMvc.perform(post("/api/appointments/999999/access-code/copied").with(asRole(AccessRole.NURSE))).andReturn().getResponse().getStatus());
    }

    @Test
    void partZeroRecheckAndNoPlaintextCodeAnywhereButTheTwoCodeResponses(org.springframework.boot.test.system.CapturedOutput output) throws Exception {
        long p = patient();
        java.util.List<String> codes = new java.util.ArrayList<>();
        // clinician responses carry a 43-char code; reception's carry none; the walk-in response has no 43-char string at all
        JsonNode phys = json(apptAs(AccessRole.PHYSICIAN, p, "2026-10-20T10:00:00"));
        assertEquals(43, phys.get("accessCode").asText().length());
        codes.add(phys.get("accessCode").asText());
        long apId = phys.get("appointment").get("id").asLong();
        JsonNode regen = json(mockMvc.perform(post("/api/appointments/" + apId + "/access-code").with(asRole(AccessRole.PHYSICIAN))).andReturn());
        codes.add(regen.get("accessCode").asText());
        JsonNode fu = json(mockMvc.perform(post("/api/patients/" + p + "/follow-ups").with(asRole(AccessRole.NURSE)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"specialty\":\"VISCERAL_SURGERY\",\"dischargeDate\":\"2026-10-13\"}")).andReturn());
        codes.add(fu.get("accessCode").asText());
        MvcResult wi = walkIn(AccessRole.RECEPTION, p, "GENERAL_CONSULT", ORTHO);
        assertEquals(201, wi.getResponse().getStatus(), wi.getResponse().getContentAsString());
        assertFalse(java.util.regex.Pattern.compile("(?<![A-Za-z0-9_-])[A-Za-z0-9_-]{43}(?![A-Za-z0-9_-])").matcher(wi.getResponse().getContentAsString()).find());
        // copy events and a desk send-link
        mockMvc.perform(post("/api/appointments/" + apId + "/access-code/copied").with(asRole(AccessRole.NURSE))).andReturn();
        settings(true, false);
        consent(p, "GRANTED", "EMAIL", "FR");
        MvcResult send = mockMvc.perform(post("/api/appointments/" + apId + "/send-link").with(asRole(AccessRole.NURSE))
                .contentType(MediaType.APPLICATION_JSON).content("{\"channel\":\"EMAIL\"}")).andReturn();
        assertTrue(send.getResponse().getStatus() < 300, send.getResponse().getContentAsString());
        // a staff read of the patient file and the audit log
        call(get("/api/patients/" + p));
        call(get("/api/patients/" + p + "/messages"));

        StringBuilder stored = new StringBuilder();
        for (Map<String, Object> row : jdbc.queryForList("select detail from audit_events where patient_id = ?", p)) {
            stored.append(row.get("detail")).append('\n');
        }
        for (Map<String, Object> row : jdbc.queryForList("select * from notification_outbox where patient_id = ?", p)) {
            row.values().forEach(v -> stored.append(v).append('\n'));
        }
        for (String code : codes) {
            assertFalse(stored.toString().contains(code), "a plaintext code reached an audit detail or an outbox column");
            assertFalse(output.getAll().contains(code), "a plaintext code reached the log output");
        }
    }
}
