package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.sql.Timestamp;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** PRIV-A-05 acceptance 7 and 8. Signals are seeded with JDBC for fixed days of the frozen clock (2026-10-14). Fake data only. */
class SecuritySignalControllerTests extends IntegrationTest {

    private long seed(String day, String kind, String actorSub, String actorName, long observed, Long threshold) {
        jdbc.update("insert into security_signals (signal_day, kind, actor_sub, actor_name, observed, threshold, created_at) "
                + "values (cast(? as date), ?, ?, ?, ?, ?, ?)", day, kind, actorSub, actorName, observed, threshold,
                Timestamp.from(Instant.parse("2026-10-14T05:00:00Z")));
        return jdbc.queryForObject("select id from security_signals where actor_sub = ? and kind = ?", Long.class, actorSub, kind);
    }

    private JsonNode find(JsonNode list, long id) {
        for (JsonNode n : list) if (n.get("id").asLong() == id) return n;
        return null;
    }

    private RequestPostProcessor freshAdmin() {
        String sub = "test|zzz-sig-admin-" + uniq();
        ensureStaff(sub, "Zzz-Test Sig Admin", "ADMIN", true);
        return staffAs(sub);
    }

    @Test
    void nurseAndReceptionAreForbidden() throws Exception {
        assertEquals(403, as(asRole(com.aftercare.aftercareapi.Enums.AccessRole.NURSE), get("/api/reports/security-signals")).getResponse().getStatus());
        assertEquals(403, as(asRole(com.aftercare.aftercareapi.Enums.AccessRole.RECEPTION), get("/api/reports/security-signals")).getResponse().getStatus());
        assertEquals(403, as(asRole(com.aftercare.aftercareapi.Enums.AccessRole.NURSE), post("/api/reports/security-signals/1/acknowledge")).getResponse().getStatus());
    }

    @Test
    void adminSeesTheSignalWithoutTheActorSubAndTheReadIsAudited() throws Exception {
        String actor = "test|zzz-sig-actor-" + uniq();
        long id = seed("2026-10-13", "DISTINCT_PATIENTS", actor, "Zzz-Test Actor", 120, 80L);
        RequestPostProcessor admin = freshAdmin();
        MvcResult r = as(admin, get("/api/reports/security-signals"));
        assertEquals(200, r.getResponse().getStatus());
        assertFalse(r.getResponse().getContentAsString().contains(actor), "the DTO never carries the actor subject");
        JsonNode row = find(json(r), id);
        assertNotNull(row);
        assertEquals("2026-10-13", row.get("signalDay").asText());
        assertEquals("DISTINCT_PATIENTS", row.get("kind").asText());
        assertEquals("Zzz-Test Actor", row.get("actorName").asText());
        assertEquals(120, row.get("observed").asLong());
        assertEquals(80, row.get("threshold").asLong());
        assertFalse(row.get("acknowledged").asBoolean());
        assertTrue(row.get("acknowledgedAt").isNull());
        assertTrue(row.get("acknowledgedByName").isNull());
        assertEquals(1L, jdbc.queryForObject("select count(*) from audit_events where action = 'AUDIT_LOG_VIEWED' and detail = 'signals' "
                + "and resource_type = 'AUDIT_LOG' and actor_sub = (select auth0subject from staff_members where display_name = 'Zzz-Test Sig Admin' order by id desc limit 1)", Long.class));
    }

    @Test
    void defaultWindowIsTheLast30DaysAndRangeIsCapped() throws Exception {
        String actor = "test|zzz-sig-win-" + uniq();
        long recent = seed("2026-10-01", "REVEALS", actor, "Zzz-Test Window", 11, 10L);
        long old = seed("2026-08-01", "LIMIT_REACHED", actor, "Zzz-Test Window", 1, null);
        RequestPostProcessor admin = freshAdmin();
        JsonNode def = json(as(admin, get("/api/reports/security-signals")));
        assertNotNull(find(def, recent));
        assertNull(find(def, old));
        JsonNode wide = json(as(admin, get("/api/reports/security-signals?from=2026-07-01&to=2026-10-14")));
        assertNotNull(find(wide, old));
        MvcResult tooWide = as(admin, get("/api/reports/security-signals?from=2025-01-01&to=2026-10-14"));
        assertEquals(400, tooWide.getResponse().getStatus());
        assertEquals("range must not exceed 366 days", json(tooWide).get("fieldErrors").get("to").asText());
        assertEquals(400, as(admin, get("/api/reports/security-signals?from=2026-10-14&to=2026-10-01")).getResponse().getStatus());
    }

    @Test
    void acknowledgedFilterSplitsTheList() throws Exception {
        String actor = "test|zzz-sig-ack-" + uniq();
        long open = seed("2026-10-10", "REVEALS", actor, "Zzz-Test Ack", 12, 10L);
        long done = seed("2026-10-11", "LIMIT_REACHED", actor, "Zzz-Test Ack", 1, null);
        RequestPostProcessor admin = freshAdmin();
        assertEquals(200, as(admin, post("/api/reports/security-signals/" + done + "/acknowledge")).getResponse().getStatus());
        JsonNode notAck = json(as(admin, get("/api/reports/security-signals?acknowledged=false")));
        assertNotNull(find(notAck, open));
        assertNull(find(notAck, done));
        JsonNode ack = json(as(admin, get("/api/reports/security-signals?acknowledged=true")));
        assertNull(find(ack, open));
        assertNotNull(find(ack, done));
    }

    @Test
    void acknowledgeIsIdempotentAndAuditedOnce() throws Exception {
        String actor = "test|zzz-sig-once-" + uniq();
        long id = seed("2026-10-12", "DISTINCT_PATIENTS", actor, "Zzz-Test Once", 130, 80L);
        String sub = "test|zzz-sig-admin-" + uniq();
        ensureStaff(sub, "Zzz-Test Acker", "ADMIN", true);
        RequestPostProcessor admin = staffAs(sub);
        MvcResult first = as(admin, post("/api/reports/security-signals/" + id + "/acknowledge"));
        assertEquals(200, first.getResponse().getStatus());
        JsonNode body = json(first);
        assertTrue(body.get("acknowledged").asBoolean());
        assertEquals("Zzz-Test Acker", body.get("acknowledgedByName").asText());
        assertFalse(body.get("acknowledgedAt").isNull());
        assertEquals(200, as(admin, post("/api/reports/security-signals/" + id + "/acknowledge")).getResponse().getStatus());
        assertEquals(1L, jdbc.queryForObject("select count(*) from audit_events where action = 'SECURITY_SIGNAL_ACKNOWLEDGED' and resource_id = ? "
                + "and resource_type = 'AUDIT_LOG' and patient_id is null and actor_sub = ?", Long.class, id, sub));
        // a second administrator does not overwrite the first acknowledgement
        assertEquals("Zzz-Test Acker", json(as(freshAdmin(), post("/api/reports/security-signals/" + id + "/acknowledge"))).get("acknowledgedByName").asText());
    }

    @Test
    void unknownIdIs404() throws Exception {
        MvcResult r = as(freshAdmin(), post("/api/reports/security-signals/" + (900_000_000L + new java.util.Random().nextInt(1000)) + "/acknowledge"));
        assertEquals(404, r.getResponse().getStatus());
        assertEquals("NOT_FOUND", json(r).get("error").asText());
    }
}
