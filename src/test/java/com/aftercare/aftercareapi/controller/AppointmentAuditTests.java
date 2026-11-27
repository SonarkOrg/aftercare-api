package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Reads of appointments are audited after the read returned (spec 6.2); a 404 writes nothing. */
class AppointmentAuditTests extends IntegrationTest {

    /** A reception staff member with its own subject so earlier tests never pre-log the patient for it. */
    private String receptionist() throws Exception {
        String sub = "test|aud-" + uniqueSuffix();
        newStaff("Audit Reception", "OTHER", "RECEPTION", null, sub);
        return sub;
    }

    private long today(long patientId, String time) throws Exception {
        long id = newAppointment(patientId, "GENERAL_CONSULT", "ORTHOPEDIC_SURGERY", "2026-10-15T" + time + ":00").get("appointment").get("id").asLong();
        jdbc.update("update appointments set scheduled_at = ? where id = ?",
                Timestamp.from(Instant.parse("2026-10-14T" + String.format("%02d", Integer.parseInt(time.substring(0, 2)) + 4) + time.substring(2) + ":00Z")), id);
        return id;
    }

    private long rows(long patientId, String sub, String action) {
        return jdbc.queryForObject("select count(*) from audit_events where patient_id = ? and actor_sub = ? and action = ?", Long.class,
                patientId, sub, action);
    }

    @Test
    void theFirstArrivalsListLogsEachPatientOnceAndThePollsLogNothing() throws Exception {
        long p1 = newPatient();
        long p2 = newPatient();
        today(p1, "09:00");
        today(p2, "09:30");
        String sub = receptionist();
        RequestPostProcessor who = staffAs(sub);
        assertEquals(200, as(who, get("/api/appointments/arrivals")).getResponse().getStatus());
        for (long p : new long[]{p1, p2}) {
            assertEquals(1, rows(p, sub, "APPOINTMENT_LIST_VIEWED"));
            Map<String, Object> row = jdbc.queryForMap("select resource_type, resource_id, detail, actor_role, actor_name from audit_events "
                    + "where patient_id = ? and actor_sub = ? and action = 'APPOINTMENT_LIST_VIEWED'", p, sub);
            assertEquals("APPOINTMENT", row.get("resource_type"));
            assertNull(row.get("resource_id"));
            assertEquals("list=arrivals", row.get("detail"));
            assertEquals("RECEPTION", row.get("actor_role"));
            assertEquals("Audit Reception", row.get("actor_name"));
        }
        long total = jdbc.queryForObject("select count(*) from audit_events where actor_sub = ?", Long.class, sub);
        for (int i = 0; i < 10; i++) {
            assertEquals(200, as(who, get("/api/appointments/arrivals")).getResponse().getStatus());
        }
        assertEquals(total, jdbc.queryForObject("select count(*) from audit_events where actor_sub = ?", Long.class, sub),
                "ten more polls wrote rows");
    }

    @Test
    void theScheduleListsAreAuditedWithTheirOwnDetail() throws Exception {
        long p = newPatient();
        long id = today(p, "10:00");
        String sub = receptionist();
        RequestPostProcessor who = staffAs(sub);
        JsonNode list = json(as(who, get("/api/appointments").param("from", "2026-10-14").param("to", "2026-10-14")));
        assertTrue(list.toString().contains("\"id\":" + id));
        assertEquals(1, rows(p, sub, "APPOINTMENT_LIST_VIEWED"));
        assertEquals("list=schedule", jdbc.queryForObject("select detail from audit_events where patient_id = ? and actor_sub = ?", String.class, p, sub));
        // the patient's own appointment list, for a second patient, is logged for that patient (even when empty)
        long q = newPatient();
        assertEquals(200, as(who, get("/api/patients/" + q + "/appointments")).getResponse().getStatus());
        assertEquals(1, rows(q, sub, "APPOINTMENT_LIST_VIEWED"));
        // an unknown patient is a 404 and writes nothing
        long before = jdbc.queryForObject("select count(*) from audit_events where actor_sub = ?", Long.class, sub);
        assertEquals(404, as(who, get("/api/patients/999999/appointments")).getResponse().getStatus());
        assertEquals(before, jdbc.queryForObject("select count(*) from audit_events where actor_sub = ?", Long.class, sub));
    }

    @Test
    void theDetailWritesAppointmentViewedAndA404WritesNothing() throws Exception {
        long p = newPatient();
        long id = today(p, "11:00");
        String sub = receptionist();
        assertEquals(200, as(staffAs(sub), get("/api/appointments/" + id)).getResponse().getStatus());
        assertEquals(1, rows(p, sub, "APPOINTMENT_VIEWED"));
        Map<String, Object> row = jdbc.queryForMap("select resource_type, resource_id, detail from audit_events where patient_id = ? and actor_sub = ? and action = 'APPOINTMENT_VIEWED'", p, sub);
        assertEquals("APPOINTMENT", row.get("resource_type"));
        assertEquals(id, ((Number) row.get("resource_id")).longValue());
        assertEquals("intake=redacted", row.get("detail"));
        // a clinical role reads the intake: the detail says so
        assertEquals(200, call(get("/api/appointments/" + id)).getResponse().getStatus());
        assertEquals("intake", jdbc.queryForObject("select detail from audit_events where patient_id = ? and action = 'APPOINTMENT_VIEWED' and actor_sub = 'auth0|nurse-a'", String.class, p));
        // every view is a row (no per-day dedupe on the detail)
        assertEquals(200, as(staffAs(sub), get("/api/appointments/" + id)).getResponse().getStatus());
        assertEquals(2, rows(p, sub, "APPOINTMENT_VIEWED"));
        long before = jdbc.queryForObject("select count(*) from audit_events where actor_sub = ?", Long.class, sub);
        assertEquals(404, as(staffAs(sub), get("/api/appointments/999999")).getResponse().getStatus());
        assertEquals(before, jdbc.queryForObject("select count(*) from audit_events where actor_sub = ?", Long.class, sub));
    }

    @Test
    void regeneratingALinkWritesAccessLinkIssued() throws Exception {
        long p = newPatient();
        long id = newAppointment(p, "GENERAL_CONSULT", "ORTHOPEDIC_SURGERY", "2026-10-16T09:00:00").get("appointment").get("id").asLong();
        String sub = receptionist();
        assertEquals(200, as(staffAs(sub), post("/api/appointments/" + id + "/access-code")).getResponse().getStatus());
        List<Map<String, Object>> rows = jdbc.queryForList("select resource_type, resource_id, detail, actor_role from audit_events "
                + "where patient_id = ? and action = 'ACCESS_LINK_ISSUED'", p);
        // PRIV-A-02: the creation issues a link too (source=create), then the regeneration
        assertEquals(2, rows.size(), "creation (source=create) and regeneration");
        List<Map<String, Object>> regen = rows.stream().filter(r -> "source=regenerate".equals(r.get("detail"))).toList();
        assertEquals(1, regen.size());
        assertEquals(1, rows.stream().filter(r -> "source=create".equals(r.get("detail"))).count());
        rows = regen;
        assertEquals("APPOINTMENT", rows.get(0).get("resource_type"));
        assertEquals(id, ((Number) rows.get(0).get("resource_id")).longValue());
        assertEquals("source=regenerate", rows.get(0).get("detail"));
        assertEquals("RECEPTION", rows.get(0).get("actor_role"));
        // a refused regeneration writes nothing
        jdbc.update("update appointments set status = 'CANCELLED' where id = ?", id);
        assertEquals(409, as(staffAs(sub), post("/api/appointments/" + id + "/access-code")).getResponse().getStatus());
        assertEquals(2, jdbc.queryForObject("select count(*) from audit_events where patient_id = ? and action = 'ACCESS_LINK_ISSUED'", Long.class, p));
        assertEquals(404, as(staffAs(sub), MockMvcRequestBuilders.post("/api/appointments/999999/access-code")).getResponse().getStatus());
    }
}
