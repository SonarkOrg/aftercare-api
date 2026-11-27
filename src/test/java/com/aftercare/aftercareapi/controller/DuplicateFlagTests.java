package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Duplicate flags (spec 11.3): flag, idempotent re-flag, list, clear, foreign flag, audit. Every test creates its own
 * « Zzz-Test » patients and asserts on their ids only (the shared H2 database is never truncated).
 */
class DuplicateFlagTests extends DeskTestBase {

    private MvcResult flag(AccessRole role, long patientId, Object other) throws Exception {
        String body = other == null ? "{}" : "{\"otherPatientId\":" + other + "}";
        return as(asRole(role), post("/api/patients/" + patientId + "/duplicate-flags")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private MvcResult clear(AccessRole role, long patientId, long flagId) throws Exception {
        return as(asRole(role), post("/api/patients/" + patientId + "/duplicate-flags/" + flagId + "/clear"));
    }

    private JsonNode list(AccessRole role) throws Exception {
        MvcResult r = as(asRole(role), get("/api/patients/duplicate-flags?status=OPEN"));
        assertEquals(200, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        assertTrue(r.getResponse().getHeader("Cache-Control").contains("no-store"));
        return json(r);
    }

    private static JsonNode entry(JsonNode list, long flagId) {
        for (JsonNode n : list) {
            if (n.get("id").asLong() == flagId) {
                return n;
            }
        }
        return null;
    }

    private long flagRows(long a, long b) {
        return count("select count(*) from patient_duplicate_flags where patient_id = ? and other_patient_id = ?",
                Math.min(a, b), Math.max(a, b));
    }

    @Test
    void flagStoresTheSmallerIdFirstAndAReFlagReturnsTheOpenOne() throws Exception {
        long p1 = patient();
        long p2 = patient();
        long lo = Math.min(p1, p2);
        long hi = Math.max(p1, p2);
        // posted from the larger id on purpose
        MvcResult first = flag(AccessRole.RECEPTION, hi, lo);
        assertEquals(201, first.getResponse().getStatus(), first.getResponse().getContentAsString());
        assertTrue(first.getResponse().getHeader("Cache-Control").contains("no-store"));
        JsonNode body = json(first);
        assertEquals(lo, body.get("patientId").asLong());
        assertEquals(hi, body.get("otherPatientId").asLong());
        assertNotNull(body.get("flaggedAt").asText());
        long id = body.get("id").asLong();

        MvcResult again = flag(AccessRole.NURSE, lo, hi);
        assertEquals(200, again.getResponse().getStatus());
        assertEquals(id, json(again).get("id").asLong());
        assertEquals(1, flagRows(lo, hi));
        assertEquals(1, auditCount(lo, "DUPLICATE_FLAGGED"), "an idempotent re-flag writes nothing");
        assertEquals(1, auditCount(hi, "DUPLICATE_FLAGGED"));
        Map<String, Object> row = jdbc.queryForMap("select status, flagged_by_sub, flagged_by_name from patient_duplicate_flags where id = ?", id);
        assertEquals("OPEN", row.get("status"));
        assertEquals(SUB_RECEPTION, row.get("flagged_by_sub"));
        assertEquals("Test Reception", row.get("flagged_by_name"));
    }

    @Test
    void aFlagWritesTwoAuditRowsAndNeverNamesTheOtherPatient() throws Exception {
        long p1 = patient();
        long p2 = patient();
        long id = json(flag(AccessRole.RECEPTION, p1, p2)).get("id").asLong();
        for (long p : new long[]{p1, p2}) {
            List<Map<String, Object>> rows = jdbc.queryForList("select resource_type, resource_id, detail, actor_sub, actor_role from audit_events "
                    + "where patient_id = ? and action = 'DUPLICATE_FLAGGED'", p);
            assertEquals(1, rows.size());
            assertEquals("PATIENT", rows.get(0).get("resource_type"));
            assertEquals(p, ((Number) rows.get(0).get("resource_id")).longValue());
            assertEquals("other=flagged", rows.get(0).get("detail"));
            assertEquals(SUB_RECEPTION, rows.get(0).get("actor_sub"));
            assertEquals("RECEPTION", rows.get(0).get("actor_role"));
        }
        assertEquals(200, clear(AccessRole.RECEPTION, p2, id).getResponse().getStatus());
        for (long p : new long[]{p1, p2}) {
            assertEquals(1, auditCount(p, "DUPLICATE_FLAG_CLEARED"));
            assertEquals("other=cleared", jdbc.queryForObject("select detail from audit_events where patient_id = ? and action = 'DUPLICATE_FLAG_CLEARED'", String.class, p));
        }
    }

    @Test
    void validationAndNotFound() throws Exception {
        long p = patient();
        assertEquals(400, flag(AccessRole.RECEPTION, p, null).getResponse().getStatus(), "missing otherPatientId");
        MvcResult same = flag(AccessRole.RECEPTION, p, p);
        assertEquals(400, same.getResponse().getStatus());
        assertTrue(json(same).get("fieldErrors").has("otherPatientId"));
        assertEquals(400, flag(AccessRole.RECEPTION, p, "\"x\"").getResponse().getStatus());
        assertEquals(404, flag(AccessRole.RECEPTION, p, 999_999_999L).getResponse().getStatus(), "unknown other patient");
        assertEquals(404, flag(AccessRole.RECEPTION, 999_999_998L, p).getResponse().getStatus(), "unknown patient");
        assertEquals(400, flag(AccessRole.RECEPTION, 999_999_998L, null).getResponse().getStatus(), "{} is 400 even for an unknown id");
        assertEquals(0, count("select count(*) from patient_duplicate_flags where patient_id = ? or other_patient_id = ?", p, p));
        MvcResult badStatus = as(asRole(AccessRole.RECEPTION), get("/api/patients/duplicate-flags?status=ALL"));
        assertEquals(400, badStatus.getResponse().getStatus());
    }

    @Test
    void theListHasNamesAndBirthDatesOnlyAndNewestFirst() throws Exception {
        long p1 = patient("Zzz-Test-Dupa-" + uniqueSuffix(), "514-555-0111", "zzz-dup-a-" + uniqueSuffix() + "@example.com");
        long p2 = patient("Zzz-Test-Dupb-" + uniqueSuffix(), "514-555-0111", "zzz-dup-b-" + uniqueSuffix() + "@example.com");
        long p3 = patient();
        long older = json(flag(AccessRole.RECEPTION, p1, p2)).get("id").asLong();
        clock.plus(java.time.Duration.ofMinutes(5));
        long newer = json(flag(AccessRole.RECEPTION, p1, p3)).get("id").asLong();

        for (AccessRole role : new AccessRole[]{AccessRole.RECEPTION, AccessRole.NURSE, AccessRole.PHYSICIAN, AccessRole.ADMIN}) {
            JsonNode all = list(role);
            JsonNode e = entry(all, older);
            assertNotNull(e, role.name());
            assertEquals(Math.min(p1, p2), e.get("a").get("id").asLong());
            assertEquals(Math.max(p1, p2), e.get("b").get("id").asLong());
            assertEquals("1990-01-15", e.get("a").get("dateOfBirth").asText());
            assertTrue(e.get("a").get("firstName").asText().startsWith("Zzz-Test-"));
            assertTrue(e.get("a").get("possibleDuplicate").asBoolean());
            assertTrue(e.get("b").get("possibleDuplicate").asBoolean());
            assertEquals("Test Reception", e.get("flaggedByName").asText());
            String raw = e.toString();
            for (String forbidden : new String[]{"@example.com", "514-555", "phone", "email", "healthNumber", "healthNumberMasked", "address"}) {
                assertFalse(raw.contains(forbidden), role + " leaked " + forbidden + " in " + raw);
            }
            int posNewer = indexOf(all, newer);
            int posOlder = indexOf(all, older);
            assertTrue(posNewer >= 0 && posNewer < posOlder, "newest first");
        }
    }

    private static int indexOf(JsonNode list, long flagId) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).get("id").asLong() == flagId) {
                return i;
            }
        }
        return -1;
    }

    @Test
    void theListIsAuditedOncePerPatientWithoutAnyQuery() throws Exception {
        long p1 = patient();
        long p2 = patient();
        flag(AccessRole.RECEPTION, p1, p2);
        long before1 = auditCount(p1, "PATIENT_SEARCHED");
        list(AccessRole.NURSE);
        for (long p : new long[]{p1, p2}) {
            List<Map<String, Object>> rows = jdbc.queryForList("select detail, resource_type, actor_sub from audit_events where patient_id = ? "
                    + "and action = 'PATIENT_SEARCHED'", p);
            assertEquals(1, rows.size());
            assertEquals("list=duplicates", rows.get(0).get("detail"));
            assertEquals("PATIENT", rows.get(0).get("resource_type"));
            assertEquals(SUB_NURSE, rows.get(0).get("actor_sub"));
        }
        assertEquals(0, before1);
    }

    @Test
    void clearIsFinalAndANewFlagIsANewRow() throws Exception {
        long p1 = patient();
        long p2 = patient();
        long id = json(flag(AccessRole.RECEPTION, p1, p2)).get("id").asLong();
        MvcResult cleared = clear(AccessRole.NURSE, p1, id);
        assertEquals(200, cleared.getResponse().getStatus(), cleared.getResponse().getContentAsString());
        Map<String, Object> row = jdbc.queryForMap("select status, cleared_by_sub, cleared_by_name, cleared_at from patient_duplicate_flags where id = ?", id);
        assertEquals("CLEARED", row.get("status"));
        assertEquals(SUB_NURSE, row.get("cleared_by_sub"));
        assertEquals("Test Nurse", row.get("cleared_by_name"));
        assertNotNull(row.get("cleared_at"));
        assertNull(entry(list(AccessRole.RECEPTION), id));

        MvcResult twice = clear(AccessRole.NURSE, p2, id);
        assertEquals(409, twice.getResponse().getStatus());
        assertEquals("INVALID_STATE", json(twice).get("error").asText());
        assertEquals(1, auditCount(p1, "DUPLICATE_FLAG_CLEARED"), "the refused second clear writes nothing");

        MvcResult fresh = flag(AccessRole.RECEPTION, p2, p1);
        assertEquals(201, fresh.getResponse().getStatus());
        long id2 = json(fresh).get("id").asLong();
        assertNotEquals(id, id2);
        assertEquals(2, flagRows(p1, p2));
    }

    @Test
    void aFlagOfAnotherPatientIsNotFound() throws Exception {
        long p1 = patient();
        long p2 = patient();
        long stranger = patient();
        long id = json(flag(AccessRole.RECEPTION, p1, p2)).get("id").asLong();
        assertEquals(404, clear(AccessRole.RECEPTION, stranger, id).getResponse().getStatus());
        assertEquals(404, clear(AccessRole.RECEPTION, p1, 999_999_999L).getResponse().getStatus());
        assertEquals("OPEN", jdbc.queryForObject("select status from patient_duplicate_flags where id = ?", String.class, id));
        assertEquals(0, auditCount(stranger, "DUPLICATE_FLAG_CLEARED"));
        assertEquals(200, clear(AccessRole.RECEPTION, p2, id).getResponse().getStatus(), "either file of the pair can clear it");
    }

    @Test
    void possibleDuplicateIsTrueOnBothPatientsInArrivalsWhileOpen() throws Exception {
        long p1 = patient();
        long p2 = patient();
        long other = patient();
        long a1 = today(p1, LocalTime.of(9, 0));
        long a2 = today(p2, LocalTime.of(9, 15));
        long a3 = today(other, LocalTime.of(9, 30));
        long id = json(flag(AccessRole.RECEPTION, p1, p2)).get("id").asLong();

        JsonNode arrivals = json(arrivals(AccessRole.RECEPTION));
        assertTrue(rowIn(arrivals, a1).get("patient").get("possibleDuplicate").asBoolean());
        assertTrue(rowIn(arrivals, a2).get("patient").get("possibleDuplicate").asBoolean());
        assertFalse(rowIn(arrivals, a3).get("patient").get("possibleDuplicate").asBoolean());
        assertTrue(rowIn(arrivals, a1).get("desk").toString().contains("POSSIBLE_DUPLICATE"), rowIn(arrivals, a1).get("desk").toString());

        assertEquals(200, clear(AccessRole.RECEPTION, p1, id).getResponse().getStatus());
        arrivals = json(arrivals(AccessRole.RECEPTION));
        assertFalse(rowIn(arrivals, a1).get("patient").get("possibleDuplicate").asBoolean());
        assertFalse(rowIn(arrivals, a2).get("patient").get("possibleDuplicate").asBoolean());
    }

    @Test
    void anUnlinkedLoginIsRefused() throws Exception {
        long p = patient();
        MvcResult r = as(UNLINKED, post("/api/patients/" + p + "/duplicate-flags").contentType(MediaType.APPLICATION_JSON)
                .content("{\"otherPatientId\":1}"));
        assertEquals(403, r.getResponse().getStatus());
        assertEquals(403, as(UNLINKED, get("/api/patients/duplicate-flags")).getResponse().getStatus());
    }
}
