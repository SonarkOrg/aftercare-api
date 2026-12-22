package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.Services.ArrivalService;
import com.aftercare.aftercareapi.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Arrive / undo / list (spec 5.2-5.4). The H2 database is shared and never truncated and the clock freezes one business day,
 * so every assertion is on the ids created here, never on a total of "today".
 */
class ArrivalTests extends IntegrationTest {

    @Autowired
    ArrivalService arrivalService;
    @Autowired
    SessionFactory sessionFactory;

    /** A patient with a birth date, e-mail and phone and an explicit consent (GRANTED unless told otherwise). */
    private long patient(String dob, boolean contact, String consent) throws Exception {
        String body = """
                {"firstName":"Arr-%s","lastName":"Desk","email":"arr@example.com","phone":"514-555-0101"%s}"""
                .formatted(uniqueSuffix(), dob == null ? "" : ",\"dateOfBirth\":\"" + dob + "\"");
        // confirmNew: every test patient shares one phone number, which the 1B duplicate guard would otherwise refuse
        long id = postJson("/api/patients/register?confirmNew=true", body).get("id").asLong();
        if (!contact) {
            jdbc.update("update patients set email = null, phone = null where id = ?", id);
        }
        jdbc.update("update patients set contact_consent = ? where id = ?", consent, id);
        return id;
    }

    /** An appointment of the business day at {@code time}; with an intake the status is READY, without it SCHEDULED. */
    private long today(long patientId, LocalTime time, boolean withIntake, String forcedStatus) throws Exception {
        String tomorrow = clock.instant().atZone(clock.getZone()).toLocalDate().plusDays(1).atTime(time).toString() + ":00";
        JsonNode a = newAppointment(patientId, "GENERAL_CONSULT", "ORTHOPEDIC_SURGERY", tomorrow.substring(0, 19));
        long id = a.get("appointment").get("id").asLong();
        if (withIntake) {
            assertEquals(201, mockMvc.perform(post("/api/public/q/" + a.get("accessCode").asText()).contentType(MediaType.APPLICATION_JSON)
                    .content(intakeBody(CONSULT_URL, false, false, false))).andReturn().getResponse().getStatus());
        }
        Instant at = clock.instant().atZone(clock.getZone()).toLocalDate().atTime(time).atZone(clock.getZone()).toInstant();
        jdbc.update("update appointments set scheduled_at = ? where id = ?", Timestamp.from(at), id);
        if (forcedStatus != null) {
            jdbc.update("update appointments set status = ? where id = ?", forcedStatus, id);
        }
        return id;
    }

    private JsonNode rowOf(JsonNode arrivals, long appointmentId) {
        for (JsonNode r : arrivals.get("rows")) {
            if (r.get("appointmentId").asLong() == appointmentId) {
                return r;
            }
        }
        throw new AssertionError("no row for " + appointmentId + " in " + arrivals);
    }

    private JsonNode list() throws Exception {
        MvcResult r = as(asRole(AccessRole.RECEPTION), get("/api/appointments/arrivals"));
        assertEquals(200, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        return json(r);
    }

    /** Number of notices that are not card notices (phase 1B adds CARD_NOT_ON_FILE and friends to every patient without a card). */
    private static int nonCard(JsonNode notices) {
        int n = 0;
        for (JsonNode c : notices) {
            if (!c.asText().startsWith("CARD_") && !"POSSIBLE_DUPLICATE".equals(c.asText())) {
                n++;
            }
        }
        return n;
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    @Test
    void arriveRecordsOnceWithoutTouchingTheStatusAndUndoClearsIt() throws Exception {
        long p = patient("1980-05-05", true, "GRANTED");
        long id = today(p, LocalTime.of(9, 0), false, null);

        MvcResult first = as(asRole(AccessRole.RECEPTION), post("/api/appointments/" + id + "/arrival").contentType(MediaType.APPLICATION_JSON).content("{\"ignored\":true}"));
        assertEquals(200, first.getResponse().getStatus(), first.getResponse().getContentAsString());
        assertTrue(first.getResponse().getHeader("Cache-Control").contains("no-store"));
        JsonNode row = json(first);
        assertEquals(id, row.get("appointmentId").asLong());
        assertEquals("DESK", row.get("arrival").get("source").asText());
        assertEquals("Test Reception", row.get("arrival").get("byName").asText());
        assertEquals("ARRIVED", row.get("desk").get("state").asText());
        assertEquals("SCHEDULED", row.get("status").asText(), "arrival is a timestamp, not a status");

        Map<String, Object> db = jdbc.queryForMap("select status, arrived_at, arrival_source, arrived_by_sub, arrived_by_name from appointments where id = ?", id);
        assertEquals("SCHEDULED", db.get("status"));
        assertEquals("DESK", db.get("arrival_source"));
        assertEquals(SUB_RECEPTION, db.get("arrived_by_sub"));
        assertEquals("Test Reception", db.get("arrived_by_name"));
        Object arrivedAt = db.get("arrived_at");
        assertNotNull(arrivedAt);
        assertEquals(1, auditCount(p, "APPOINTMENT_ARRIVED"));
        Map<String, Object> audit = jdbc.queryForMap("select resource_type, resource_id, detail, actor_role from audit_events where patient_id = ? and action = 'APPOINTMENT_ARRIVED'", p);
        assertEquals("APPOINTMENT", audit.get("resource_type"));
        assertEquals(id, ((Number) audit.get("resource_id")).longValue());
        assertEquals("source=DESK", audit.get("detail"));
        assertEquals("RECEPTION", audit.get("actor_role"));
        assertEquals(1, count("select count(*) from patient_activity where patient_id = ? and kind = 'APPOINTMENT_ARRIVED'", p));
        Map<String, Object> act = jdbc.queryForMap("select summary, summary_fr, actor_type, ref_id from patient_activity where patient_id = ? and kind = 'APPOINTMENT_ARRIVED'", p);
        assertEquals("Arrived at reception", act.get("summary"));
        assertEquals("Arrivée à l'accueil", act.get("summary_fr"));
        assertEquals("STAFF", act.get("actor_type"));
        // the detail carries who recorded the arrival (« Noté par », §7.9 / §10 step 17)
        JsonNode detail = json(as(asRole(AccessRole.RECEPTION), get("/api/appointments/" + id)));
        assertEquals("Test Reception", detail.get("arrivedByName").asText());

        // idempotent: nothing is rewritten and nothing is logged again
        clock.plus(java.time.Duration.ofMinutes(5));
        assertEquals(200, as(asRole(AccessRole.RECEPTION), post("/api/appointments/" + id + "/arrival")).getResponse().getStatus());
        assertEquals(arrivedAt, jdbc.queryForObject("select arrived_at from appointments where id = ?", Object.class, id));
        assertEquals(1, auditCount(p, "APPOINTMENT_ARRIVED"));
        assertEquals(1, count("select count(*) from patient_activity where patient_id = ? and kind = 'APPOINTMENT_ARRIVED'", p));

        // undo clears the four columns
        MvcResult undo = as(asRole(AccessRole.RECEPTION), delete("/api/appointments/" + id + "/arrival"));
        assertEquals(200, undo.getResponse().getStatus());
        assertTrue(undo.getResponse().getHeader("Cache-Control").contains("no-store"));
        assertTrue(json(undo).get("arrival").isNull());
        Map<String, Object> cleared = jdbc.queryForMap("select arrived_at, arrival_source, arrived_by_sub, arrived_by_name from appointments where id = ?", id);
        cleared.values().forEach(v -> assertNull(v));
        assertTrue(json(as(asRole(AccessRole.RECEPTION), get("/api/appointments/" + id))).get("arrivedByName").isNull());
        assertEquals(1, auditCount(p, "APPOINTMENT_ARRIVAL_UNDONE"));
        assertEquals(1, count("select count(*) from patient_activity where patient_id = ? and kind = 'APPOINTMENT_ARRIVAL_UNDONE'", p));
        Map<String, Object> undoneAct = jdbc.queryForMap("select summary, summary_fr from patient_activity where patient_id = ? and kind = 'APPOINTMENT_ARRIVAL_UNDONE'", p);
        assertEquals("Arrival undone", undoneAct.get("summary"));
        assertEquals("Arrivée annulée", undoneAct.get("summary_fr"));

        // a second undo is a 200 that writes nothing
        assertEquals(200, as(asRole(AccessRole.RECEPTION), delete("/api/appointments/" + id + "/arrival")).getResponse().getStatus());
        assertEquals(1, auditCount(p, "APPOINTMENT_ARRIVAL_UNDONE"));
        assertEquals(1, count("select count(*) from patient_activity where patient_id = ? and kind = 'APPOINTMENT_ARRIVAL_UNDONE'", p));
        // and the arrival can be recorded again
        assertEquals(200, as(asRole(AccessRole.RECEPTION), post("/api/appointments/" + id + "/arrival")).getResponse().getStatus());
        assertEquals(2, auditCount(p, "APPOINTMENT_ARRIVED"));
    }

    @Test
    void closedTomorrowAndUnknownAppointmentsAreRefused() throws Exception {
        long p = patient("1980-05-05", true, "GRANTED");
        for (String status : new String[]{"CANCELLED", "COMPLETED", "NO_SHOW"}) {
            long id = today(p, LocalTime.of(10, 0), false, status);
            MvcResult r = as(asRole(AccessRole.RECEPTION), post("/api/appointments/" + id + "/arrival"));
            assertEquals(409, r.getResponse().getStatus(), status);
            assertEquals("INVALID_STATE", json(r).get("error").asText());
            assertEquals("Appointment is closed", json(r).get("message").asText());
            MvcResult u = as(asRole(AccessRole.RECEPTION), delete("/api/appointments/" + id + "/arrival"));
            assertEquals(409, u.getResponse().getStatus(), status);
            assertEquals("Appointment is closed", json(u).get("message").asText());
        }
        long tomorrow = newAppointment(p, "GENERAL_CONSULT", "ORTHOPEDIC_SURGERY", "2026-10-15T09:00:00").get("appointment").get("id").asLong();
        MvcResult t = as(asRole(AccessRole.RECEPTION), post("/api/appointments/" + tomorrow + "/arrival"));
        assertEquals(409, t.getResponse().getStatus());
        assertEquals("INVALID_STATE", json(t).get("error").asText());
        assertEquals("Arrival can only be recorded on the appointment day", json(t).get("message").asText());
        assertEquals(409, as(asRole(AccessRole.RECEPTION), delete("/api/appointments/" + tomorrow + "/arrival")).getResponse().getStatus());
        assertNull(jdbc.queryForObject("select arrived_at from appointments where id = ?", Object.class, tomorrow));

        MvcResult missing = as(asRole(AccessRole.RECEPTION), post("/api/appointments/999999/arrival"));
        assertEquals(404, missing.getResponse().getStatus());
        assertEquals("NOT_FOUND", json(missing).get("error").asText());
        assertEquals("Appointment not found", json(missing).get("message").asText());
        assertEquals(404, as(asRole(AccessRole.RECEPTION), delete("/api/appointments/999999/arrival")).getResponse().getStatus());
        assertEquals(0, auditCount(p, "APPOINTMENT_ARRIVED"));
    }

    private MvcResult move(long id, String at) throws Exception {
        return as(asRole(AccessRole.RECEPTION), org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/appointments/" + id)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"GENERAL_CONSULT\",\"specialty\":\"ORTHOPEDIC_SURGERY\",\"scheduledAt\":\"%s\",\"durationMinutes\":30}".formatted(at)));
    }

    @Test
    void anArrivedAppointmentCannotMoveToAnotherDayNorBeDeleted() throws Exception {
        long p = patient("1980-05-05", true, "GRANTED");
        long id = today(p, LocalTime.of(9, 0), false, null);
        assertEquals(200, as(asRole(AccessRole.RECEPTION), post("/api/appointments/" + id + "/arrival")).getResponse().getStatus());
        String day = clock.instant().atZone(clock.getZone()).toLocalDate().toString();
        String nextDay = clock.instant().atZone(clock.getZone()).toLocalDate().plusDays(6).toString();

        MvcResult other = move(id, nextDay + "T09:00:00");
        assertEquals(409, other.getResponse().getStatus(), other.getResponse().getContentAsString());
        assertEquals("INVALID_STATE", json(other).get("error").asText());
        assertEquals("Undo the arrival before moving the appointment to another day", json(other).get("message").asText());
        Map<String, Object> db = jdbc.queryForMap("select scheduled_at, arrived_at from appointments where id = ?", id);
        assertNotNull(db.get("arrived_at"));
        assertEquals(Instant.parse(day + "T13:00:00Z"), instant(db.get("scheduled_at")), "the appointment did not move");

        // a later time on the same day keeps the arrival (the patient is still here)
        MvcResult later = move(id, day + "T15:00:00");
        assertEquals(200, later.getResponse().getStatus(), later.getResponse().getContentAsString());
        assertNotNull(jdbc.queryForObject("select arrived_at from appointments where id = ?", Object.class, id));
        assertEquals("ARRIVED", rowOf(list(), id).get("desk").get("state").asText());

        MvcResult del = as(asRole(AccessRole.RECEPTION), delete("/api/appointments/" + id));
        assertEquals(409, del.getResponse().getStatus(), del.getResponse().getContentAsString());
        assertEquals("Undo the arrival before deleting the appointment", json(del).get("message").asText());
        assertEquals(1L, count("select count(*) from appointments where id = ?", id));

        // once the arrival is undone both work again
        assertEquals(200, as(asRole(AccessRole.RECEPTION), delete("/api/appointments/" + id + "/arrival")).getResponse().getStatus());
        assertEquals(200, move(id, nextDay + "T09:00:00").getResponse().getStatus());
        assertEquals(204, as(asRole(AccessRole.RECEPTION), delete("/api/appointments/" + id)).getResponse().getStatus());
    }

    @Test
    void theArrivalDayIsTheBusinessDayNotTheUtcDay() throws Exception {
        long p = patient("1980-05-05", true, "GRANTED");
        // 23:30 Toronto on the frozen day is already the next UTC day; 00:30 the next Toronto day is not today
        long late = today(p, LocalTime.of(23, 30), false, null);
        assertEquals(200, as(asRole(AccessRole.RECEPTION), post("/api/appointments/" + late + "/arrival")).getResponse().getStatus());
        long early = today(p, LocalTime.of(0, 30), false, null);
        jdbc.update("update appointments set scheduled_at = ? where id = ?", Timestamp.from(Instant.parse("2026-10-15T04:30:00Z")), early);
        assertEquals(409, as(asRole(AccessRole.RECEPTION), post("/api/appointments/" + early + "/arrival")).getResponse().getStatus());
    }

    @Test
    void theListFollowsTheDeskStateTable() throws Exception {
        long granted = patient("1968-04-12", true, "GRANTED");
        long unknown = patient("1970-01-01", true, "UNKNOWN");
        long noContact = patient("1971-02-02", false, "UNKNOWN");
        long noDob = patient(null, true, "GRANTED");
        long go = today(granted, LocalTime.of(8, 0), true, null);
        long consentUnknown = today(unknown, LocalTime.of(8, 30), true, null);
        long missingQuestionnaire = today(granted, LocalTime.of(9, 0), false, null);
        long contactMissing = today(noContact, LocalTime.of(9, 30), true, null);
        long dobMissing = today(noDob, LocalTime.of(10, 0), true, null);
        long cancelled = today(granted, LocalTime.of(11, 0), false, "CANCELLED");
        long arrived = today(granted, LocalTime.of(12, 0), true, null);
        assertEquals(200, as(asRole(AccessRole.RECEPTION), post("/api/appointments/" + arrived + "/arrival")).getResponse().getStatus());

        MvcResult res = as(asRole(AccessRole.RECEPTION), get("/api/appointments/arrivals"));
        assertTrue(res.getResponse().getHeader("Cache-Control").contains("no-store"));
        JsonNode a = json(res);
        assertEquals("2026-10-14", a.get("date").asText());
        assertTrue(a.get("today").asBoolean());
        assertTrue(a.get("serverTime").asText().matches("\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\d"));

        JsonNode r = rowOf(a, go);
        assertEquals("GO", r.get("desk").get("state").asText());
        assertEquals(0, r.get("desk").get("reasons").size());
        assertEquals(0, nonCard(r.get("desk").get("notices")), "the card notices of 1B (CARD_NOT_ON_FILE here) are not what this test is about");
        assertEquals("RECEIVED", r.get("questionnaire").asText());
        assertTrue(r.get("linkUsable").asBoolean());
        assertEquals("2026-10-14T08:00:00", r.get("scheduledAt").asText());
        assertEquals(granted, r.get("patient").get("id").asLong());
        assertEquals("1968-04-12", r.get("patient").get("dateOfBirth").asText());
        assertEquals(58, r.get("patient").get("ageYears").asInt());
        assertTrue(r.get("arrival").isNull());
        assertFalse(r.get("walkIn").asBoolean());
        assertTrue(r.get("previsit").isNull());
        assertTrue(r.get("portal").isNull());

        r = rowOf(a, consentUnknown);
        assertEquals("GO", r.get("desk").get("state").asText(), "a notice never flips the state");
        assertEquals("CONSENT_UNKNOWN", r.get("desk").get("notices").get(0).asText());

        r = rowOf(a, missingQuestionnaire);
        assertEquals("CHECK", r.get("desk").get("state").asText());
        assertEquals("QUESTIONNAIRE_MISSING", r.get("desk").get("reasons").get(0).asText());
        assertEquals("MISSING", r.get("questionnaire").asText());

        r = rowOf(a, contactMissing);
        assertEquals("CHECK", r.get("desk").get("state").asText());
        assertEquals("CONTACT_MISSING", r.get("desk").get("reasons").get(0).asText());
        assertTrue(r.get("patient").get("contactMissing").asBoolean());
        assertEquals(0, nonCard(r.get("desk").get("notices")), "no consent notice when there is no contact value");

        r = rowOf(a, dobMissing);
        assertEquals("CHECK", r.get("desk").get("state").asText());
        assertEquals("DOB_MISSING", r.get("desk").get("reasons").get(0).asText());
        assertTrue(r.get("patient").get("ageYears").isNull());

        r = rowOf(a, cancelled);
        assertEquals("CLOSED", r.get("desk").get("state").asText());
        assertEquals(0, r.get("desk").get("reasons").size());
        assertEquals(0, nonCard(r.get("desk").get("notices")), "the card notices of 1B (CARD_NOT_ON_FILE here) are not what this test is about");

        r = rowOf(a, arrived);
        assertEquals("ARRIVED", r.get("desk").get("state").asText());
        assertEquals("Test Reception", r.get("arrival").get("byName").asText());
        assertEquals("DESK", r.get("arrival").get("source").asText());

        // ordered by time, then id
        List<String> times = new ArrayList<>();
        a.get("rows").forEach(x -> times.add(x.get("scheduledAt").asText() + "/" + String.format("%012d", x.get("appointmentId").asLong())));
        assertEquals(times.stream().sorted().toList(), times);

        // counts add up (other tests share the day, so only the identities are asserted)
        JsonNode c = a.get("counts");
        int rows = a.get("rows").size();
        assertEquals(rows, c.get("expected").asInt() + c.get("arrived").asInt() + c.get("closed").asInt());
        assertTrue(c.get("toCheck").asInt() >= 3 && c.get("toCheck").asInt() <= c.get("expected").asInt());
        assertTrue(c.get("arrived").asInt() >= 1);
        assertTrue(c.get("closed").asInt() >= 1);
        int walkIns = 0;
        for (JsonNode x : a.get("rows")) {
            if (x.get("walkIn").asBoolean()) walkIns++;
        }
        assertEquals(walkIns, c.get("walkIns").asInt()); // other classes create walk-ins on the same frozen day
    }

    @Test
    void anotherDayAndABadDate() throws Exception {
        long p = patient("1980-05-05", true, "GRANTED");
        long tomorrow = newAppointment(p, "GENERAL_CONSULT", "ORTHOPEDIC_SURGERY", "2026-10-15T09:00:00").get("appointment").get("id").asLong();
        MvcResult r = as(asRole(AccessRole.RECEPTION), get("/api/appointments/arrivals").param("date", "2026-10-15"));
        assertEquals(200, r.getResponse().getStatus());
        JsonNode a = json(r);
        assertEquals("2026-10-15", a.get("date").asText());
        assertFalse(a.get("today").asBoolean());
        JsonNode row = rowOf(a, tomorrow);
        assertEquals("CHECK", row.get("desk").get("state").asText());
        assertEquals(400, as(asRole(AccessRole.RECEPTION), get("/api/appointments/arrivals").param("date", "tomorrow")).getResponse().getStatus());
    }

    @Test
    void theListRunsABoundedNumberOfStatements() throws Exception {
        for (int i = 0; i < 20; i++) {
            long p = patient("1975-03-03", true, "GRANTED");
            today(p, LocalTime.of(13, i), false, null);
        }
        var stats = sessionFactory.getStatistics();
        stats.setStatisticsEnabled(true);
        try {
            stats.clear();
            var dto = arrivalService.list(null);
            assertTrue(dto.rows().size() >= 20);
            long statements = stats.getPrepareStatementCount();
            // 1B adds two flag queries and the walk-in options (one questionnaire query plus one lazy collection per definition): a constant, never per row
            assertTrue(statements <= 12, "the day list must not issue one statement per row, got " + statements + " for " + dto.rows().size() + " rows");
        } finally {
            stats.setStatisticsEnabled(false);
        }
    }
}
