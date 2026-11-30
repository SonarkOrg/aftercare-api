package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** PRIV-A-02: the reads and writes that used to leave no row, whatever the role and the paging cursor. */
class AuditReadCoverageTests extends IntegrationTest {

    private RequestPostProcessor receptionist(String sub) {
        ensureStaff(sub, "Zzz-Test Reception " + sub, "RECEPTION", true);
        return staffAs(sub);
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private long actions(String sub, String action) {
        return count("select count(*) from audit_events where actor_sub = ? and action = ?", sub, action);
    }

    @Test
    void getPatientByIdIsAuditedForEveryRoleIncludingClinicians() throws Exception {
        long p = newPatient();
        assertEquals(200, mockMvc.perform(get("/api/patients/" + p).with(asRole(AccessRole.PHYSICIAN))).andReturn().getResponse().getStatus());
        Map<String, Object> row = jdbc.queryForMap("select action, detail, actor_role, resource_type from audit_events "
                + "where patient_id = ? and actor_sub = ?", p, SUB_PHYSICIAN);
        assertEquals("PATIENT_FILE_VIEWED", row.get("action"));
        assertEquals("demographics", row.get("detail"));
        assertEquals("PHYSICIAN", row.get("actor_role"));
        assertEquals("PATIENT", row.get("resource_type"));
        assertEquals(200, mockMvc.perform(get("/api/patients/" + p).with(asRole(AccessRole.RECEPTION))).andReturn().getResponse().getStatus());
        assertEquals(1, auditCountBySub(p, SUB_RECEPTION));
    }

    private long auditCountBySub(long p, String sub) {
        return count("select count(*) from audit_events where patient_id = ? and actor_sub = ?", p, sub);
    }

    @Test
    void anOlderMessagePageIsAuditedOncePerActorPatientAndDayWhateverTheCursor() throws Exception {
        long p = newPatient();
        String url = "/api/patients/" + p + "/messages?before=9223372036854775807";
        assertEquals(200, mockMvc.perform(get(url).with(asRole(AccessRole.NURSE))).andReturn().getResponse().getStatus());
        assertEquals("page=older", jdbc.queryForObject("select detail from audit_events where patient_id = ? and action = 'MESSAGES_VIEWED'",
                String.class, p));
        assertEquals(200, mockMvc.perform(get(url).with(asRole(AccessRole.NURSE))).andReturn().getResponse().getStatus());
        assertEquals(200, mockMvc.perform(get("/api/patients/" + p + "/messages?before=5").with(asRole(AccessRole.NURSE))).andReturn().getResponse().getStatus());
        assertEquals(1, auditCount(p, "MESSAGES_VIEWED"), "older pages once per day");
        // the first page is always a row
        assertEquals(200, mockMvc.perform(get("/api/patients/" + p + "/messages").with(asRole(AccessRole.NURSE))).andReturn().getResponse().getStatus());
        assertEquals(200, mockMvc.perform(get("/api/patients/" + p + "/messages").with(asRole(AccessRole.NURSE))).andReturn().getResponse().getStatus());
        assertEquals(3, auditCount(p, "MESSAGES_VIEWED"));
        assertEquals(2L, count("select count(*) from audit_events where patient_id = ? and detail = 'page=first'", p));
        // the next business day writes an older-page row again
        clock.plus(java.time.Duration.ofDays(1));
        assertEquals(200, mockMvc.perform(get(url).with(asRole(AccessRole.NURSE))).andReturn().getResponse().getStatus());
        assertEquals(4, auditCount(p, "MESSAGES_VIEWED"));
    }

    @Test
    void thePatientListWritesOneRowPerReturnedPatientOncePerDay() throws Exception {
        newPatient();
        String sub = "test|list-reception-" + uniq();
        RequestPostProcessor who = receptionist(sub);
        MvcResult r = mockMvc.perform(get("/api/patients").with(who)).andReturn();
        assertEquals(200, r.getResponse().getStatus());
        int returned = json(r).get("items").size();
        assertTrue(returned >= 1);
        assertEquals(returned, actions(sub, "PATIENT_LIST_VIEWED"));
        assertEquals(returned, count("select count(distinct patient_id) from audit_events where actor_sub = ? and action = 'PATIENT_LIST_VIEWED' "
                + "and detail = 'list=patients' and resource_type = 'PATIENT' and actor_role = 'RECEPTION'", sub));
        assertEquals(200, mockMvc.perform(get("/api/patients").with(who)).andReturn().getResponse().getStatus());
        assertEquals(returned, actions(sub, "PATIENT_LIST_VIEWED"), "a second call writes nothing");
    }

    @Test
    void aPageWithNoRowAndASearchPageAreAudited() throws Exception {
        long p = newPatientMinimal("Zzz-Test-" + uniqueSuffix(), "Zzzaudit" + uniqueSuffix().replaceAll("[0-9]", "q"));
        String sub = "test|list-empty-" + uniq();
        RequestPostProcessor who = receptionist(sub);
        MvcResult none = mockMvc.perform(get("/api/patients").param("q", "zzzznomatchzzzz").with(who)).andReturn();
        assertEquals(200, none.getResponse().getStatus());
        assertEquals(0, json(none).get("items").size());
        assertEquals(0, actions(sub, "PATIENT_LIST_VIEWED"), "an empty page writes nothing");
        // a search that returns the patient writes a row for exactly the returned ids
        String last = jdbc.queryForObject("select last_name from patients where id = ?", String.class, p);
        MvcResult hit = mockMvc.perform(get("/api/patients").param("q", last).with(who)).andReturn();
        assertEquals(1, json(hit).get("items").size());
        assertEquals(1, actions(sub, "PATIENT_LIST_VIEWED"));
        assertEquals(1, count("select count(*) from audit_events where actor_sub = ? and action = 'PATIENT_LIST_VIEWED' and patient_id = ?", sub, p));
    }

    @Test
    void aMissingPatientIsNeverAView() throws Exception {
        String sub = "test|nf-admin-" + uniq();
        ensureStaff(sub, "Zzz-Test Admin", "ADMIN", true);
        for (String section : List.of("timeline", "documents", "alerts", "follow-ups", "check-ins", "emergency-contacts",
                "care-team", "contact-preferences", "notifications")) {
            int status = mockMvc.perform(get("/api/patients/999999/" + section).with(staffAs(sub))).andReturn().getResponse().getStatus();
            assertEquals(404, status, section);
        }
        assertEquals(0, actions(sub, "PATIENT_DATA_VIEWED"));
    }

    @Test
    void everyPatientSectionNamesItsSectionAndResource() throws Exception {
        long p = newPatient();
        Map<String, String> expected = new java.util.LinkedHashMap<>();
        expected.put("timeline", "NOTE");
        expected.put("documents", "DOCUMENT");
        expected.put("alerts", "ALERT");
        expected.put("follow-ups", "FOLLOW_UP");
        expected.put("check-ins", "CHECK_IN");
        expected.put("emergency-contacts", "EMERGENCY_CONTACT");
        expected.put("care-team", "CARE_TEAM");
        expected.put("contact-preferences", "PATIENT");
        expected.put("notifications", "NOTIFICATION");
        for (var e : expected.entrySet()) {
            assertEquals(200, mockMvc.perform(get("/api/patients/" + p + "/" + e.getKey()).with(asRole(AccessRole.NURSE)))
                    .andReturn().getResponse().getStatus(), e.getKey());
            assertEquals(1L, count("select count(*) from audit_events where patient_id = ? and action = 'PATIENT_DATA_VIEWED' "
                    + "and resource_type = ? and detail = ?", p, e.getValue(), "section=" + e.getKey()), e.getKey());
        }
    }

    @Test
    void clinicWideListsAuditOneRowPerPatientAndAggregatesOncePerDay() throws Exception {
        long p = newPatient();
        newFollowUp(p, "VISCERAL_SURGERY", "2026-10-13", null);
        String sub = "test|lists-nurse-" + uniq();
        ensureStaff(sub, "Zzz-Test Nurse", "NURSE", true);
        RequestPostProcessor who = staffAs(sub);
        mockMvc.perform(get("/api/alerts").with(who)).andReturn();
        mockMvc.perform(get("/api/check-ins").with(who)).andReturn();
        mockMvc.perform(get("/api/messages/inbox").with(who)).andReturn();
        for (int i = 0; i < 3; i++) {
            assertEquals(200, mockMvc.perform(get("/api/messages/unread-count").with(who)).andReturn().getResponse().getStatus());
            assertEquals(200, mockMvc.perform(get("/api/reports/summary").with(who)).andReturn().getResponse().getStatus());
        }
        assertEquals(1L, count("select count(*) from audit_events where actor_sub = ? and action = 'AGGREGATE_VIEWED' "
                + "and resource_type = 'MESSAGE' and patient_id is null", sub));
        assertEquals(1L, count("select count(*) from audit_events where actor_sub = ? and action = 'AGGREGATE_VIEWED' "
                + "and resource_type = 'REPORT' and patient_id is null", sub));
        // list kinds never share a de-duplication entry
        for (String kind : List.of("alerts", "check-ins", "inbox")) {
            long rows = count("select count(*) from audit_events where actor_sub = ? and action = 'PATIENT_LIST_VIEWED' and detail = ?",
                    sub, "list=" + kind);
            long distinct = count("select count(distinct patient_id) from audit_events where actor_sub = ? and action = 'PATIENT_LIST_VIEWED' "
                    + "and detail = ?", sub, "list=" + kind);
            assertEquals(distinct, rows, kind);
        }
    }

    @Test
    void auditLogPagesBeyondTheFirstAreAuditedOncePerActorFilterAndDay() throws Exception {
        long p = newPatient();
        String sub = "test|audit-reader-" + uniq();
        ensureStaff(sub, "Zzz-Test Admin Reader", "ADMIN", true);
        RequestPostProcessor who = staffAs(sub);
        assertEquals(200, mockMvc.perform(get("/api/patients/" + p + "/audit?page=0&size=5").with(who)).andReturn().getResponse().getStatus());
        assertEquals(200, mockMvc.perform(get("/api/patients/" + p + "/audit?page=3&size=5").with(who)).andReturn().getResponse().getStatus());
        assertEquals(200, mockMvc.perform(get("/api/patients/" + p + "/audit?page=4&size=5").with(who)).andReturn().getResponse().getStatus());
        assertEquals(2L, actions(sub, "AUDIT_LOG_VIEWED"), "page 0 plus one row for the later pages");
        assertEquals(200, mockMvc.perform(get("/api/audit?page=2&size=5").with(who)).andReturn().getResponse().getStatus());
        assertEquals(200, mockMvc.perform(get("/api/audit?page=7&size=5").with(who)).andReturn().getResponse().getStatus());
        assertEquals(3L, actions(sub, "AUDIT_LOG_VIEWED"));
        assertEquals(200, mockMvc.perform(get("/api/audit?page=2&size=5&action=PATIENT_FILE_VIEWED").with(who)).andReturn().getResponse().getStatus());
        assertEquals(4L, actions(sub, "AUDIT_LOG_VIEWED"), "a different filter set is its own entry, and only filter names are written");
        assertEquals(0L, count("select count(*) from audit_events where actor_sub = ? and detail like '%PATIENT_FILE_VIEWED%'", sub));
    }

    @Test
    void notStaffDenialsAreAuditedAndThrottled() throws Exception {
        String sub = "test|not-staff-" + uniq();
        int status = mockMvc.perform(get("/api/patients").with(staffAs(sub))).andReturn().getResponse().getStatus();
        assertEquals(403, status);
        assertEquals(1, actions(sub, "ACCESS_DENIED"));
        assertEquals("NOT_STAFF GET /api/patients", jdbc.queryForObject("select detail from audit_events where actor_sub = ?", String.class, sub));
        mockMvc.perform(get("/api/patients").with(staffAs(sub)));
        assertEquals(1, actions(sub, "ACCESS_DENIED"), "identical denials inside a minute are one row");
        assertNull(jdbc.queryForObject("select actor_role from audit_events where actor_sub = ?", String.class, sub));
    }

    @Test
    void notStaffDenialsAreThrottledPerRuleNotPerPatient() throws Exception {
        String sub = "test|not-staff-walk-" + uniq();
        for (int id = 1; id <= 6; id++) {
            assertEquals(403, mockMvc.perform(get("/api/patients/" + id + "/medical").with(staffAs(sub))).andReturn().getResponse().getStatus());
        }
        assertEquals(1, actions(sub, "ACCESS_DENIED"), "walking ids under one rule writes one row per window");
    }

    @Test
    void followUpCreateRegenerateCloseAreAuditedWithTheirLinkIssue() throws Exception {
        long p = newPatient();
        JsonNode fu = newFollowUp(p, "VISCERAL_SURGERY", "2026-10-13", null);
        long id = fu.get("followUp").get("id").asLong();
        assertEquals(1, auditCount(p, "FOLLOW_UP_CREATED"));
        assertEquals("source=create", jdbc.queryForObject("select detail from audit_events where patient_id = ? and action = 'ACCESS_LINK_ISSUED'",
                String.class, p));
        assertEquals(200, call(post("/api/follow-ups/" + id + "/access-code")).getResponse().getStatus());
        assertEquals(1L, count("select count(*) from audit_events where patient_id = ? and action = 'ACCESS_LINK_ISSUED' and detail = 'source=regenerate'", p));
        // PRIV-A-44: the response that carries the code writes its own row
        assertEquals(2L, count("select count(*) from audit_events where patient_id = ? and action = 'ACCESS_LINK_CODE_SHOWN'", p));
        assertEquals(200, call(post("/api/follow-ups/" + id + "/close")).getResponse().getStatus());
        assertEquals(1, auditCount(p, "FOLLOW_UP_CLOSED"));
        assertEquals("FOLLOW_UP", jdbc.queryForObject("select resource_type from audit_events where patient_id = ? and action = 'FOLLOW_UP_CLOSED'",
                String.class, p));
        // none of the rows carries the code
        String code = fu.get("accessCode").asText();
        assertEquals(0L, count("select count(*) from audit_events where patient_id = ? and (detail like ? or actor_name like ?)", p,
                "%" + code + "%", "%" + code + "%"));
    }

    @Test
    void appointmentCreateUpdateStatusDeleteAreAudited() throws Exception {
        long p = newPatient();
        java.time.format.DateTimeFormatter f = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
        String tomorrow = java.time.LocalDate.now(clock).plusDays(1).atTime(10, 0).format(f);
        JsonNode created = newAppointment(p, "GENERAL_CONSULT", "ORTHOPEDIC_SURGERY", tomorrow);
        long id = created.get("appointment").get("id").asLong();
        assertEquals(1, auditCount(p, "APPOINTMENT_CREATED"));
        assertEquals(1L, count("select count(*) from audit_events where patient_id = ? and action = 'ACCESS_LINK_ISSUED' and detail = 'source=create'", p));
        String update = "{\"type\":\"GENERAL_CONSULT\",\"specialty\":\"ORTHOPEDIC_SURGERY\",\"scheduledAt\":\""
                + java.time.LocalDate.now(clock).plusDays(2).atTime(11, 0).format(f) + "\",\"durationMinutes\":45,\"location\":\"Zzz-Test room\"}";
        MvcResult u = call(put("/api/appointments/" + id).contentType(MediaType.APPLICATION_JSON).content(update));
        assertEquals(200, u.getResponse().getStatus(), u.getResponse().getContentAsString());
        String detail = jdbc.queryForObject("select detail from audit_events where patient_id = ? and action = 'APPOINTMENT_UPDATED'", String.class, p);
        assertEquals("fields=scheduledAt,durationMinutes,location", detail, "field names only, never values");
        assertEquals(200, call(post("/api/appointments/" + id + "/status").contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"NO_SHOW\"}")).getResponse().getStatus());
        assertEquals("to=NO_SHOW", jdbc.queryForObject("select detail from audit_events where patient_id = ? and action = 'APPOINTMENT_STATUS_CHANGED'",
                String.class, p));
        JsonNode second = newAppointment(p, "GENERAL_CONSULT", "ORTHOPEDIC_SURGERY", tomorrow);
        long id2 = second.get("appointment").get("id").asLong();
        assertEquals(204, call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/appointments/" + id2))
                .getResponse().getStatus());
        assertEquals(1, auditCount(p, "APPOINTMENT_DELETED"));
    }

    @Test
    void alertAcknowledgeAndResolveAreAudited() throws Exception {
        long p = newPatient();
        JsonNode fu = newFollowUp(p, "VISCERAL_SURGERY", "2026-10-13", null);
        String code = fu.get("accessCode").asText();
        MvcResult sub = mockMvc.perform(post("/api/public/q/" + code).contentType(MediaType.APPLICATION_JSON)
                .content(checkInBody(9, 39.2, true))).andReturn();
        assertEquals(201, sub.getResponse().getStatus(), sub.getResponse().getContentAsString());
        long alertId = json(call(get("/api/patients/" + p + "/alerts"))).get(0).get("id").asLong();
        assertEquals(200, call(post("/api/alerts/" + alertId + "/acknowledge")).getResponse().getStatus());
        assertEquals(1, auditCount(p, "ALERT_ACKNOWLEDGED"));
        assertEquals(200, call(post("/api/alerts/" + alertId + "/resolve").contentType(MediaType.APPLICATION_JSON)
                .content("{\"note\":\"Zzz-Test note\"}")).getResponse().getStatus());
        assertEquals(1, auditCount(p, "ALERT_RESOLVED"));
        assertEquals(0L, count("select count(*) from audit_events where patient_id = ? and detail like '%Zzz-Test note%'", p),
                "the resolution note is never copied into the log");
    }
}
