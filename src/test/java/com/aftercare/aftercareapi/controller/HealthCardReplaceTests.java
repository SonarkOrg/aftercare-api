package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Services.PhiCrypto;
import com.aftercare.aftercareapi.support.DeskTestData;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Duration;
import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** DESK-01: PUT /api/patients/{id}/health-card with confirmReplace. Test data: « Zzz-Test … » names, numbers from namFor(). */
class HealthCardReplaceTests extends DeskTestData {

    static final String CONFIRMED = "replaced; source=desk; confirmed";

    @Autowired
    PhiCrypto crypto;

    private MvcResult put(String sub, long id, String body) throws Exception {
        return send(staffAs(sub), "PUT", "/api/patients/" + id + "/health-card", body);
    }

    private String body(String nam, String extra) {
        return "{\"healthNumber\":\"" + nam + "\",\"confirmReplace\":true" + extra + "}";
    }

    private Map<String, Object> row(long id) {
        return jdbc.queryForMap("select health_number_enc, health_number_hash, health_number_set_source, health_number_set_by_sub, health_number_shared_reason, health_card_seen_at, health_card_seen_by_sub, health_card_expiry_year, health_card_expiry_month from patients where id = ?", id);
    }

    private long probeRows(long id, String detail) {
        return jdbc.queryForObject("select count(*) from audit_events where patient_id = ? and action = 'PATIENT_SEARCHED' and detail = ?", Long.class, id, detail);
    }

    @Test
    void confirmedReplaceStoresTheNewNumberAndAuditsExactlyOneRowWithoutAnyNumber() throws Exception {
        LocalDate dob = LocalDate.of(1952, 4, 5);
        long id = newPatientWith("Zzz-Test Replace", "Repl" + letters(), dob.toString(), null);
        clinicalNumber(id, namFor(dob, false));
        long setBefore = auditCount(id, "HEALTH_NUMBER_SET");
        String sub = newStaffSub("RECEPTION");
        String nam = namFor(dob, false);
        MvcResult r = put(sub, id, body(nam, ""));
        assertEquals(200, r.getResponse().getStatus(), raw(r));
        assertFalse(raw(r).contains(nam));
        assertFalse(raw(r).contains(nam.substring(4)));
        assertFalse(raw(r).contains(crypto.blindIndex(nam)));

        Map<String, Object> row = row(id);
        assertEquals(crypto.blindIndex(nam), row.get("health_number_hash"));
        assertEquals(nam, crypto.decrypt((String) row.get("health_number_enc"), id));
        assertEquals("DESK", row.get("health_number_set_source"));
        assertEquals(sub, row.get("health_number_set_by_sub"));
        assertNotNull(row.get("health_card_seen_at"));
        assertEquals(sub, row.get("health_card_seen_by_sub"));
        assertEquals(setBefore + 1, auditCount(id, "HEALTH_NUMBER_SET"));
        String detail = jdbc.queryForObject("select detail from audit_events where patient_id = ? and action = 'HEALTH_NUMBER_SET' order by id desc limit 1", String.class, id);
        assertEquals(CONFIRMED, detail);
        String all = jdbc.queryForList("select coalesce(detail,'') || coalesce(probe_hash,'') from audit_events where patient_id = ?", String.class, id).toString();
        assertFalse(all.contains(nam));
        assertFalse(all.contains(crypto.blindIndex(nam)));
    }

    @Test
    void aNumberHeldByAnotherFileBlocksTheReplaceAndASharedReasonIsNotHonoured() throws Exception {
        LocalDate dob = LocalDate.of(1952, 5, 6);
        long x = newPatientWith("Zzz-Test Target", "Targ" + letters(), dob.toString(), null);
        String old = namFor(dob, false);
        clinicalNumber(x, old);
        long h = newPatientWith("Zzz-Test Holder", "Hold" + letters(), "1953-06-07", null);
        String held = namFor(LocalDate.of(1953, 6, 7), false);
        clinicalNumber(h, held);
        String encBefore = (String) row(x).get("health_number_enc");
        long setBefore = auditCount(x, "HEALTH_NUMBER_SET");
        String sub = newStaffSub("RECEPTION");

        MvcResult r = put(sub, x, body(held, ""));
        assertEquals(409, r.getResponse().getStatus(), raw(r));
        JsonNode j = json(r);
        assertEquals("HEALTH_NUMBER_IN_USE", j.get("error").asText());
        assertEquals(h, j.get("details").get("candidates").get(0).get("patient").get("id").asLong());
        assertEquals(encBefore, row(x).get("health_number_enc"));
        assertEquals(crypto.blindIndex(old), row(x).get("health_number_hash"));
        assertEquals(setBefore, auditCount(x, "HEALTH_NUMBER_SET"));
        assertEquals(1, probeRows(h, "by=HEALTH_NUMBER_IN_USE; results=1"));

        // a shared reason from reception is refused before anything else; from a clinician it is still not a way to replace
        assertEquals(403, put(sub, x, body(held, ",\"sharedCardReason\":\"OTHER\"")).getResponse().getStatus());
        String nurse = newStaffSub("NURSE");
        assertEquals(409, put(nurse, x, body(held, ",\"sharedCardReason\":\"OTHER\"")).getResponse().getStatus());
        assertEquals(encBefore, row(x).get("health_number_enc"));
    }

    @Test
    void confirmedReplaceAttemptsSpendTheCardBucket() throws Exception {
        LocalDate dob = LocalDate.of(1952, 6, 7);
        long x = newPatientWith("Zzz-Test Bucket", "Bkt" + letters(), dob.toString(), null);
        clinicalNumber(x, namFor(dob, false));
        long h = newPatientWith("Zzz-Test Holder", "Hld" + letters(), "1953-07-08", null);
        String held = namFor(LocalDate.of(1953, 7, 8), false);
        clinicalNumber(h, held);
        String sub = newStaffSub("RECEPTION");
        int refusedAt = -1;
        for (int i = 0; i < 130; i++) {
            MvcResult r = put(sub, x, body(held, ""));
            if (r.getResponse().getStatus() == 429) {
                refusedAt = i;
                assertNotNull(r.getResponse().getHeader("Retry-After"));
                assertEquals("RATE_LIMITED", json(r).get("error").asText());
                break;
            }
            assertEquals(409, r.getResponse().getStatus());
        }
        assertEquals(120, refusedAt);
    }

    @Test
    void theSameNumberWithConfirmReplaceBehavesAsToday() throws Exception {
        LocalDate dob = LocalDate.of(1952, 7, 8);
        long id = newPatientWith("Zzz-Test Same", "Same" + letters(), dob.toString(), null);
        String nam = namFor(dob, false);
        clinicalNumber(id, nam);
        String enc = (String) row(id).get("health_number_enc");
        long setBefore = auditCount(id, "HEALTH_NUMBER_SET");
        String sub = newStaffSub("RECEPTION");
        MvcResult r = put(sub, id, body(nam.substring(0, 4).toLowerCase() + " " + nam.substring(4), ""));
        assertEquals(200, r.getResponse().getStatus(), raw(r));
        assertEquals(enc, row(id).get("health_number_enc"));
        assertEquals(setBefore, auditCount(id, "HEALTH_NUMBER_SET"));
        assertEquals(1, probeRows(id, "by=HEALTH_NUMBER; check=same"));
    }

    @Test
    void theDeskUndoNeverClearsAConfirmedReplacement() throws Exception {
        LocalDate dob = LocalDate.of(1952, 8, 9);
        long id = newPatientWith("Zzz-Test Undo", "Undo" + letters(), dob.toString(), null);
        clinicalNumber(id, namFor(dob, false));
        String sub = newStaffSub("RECEPTION");
        String nam = namFor(dob, false);
        assertEquals(200, put(sub, id, body(nam, "")).getResponse().getStatus());
        clock.plus(Duration.ofMinutes(2));
        MvcResult d = send(staffAs(sub), "DELETE", "/api/patients/" + id + "/health-card", null);
        assertEquals(409, d.getResponse().getStatus(), raw(d));
        assertEquals(crypto.blindIndex(nam), row(id).get("health_number_hash"));
        assertNotNull(row(id).get("health_number_enc"));
        assertEquals(0, auditCount(id, "HEALTH_NUMBER_CLEARED"));
    }

    @Test
    void expiryAndStampsFollowAConfirmedReplaceAndTheSharedReasonIsCleared() throws Exception {
        LocalDate dob = LocalDate.of(1952, 9, 10);
        long id = newPatientWith("Zzz-Test Tail", "Tail" + letters(), dob.toString(), null);
        clinicalNumber(id, namFor(dob, false));
        jdbc.update("update patients set health_number_shared_reason = 'OTHER' where id = ?", id);
        String sub = newStaffSub("RECEPTION");
        MvcResult r = put(sub, id, body(namFor(dob, false), ",\"cardExpiry\":\"2029-01\""));
        assertEquals(200, r.getResponse().getStatus(), raw(r));
        assertEquals(0, json(r).get("warnings").size());
        Map<String, Object> row = row(id);
        assertEquals(2029, ((Number) row.get("health_card_expiry_year")).intValue());
        assertEquals(1, ((Number) row.get("health_card_expiry_month")).intValue());
        assertNull(row.get("health_number_shared_reason"));
        assertEquals(1, auditCount(id, "HEALTH_CARD_UPDATED"));
        assertEquals(sub, row.get("health_card_seen_by_sub"));

        long other = newPatientWith("Zzz-Test Warn", "Warn" + letters(), "1960-01-02", null);
        clinicalNumber(other, namFor(LocalDate.of(1960, 1, 2), false));
        MvcResult w = put(sub, other, body(namFor(LocalDate.of(1961, 3, 4), false), ""));
        assertEquals(200, w.getResponse().getStatus(), raw(w));
        assertEquals("CARD_BIRTH_DATE_MISMATCH", json(w).get("warnings").get(0).asText());
    }
}
