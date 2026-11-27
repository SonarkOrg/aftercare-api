package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.Questionnaires.QuestionnaireRegistry;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** Walk-in, walk-in undo, the no-questionnaire case and the plaintext-code rule A-44 (spec 11.3). */
class WalkInTests extends DeskTestBase {

    @Autowired
    QuestionnaireRegistry registry;

    /** Retires every questionnaire for the body of {@code r} and restores each previous status afterwards (shared database). */
    private void withoutQuestionnaires(ThrowingRunnable r) throws Exception {
        List<Map<String, Object>> before = jdbc.queryForList("select id, status from questionnaire_definitions");
        try {
            jdbc.update("update questionnaire_definitions set status = 'RETIRED'");
            r.run();
        } finally {
            for (Map<String, Object> row : before) {
                jdbc.update("update questionnaire_definitions set status = ? where id = ?", row.get("status"), row.get("id"));
            }
        }
    }

    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    @Test
    void walkInWithAMappedPairIsArrivedHasALinkAndQueuesNothing() throws Exception {
        long p = patient();
        MvcResult r = walkIn(AccessRole.RECEPTION, p, "GENERAL_CONSULT", ORTHO);
        assertEquals(201, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        assertTrue(r.getResponse().getHeader("Cache-Control").contains("no-store"));
        JsonNode row = json(r);
        long id = row.get("appointmentId").asLong();
        assertTrue(row.get("walkIn").asBoolean());
        assertEquals("ARRIVED", row.get("desk").get("state").asText());
        assertEquals("DESK", row.get("arrival").get("source").asText());
        assertEquals("Test Reception", row.get("arrival").get("byName").asText());
        assertEquals("SCHEDULED", row.get("status").asText());
        assertEquals("MISSING", row.get("questionnaire").asText());
        assertTrue(row.get("linkUsable").asBoolean());
        assertFalse(row.get("desk").get("reasons").toString().contains("QUESTIONNAIRE_MISSING"));
        // A-44: no plaintext code anywhere in the response of the desk
        assertFalse(r.getResponse().getContentAsString().toLowerCase().contains("accesscode"));

        Map<String, Object> db = jdbc.queryForMap("select walk_in, arrived_at, arrival_source, questionnaire_id, scheduled_at, duration_minutes, status from appointments where id = ?", id);
        assertEquals(Boolean.TRUE, db.get("walk_in"));
        assertNotNull(db.get("arrived_at"));
        assertNotNull(db.get("questionnaire_id"));
        assertEquals(30, ((Number) db.get("duration_minutes")).intValue());
        assertEquals(1, count("select count(*) from patient_access_links where appointment_id = ? and revoked_at is null", id));
        assertEquals(0, count("select count(*) from notification_outbox where appointment_id = ?", id), "a walk-in never triggers the automated link");

        assertEquals("source=walk-in", jdbc.queryForObject("select detail from audit_events where patient_id = ? and action = 'ACCESS_LINK_ISSUED'", String.class, p));
        assertEquals("source=DESK; walk-in", jdbc.queryForObject("select detail from audit_events where patient_id = ? and action = 'APPOINTMENT_ARRIVED'", String.class, p));
        Map<String, Object> created = jdbc.queryForMap("select summary, summary_fr from patient_activity where patient_id = ? and kind = 'APPOINTMENT_CREATED'", p);
        assertTrue(created.get("summary").toString().startsWith("Walk-in · "), created.toString());
        assertTrue(created.get("summary_fr").toString().startsWith("Sans rendez-vous · "), created.toString());
        assertEquals(1, count("select count(*) from patient_activity where patient_id = ? and kind = 'APPOINTMENT_ARRIVED'", p));
    }

    @Test
    void aWalkInWithoutAQuestionnaireHasNoLinkAndNoQuestionnaireReason() throws Exception {
        long p = patient();
        withoutQuestionnaires(() -> {
            MvcResult r = walkIn(AccessRole.RECEPTION, p, "GENERAL_CONSULT", ORTHO);
            assertEquals(201, r.getResponse().getStatus(), r.getResponse().getContentAsString());
            JsonNode row = json(r);
            long id = row.get("appointmentId").asLong();
            assertEquals("NONE", row.get("questionnaire").asText());
            assertFalse(row.get("linkUsable").asBoolean());
            assertFalse(row.get("desk").get("reasons").toString().contains("QUESTIONNAIRE_MISSING"));
            assertNull(jdbc.queryForObject("select questionnaire_id from appointments where id = ?", Long.class, id));
            assertEquals(0, count("select count(*) from patient_access_links where appointment_id = ?", id));
            assertEquals(0, auditCount(p, "ACCESS_LINK_ISSUED"));

            // the detail and the list carry null questionnaire members and questionnaireMissing = false
            JsonNode detail = json(as(asRole(AccessRole.RECEPTION), org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/appointments/" + id)));
            assertTrue(detail.get("questionnaireDefinitionId").isNull());
            assertTrue(detail.get("questionnaireUrl").isNull());
            assertTrue(detail.get("questionnaireVersion").isNull());
            assertFalse(detail.get("questionnaireMissing").asBoolean());
            assertTrue(detail.get("walkIn").asBoolean());

            for (AccessRole role : new AccessRole[]{AccessRole.RECEPTION, AccessRole.NURSE}) {
                MvcResult send = as(asRole(role), post("/api/appointments/" + id + "/send-link"));
                assertEquals(409, send.getResponse().getStatus(), role.name());
                assertEquals("INVALID_STATE", json(send).get("error").asText());
                assertEquals("No questionnaire for this appointment", json(send).get("message").asText());
                MvcResult code = as(asRole(role), post("/api/appointments/" + id + "/access-code"));
                assertEquals(409, code.getResponse().getStatus(), role.name());
                assertEquals("No questionnaire for this appointment", json(code).get("message").asText());
            }
            // scheduling the same pair ahead of time still needs a questionnaire
            MvcResult create = call(post("/api/appointments").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"patientId\":%d,\"type\":\"GENERAL_CONSULT\",\"specialty\":\"%s\",\"scheduledAt\":\"2026-10-20T09:00:00\",\"durationMinutes\":30}".formatted(p, ORTHO)));
            assertEquals(409, create.getResponse().getStatus());
            assertEquals("NO_ACTIVE_QUESTIONNAIRE", json(create).get("error").asText());
            // and the arrivals list offers no pair at all, yet still lists the walk-in (the day-list entity graph must be a
            // LEFT join on the questionnaire: optional=false dropped questionnaire-less rows, found in the 1B QA run)
            JsonNode list = json(arrivals(AccessRole.RECEPTION));
            assertEquals(0, list.get("walkInOptions").size());
            boolean listed = false;
            for (JsonNode x : list.get("rows")) {
                if (x.get("appointmentId").asLong() == id) {
                    listed = true;
                    assertEquals("NONE", x.get("questionnaire").asText());
                }
            }
            assertTrue(listed, "walk-in without questionnaire missing from the arrivals list");
        });
    }

    @Test
    void walkInOptionsListExactlyTheActivePairs() throws Exception {
        long p = patient();
        long anchor = today(p, LocalTime.of(8, 0)); // makes sure the list is not empty
        assertTrue(anchor > 0);
        Set<String> expected = new HashSet<>();
        for (String type : List.of("PRE_OP_CONSULT", "SURGERY", "POST_OP_FOLLOWUP", "GENERAL_CONSULT")) {
            for (String specialty : List.of("VISCERAL_SURGERY", "ORTHOPEDIC_SURGERY")) {
                if (registry.forAppointment(com.aftercare.aftercareapi.Enums.AppointmentType.valueOf(type),
                        com.aftercare.aftercareapi.Enums.Specialty.valueOf(specialty)).isPresent()) {
                    expected.add(type + "/" + specialty);
                }
            }
        }
        assertFalse(expected.isEmpty());
        Set<String> actual = new HashSet<>();
        for (JsonNode o : json(arrivals(AccessRole.RECEPTION)).get("walkInOptions")) {
            actual.add(o.get("type").asText() + "/" + o.get("specialty").asText());
        }
        assertEquals(expected, actual);
    }

    @Test
    void validationAndRoleRules() throws Exception {
        long p = patient();
        // required members, duration range, health-number-shaped clinician, unknown patient
        for (String body : List.of("{}", "{\"patientId\":" + p + ",\"type\":\"GENERAL_CONSULT\"}",
                "{\"patientId\":" + p + ",\"type\":\"GENERAL_CONSULT\",\"specialty\":\"" + ORTHO + "\",\"durationMinutes\":4}",
                "{\"patientId\":" + p + ",\"type\":\"GENERAL_CONSULT\",\"specialty\":\"" + ORTHO + "\",\"durationMinutes\":481}",
                "{\"patientId\":" + p + ",\"type\":\"GENERAL_CONSULT\",\"specialty\":\"" + ORTHO + "\",\"clinician\":\"TREM 6854 1212\"}")) {
            MvcResult r = as(asRole(AccessRole.RECEPTION), post("/api/appointments/walk-in").contentType(MediaType.APPLICATION_JSON).content(body));
            assertEquals(400, r.getResponse().getStatus(), body);
            assertEquals("VALIDATION_FAILED", json(r).get("error").asText());
            assertFalse(r.getResponse().getContentAsString().contains("6854"), "the rejected value is never echoed");
        }
        MvcResult unknown = walkIn(AccessRole.RECEPTION, 99999999L, "GENERAL_CONSULT", ORTHO);
        assertEquals(404, unknown.getResponse().getStatus());
        assertEquals("Patient not found", json(unknown).get("message").asText());
        // a custom duration and a clinician are kept
        MvcResult ok = as(asRole(AccessRole.NURSE), post("/api/appointments/walk-in").contentType(MediaType.APPLICATION_JSON)
                .content("{\"patientId\":%d,\"type\":\"GENERAL_CONSULT\",\"specialty\":\"%s\",\"clinician\":\"Dre Zzz-Test\",\"durationMinutes\":45}".formatted(p, ORTHO)));
        assertEquals(201, ok.getResponse().getStatus());
        Map<String, Object> db = jdbc.queryForMap("select duration_minutes, clinician from appointments where id = ?", json(ok).get("appointmentId").asLong());
        assertEquals(45, ((Number) db.get("duration_minutes")).intValue());
        assertEquals("Dre Zzz-Test", db.get("clinician"));
    }

    @Test
    void walkInUndoRemovesWhenNothingWasSubmittedAndCancelsOtherwise() throws Exception {
        long p = patient();
        long removed = json(walkIn(AccessRole.RECEPTION, p, "GENERAL_CONSULT", ORTHO)).get("appointmentId").asLong();
        MvcResult undo = as(asRole(AccessRole.RECEPTION), post("/api/appointments/" + removed + "/walk-in/undo"));
        assertEquals(200, undo.getResponse().getStatus(), undo.getResponse().getContentAsString());
        assertEquals("REMOVED", json(undo).get("result").asText());
        assertEquals(0, count("select count(*) from appointments where id = ?", removed));
        assertEquals(0, count("select count(*) from patient_access_links where appointment_id = ?", removed));
        assertEquals(1, count("select count(*) from patient_activity where patient_id = ? and kind = 'APPOINTMENT_DELETED'", p));
        assertEquals("walk-in; removed", jdbc.queryForObject("select detail from audit_events where patient_id = ? and action = 'APPOINTMENT_ARRIVAL_UNDONE'", String.class, p));
        assertEquals(404, as(asRole(AccessRole.RECEPTION), post("/api/appointments/" + removed + "/walk-in/undo")).getResponse().getStatus());

        // with an intake the appointment is cancelled, not deleted
        long q = patient();
        long kept = json(walkIn(AccessRole.RECEPTION, q, "GENERAL_CONSULT", ORTHO)).get("appointmentId").asLong();
        String code = json(as(asRole(AccessRole.NURSE), post("/api/appointments/" + kept + "/access-code"))).get("accessCode").asText();
        assertEquals(201, mockMvc.perform(post("/api/public/q/" + code).contentType(MediaType.APPLICATION_JSON)
                .content(intakeBody(CONSULT_URL, false, false, false))).andReturn().getResponse().getStatus());
        MvcResult cancel = as(asRole(AccessRole.RECEPTION), post("/api/appointments/" + kept + "/walk-in/undo"));
        assertEquals(200, cancel.getResponse().getStatus(), cancel.getResponse().getContentAsString());
        assertEquals("CANCELLED", json(cancel).get("result").asText());
        assertEquals("CANCELLED", jdbc.queryForObject("select status from appointments where id = ?", String.class, kept));
        assertEquals("walk-in; cancelled", jdbc.queryForObject("select detail from audit_events where patient_id = ? and action = 'APPOINTMENT_ARRIVAL_UNDONE'", String.class, q));
        // closed now: a second undo is refused
        assertEquals(409, as(asRole(AccessRole.RECEPTION), post("/api/appointments/" + kept + "/walk-in/undo")).getResponse().getStatus());
    }

    @Test
    void undoIsOnlyForWalkInsOfTodayAndTheArrivalOfAWalkInCannotBeUndone() throws Exception {
        long p = patient();
        long scheduled = today(p, LocalTime.of(9, 0));
        MvcResult notWalkIn = as(asRole(AccessRole.RECEPTION), post("/api/appointments/" + scheduled + "/walk-in/undo"));
        assertEquals(409, notWalkIn.getResponse().getStatus());
        assertEquals("INVALID_STATE", json(notWalkIn).get("error").asText());
        assertEquals("Not a walk-in of today", json(notWalkIn).get("message").asText());

        long walk = json(walkIn(AccessRole.RECEPTION, p, "GENERAL_CONSULT", ORTHO)).get("appointmentId").asLong();
        MvcResult arrival = as(asRole(AccessRole.RECEPTION), delete("/api/appointments/" + walk + "/arrival"));
        assertEquals(409, arrival.getResponse().getStatus());
        assertEquals("Walk-in arrival cannot be undone; undo the walk-in", json(arrival).get("message").asText());
        assertNotNull(jdbc.queryForObject("select arrived_at from appointments where id = ?", Object.class, walk));

        // yesterday's walk-in is no longer a walk-in of today
        jdbc.update("update appointments set scheduled_at = ? where id = ?", java.sql.Timestamp.from(
                java.time.LocalDate.now(clock).minusDays(1).atTime(10, 0).atZone(clock.getZone()).toInstant()), walk);
        assertEquals(409, as(asRole(AccessRole.RECEPTION), post("/api/appointments/" + walk + "/walk-in/undo")).getResponse().getStatus());
    }

    // ---- A-44: no plaintext link code for a caller without CLINICAL_READ

    @Test
    void createAndAccessCodeReturnTheCodeOnlyToCallersWithClinicalRead() throws Exception {
        long p = patient();
        String body = "{\"patientId\":%d,\"type\":\"GENERAL_CONSULT\",\"specialty\":\"%s\",\"scheduledAt\":\"%s\",\"durationMinutes\":30}"
                .formatted(p, ORTHO, java.time.LocalDate.now(clock).plusDays(3).atTime(9, 0) + ":00");
        long receptionAppt = 0;
        for (AccessRole role : AccessRole.values()) {
            MvcResult created = as(asRole(role), post("/api/appointments").contentType(MediaType.APPLICATION_JSON).content(body));
            assertEquals(201, created.getResponse().getStatus(), role + " " + created.getResponse().getContentAsString());
            JsonNode out = json(created);
            long id = out.get("appointment").get("id").asLong();
            boolean clinical = role != AccessRole.RECEPTION;
            assertEquals(clinical, !out.get("accessCode").isNull(), role + " create");
            assertEquals(1, count("select count(*) from patient_access_links where appointment_id = ? and revoked_at is null", id), "the link exists either way");
            if (clinical) {
                assertEquals(43, out.get("accessCode").asText().length());
            } else {
                receptionAppt = id;
                assertTrue(created.getResponse().getContentAsString().contains("\"accessCode\":null"));
            }
            MvcResult regen = as(asRole(role), post("/api/appointments/" + id + "/access-code"));
            assertEquals(200, regen.getResponse().getStatus(), role.name());
            assertEquals(clinical, !json(regen).get("accessCode").isNull(), role + " access-code");
            assertEquals(1, count("select count(*) from patient_access_links where appointment_id = ? and revoked_at is null", id), "regenerated: still one live link");
        }
        assertTrue(receptionAppt > 0);
    }

    @Test
    void walkInResponsesNeverCarryACodeForAnyRole() throws Exception {
        for (AccessRole role : AccessRole.values()) {
            long p = patient();
            MvcResult r = walkIn(role, p, "GENERAL_CONSULT", ORTHO);
            assertEquals(201, r.getResponse().getStatus(), role.name());
            assertFalse(r.getResponse().getContentAsString().toLowerCase().contains("code"), role + " walk-in response");
        }
    }

    @Test
    void aClinicianNameThatLooksLikeAHealthNumberIsRefusedOnCreateAndUpdate() throws Exception {
        long p = patient();
        String create = "{\"patientId\":%d,\"type\":\"GENERAL_CONSULT\",\"specialty\":\"%s\",\"scheduledAt\":\"%s\",\"durationMinutes\":30,\"clinician\":\"TREM68541212\"}"
                .formatted(p, ORTHO, java.time.LocalDate.now(clock).plusDays(3).atTime(9, 0) + ":00");
        MvcResult r = as(asRole(AccessRole.RECEPTION), post("/api/appointments").contentType(MediaType.APPLICATION_JSON).content(create));
        assertEquals(400, r.getResponse().getStatus());
        assertEquals("looks like a health number", json(r).get("fieldErrors").get("clinician").asText());
        assertFalse(r.getResponse().getContentAsString().contains("68541212"));

        long id = today(p, LocalTime.of(11, 0));
        MvcResult u = as(asRole(AccessRole.RECEPTION), put("/api/appointments/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"GENERAL_CONSULT\",\"specialty\":\"%s\",\"scheduledAt\":\"%s\",\"durationMinutes\":30,\"clinician\":\"trem 6854 1212\"}"
                        .formatted(ORTHO, java.time.LocalDate.now(clock).plusDays(1).atTime(9, 0) + ":00")));
        assertEquals(400, u.getResponse().getStatus());
        assertNull(jdbc.queryForObject("select clinician from appointments where id = ?", String.class, id));
    }
}
