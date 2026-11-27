package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** Card note (billing marker) and the card reasons / notices of the desk state (spec 11.2, 11.3). */
class CardNoteTests extends DeskTestBase {

    private MvcResult note(AccessRole role, long id, String body) throws Exception {
        return as(asRole(role), put("/api/appointments/" + id + "/card-note").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private void expiry(long patientId, YearMonth ym) {
        jdbc.update("update patients set health_card_expiry_year = ?, health_card_expiry_month = ?, health_card_expiry_source = 'STAFF' where id = ?",
                ym.getYear(), ym.getMonthValue(), patientId);
    }

    private static boolean has(JsonNode list, String code) {
        for (JsonNode n : list) {
            if (code.equals(n.asText())) {
                return true;
            }
        }
        return false;
    }

    @Test
    void aNoteIsSetClearedAuditedAndShownEverywhere() throws Exception {
        long p = patient();
        long id = today(p, LocalTime.of(9, 30));
        arrive(id);

        MvcResult set = note(AccessRole.RECEPTION, id, "{\"note\":\"NO_CARD\"}");
        assertEquals(200, set.getResponse().getStatus(), set.getResponse().getContentAsString());
        assertTrue(set.getResponse().getHeader("Cache-Control").contains("no-store"));
        JsonNode row = json(set);
        assertEquals(id, row.get("appointmentId").asLong());
        assertEquals("NO_CARD", row.get("cardNote").get("note").asText());
        assertEquals("Test Reception", row.get("cardNote").get("byName").asText());
        assertFalse(row.get("cardNote").get("at").isNull());
        assertEquals("note=NO_CARD", jdbc.queryForObject("select detail from audit_events where patient_id = ? and action = 'APPOINTMENT_CARD_NOTED' order by id desc limit 1", String.class, p));
        assertEquals("APPOINTMENT", jdbc.queryForObject("select resource_type from audit_events where patient_id = ? and action = 'APPOINTMENT_CARD_NOTED' limit 1", String.class, p));

        // shown in the list of the day, in AppointmentDTO and in the detail
        assertEquals("NOT_VALID_TODAY", json(note(AccessRole.NURSE, id, "{\"note\":\"NOT_VALID_TODAY\"}")).get("cardNote").get("note").asText());
        assertEquals("NOT_VALID_TODAY", rowOf(id).get("cardNote").get("note").asText());
        JsonNode detail = json(as(asRole(AccessRole.RECEPTION), get("/api/appointments/" + id)));
        assertEquals("NOT_VALID_TODAY", detail.get("cardNote").get("note").asText());
        String today = LocalDate.now(clock).toString();
        JsonNode listed = null;
        for (JsonNode a : json(as(asRole(AccessRole.RECEPTION), get("/api/appointments?from=" + today + "&to=" + today)))) {
            if (a.get("id").asLong() == id) {
                listed = a;
            }
        }
        assertNotNull(listed);
        assertEquals("NOT_VALID_TODAY", listed.get("cardNote").get("note").asText());

        MvcResult clear = note(AccessRole.RECEPTION, id, "{\"note\":null}");
        assertEquals(200, clear.getResponse().getStatus());
        assertTrue(json(clear).get("cardNote").isNull());
        assertEquals(0, count("select count(*) from appointments where id = ? and (card_note is not null or card_note_at is not null or card_note_by_name is not null)", id));
        assertEquals("note=cleared", jdbc.queryForObject("select detail from audit_events where patient_id = ? and action = 'APPOINTMENT_CARD_NOTED' order by id desc limit 1", String.class, p));
        assertEquals(200, note(AccessRole.RECEPTION, id, "{}").getResponse().getStatus(), "an empty object clears too");
    }

    @Test
    void aNoteIsOnlyForAnArrivedOpenAppointmentOfToday() throws Exception {
        long p = patient();
        long notArrived = today(p, LocalTime.of(9, 0));
        MvcResult r = note(AccessRole.RECEPTION, notArrived, "{\"note\":\"NO_CARD\"}");
        assertEquals(409, r.getResponse().getStatus());
        assertEquals("INVALID_STATE", json(r).get("error").asText());

        long closed = today(p, LocalTime.of(10, 0));
        arrive(closed);
        jdbc.update("update appointments set status = 'COMPLETED' where id = ?", closed);
        assertEquals(409, note(AccessRole.RECEPTION, closed, "{\"note\":\"NO_CARD\"}").getResponse().getStatus());

        long tomorrow = newAppointment(p, "GENERAL_CONSULT", ORTHO, LocalDate.now(clock).plusDays(1).atTime(9, 0) + ":00").get("appointment").get("id").asLong();
        jdbc.update("update appointments set arrived_at = scheduled_at, arrival_source = 'DESK' where id = ?", tomorrow);
        assertEquals(409, note(AccessRole.RECEPTION, tomorrow, "{\"note\":\"NO_CARD\"}").getResponse().getStatus());

        assertEquals(404, note(AccessRole.RECEPTION, 99999999L, "{\"note\":\"NO_CARD\"}").getResponse().getStatus());
        long ok = today(p, LocalTime.of(11, 0));
        arrive(ok);
        assertEquals(400, note(AccessRole.RECEPTION, ok, "{\"note\":\"FREE_TEXT\"}").getResponse().getStatus());
        assertEquals(0, auditCount(p, "APPOINTMENT_CARD_NOTED"));
    }

    @Test
    void aNoteRemovesCardExpiredFromThatRowOnly() throws Exception {
        long p = patient();
        expiry(p, YearMonth.from(LocalDate.now(clock)).minusMonths(1));
        long first = today(p, LocalTime.of(9, 0));
        long second = today(p, LocalTime.of(15, 0));
        arrive(first);
        JsonNode before = rowOf(first);
        assertEquals("EXPIRED", before.get("patient").get("card").get("status").asText());
        assertTrue(has(before.get("desk").get("reasons"), "CARD_EXPIRED"));
        assertTrue(has(rowOf(second).get("desk").get("reasons"), "CARD_EXPIRED"));
        assertEquals("CHECK", rowOf(second).get("desk").get("state").asText());

        note(AccessRole.RECEPTION, first, "{\"note\":\"NOT_VALID_TODAY\"}");
        assertFalse(has(rowOf(first).get("desk").get("reasons"), "CARD_EXPIRED"));
        assertTrue(has(rowOf(second).get("desk").get("reasons"), "CARD_EXPIRED"), "the other appointment keeps the reason");

        // a new expiry in the future recomputes the card status (no reason on either row), clearing the note brings it back
        note(AccessRole.RECEPTION, first, "{\"note\":null}");
        assertTrue(has(rowOf(first).get("desk").get("reasons"), "CARD_EXPIRED"));
        expiry(p, YearMonth.from(LocalDate.now(clock)).plusMonths(24));
        assertFalse(has(rowOf(first).get("desk").get("reasons"), "CARD_EXPIRED"));
        assertEquals("OK", rowOf(first).get("patient").get("card").get("status").asText());
    }

    @Test
    void deskReasonsAndNoticesFollowTheCardStatus() throws Exception {
        LocalDate today = LocalDate.now(clock);

        long none = patient();
        long noneAppt = today(none, LocalTime.of(8, 0));
        JsonNode r = rowOf(noneAppt);
        assertEquals("NONE", r.get("patient").get("card").get("status").asText());
        assertTrue(has(r.get("desk").get("notices"), "CARD_NOT_ON_FILE"));
        assertFalse(has(r.get("desk").get("reasons"), "CARD_EXPIRED"), "the number is optional: never a reason");

        long unknown = patient();
        jdbc.update("update patients set health_number_enc = 'x' where id = ?", unknown); // only the presence is read by the desk
        long unknownAppt = today(unknown, LocalTime.of(8, 5));
        r = rowOf(unknownAppt);
        assertEquals("UNKNOWN", r.get("patient").get("card").get("status").asText());
        assertTrue(has(r.get("desk").get("notices"), "CARD_EXPIRY_UNKNOWN"));
        assertFalse(has(r.get("desk").get("notices"), "CARD_NOT_ON_FILE"));

        long expiring = patient();
        expiry(expiring, YearMonth.from(today));
        long expiringAppt = today(expiring, LocalTime.of(8, 10));
        r = rowOf(expiringAppt);
        assertEquals("EXPIRING", r.get("patient").get("card").get("status").asText());
        assertTrue(has(r.get("desk").get("notices"), "CARD_EXPIRING"));
        assertFalse(has(r.get("desk").get("reasons"), "CARD_EXPIRED"));

        long ok = patient();
        jdbc.update("update patients set health_number_enc = 'x' where id = ?", ok);
        expiry(ok, YearMonth.from(today).plusMonths(24));
        long okAppt = today(ok, LocalTime.of(8, 15));
        r = rowOf(okAppt);
        assertEquals("OK", r.get("patient").get("card").get("status").asText());
        YearMonth future = YearMonth.from(today).plusMonths(24);
        assertEquals(String.format("%d-%02d", future.getYear(), future.getMonthValue()), r.get("patient").get("card").get("expiry").asText());
        for (String c : new String[]{"CARD_NOT_ON_FILE", "CARD_EXPIRY_UNKNOWN", "CARD_EXPIRING", "POSSIBLE_DUPLICATE"}) {
            assertFalse(has(r.get("desk").get("notices"), c), c);
        }

        // an open duplicate flag shows POSSIBLE_DUPLICATE on both patients; a cleared one does not
        long other = patient();
        long otherAppt = today(other, LocalTime.of(8, 20));
        long lo = Math.min(ok, other);
        long hi = Math.max(ok, other);
        jdbc.update("insert into patient_duplicate_flags (patient_id, other_patient_id, status, flagged_at, flagged_by_sub) values (?, ?, 'OPEN', current_timestamp, 'test|reception')", lo, hi);
        assertTrue(has(rowOf(okAppt).get("desk").get("notices"), "POSSIBLE_DUPLICATE"));
        assertTrue(rowOf(okAppt).get("patient").get("possibleDuplicate").asBoolean());
        assertTrue(has(rowOf(otherAppt).get("desk").get("notices"), "POSSIBLE_DUPLICATE"));
        jdbc.update("update patient_duplicate_flags set status = 'CLEARED' where patient_id = ? and other_patient_id = ?", lo, hi);
        assertFalse(has(rowOf(okAppt).get("desk").get("notices"), "POSSIBLE_DUPLICATE"));
        assertFalse(rowOf(okAppt).get("patient").get("possibleDuplicate").asBoolean());
    }
}
