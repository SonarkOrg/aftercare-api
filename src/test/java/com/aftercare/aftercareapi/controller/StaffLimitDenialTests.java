package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** PRIV-A-05 acceptance 3: 30 FORBIDDEN per hour, then 429 without ACCESS_DENIED rows. Fake data only. */
@TestPropertySource(properties = "aftercare.staff-limits.denials-per-hour=30")
class StaffLimitDenialTests extends IntegrationTest {

    private String sub;

    private RequestPostProcessor freshReception() {
        sub = "test|zzz-denial-" + uniq();
        ensureStaff(sub, "Zzz-Test Denial", "RECEPTION", true);
        return staffAs(sub);
    }

    private long count(String action) {
        return jdbc.queryForObject("select count(*) from audit_events where actor_sub = ? and action = ?", Long.class, sub, action);
    }

    private MvcResult medical(RequestPostProcessor who, int id) throws Exception {
        return as(who, get("/api/patients/" + id + "/medical"));
    }

    @Test
    void thirtyForbiddenThenTooManyWithoutAccessDeniedRows() throws Exception {
        RequestPostProcessor who = freshReception();
        for (int n = 1; n <= 30; n++) {
            MvcResult r = medical(who, n);
            assertEquals(403, r.getResponse().getStatus(), "call " + n);
            assertEquals("FORBIDDEN", json(r).get("error").asText());
        }
        for (int n = 31; n <= 40; n++) {
            MvcResult r = medical(who, n);
            assertEquals(429, r.getResponse().getStatus(), "call " + n);
            JsonNode body = json(r);
            assertEquals("RATE_LIMITED", body.get("error").asText());
            long retry = body.get("details").get("retryAfterSeconds").asLong();
            assertTrue(retry >= 1);
            assertEquals(Long.toString(retry), r.getResponse().getHeader("Retry-After"));
            assertEquals("no-store", r.getResponse().getHeader("Cache-Control"));
        }
        assertEquals(30, count("ACCESS_DENIED"));
        assertEquals(1, count("STAFF_LIMIT_REACHED"));
        var row = jdbc.queryForMap("select detail, resource_type, patient_id from audit_events where actor_sub = ? and action = 'STAFF_LIMIT_REACHED'", sub);
        assertEquals("kind=denial", row.get("DETAIL"));
        assertEquals("ENDPOINT", row.get("RESOURCE_TYPE"));
        assertNull(row.get("PATIENT_ID"));
    }

    @Test
    void anotherSubjectStillGetsA403() throws Exception {
        RequestPostProcessor first = freshReception();
        for (int n = 1; n <= 35; n++) medical(first, n);
        assertEquals(429, medical(first, 99).getResponse().getStatus());
        assertEquals(403, medical(freshReception(), 99).getResponse().getStatus());
    }

    @Test
    void refilledBucketAuditsTheNextRefusalOncePerHour() throws Exception {
        RequestPostProcessor who = freshReception();
        for (int n = 1; n <= 31; n++) medical(who, n);
        assertEquals(1, count("STAFF_LIMIT_REACHED"));
        clock.plus(Duration.ofHours(1));
        for (int n = 101; n <= 131; n++) medical(who, n);
        assertEquals(2, count("STAFF_LIMIT_REACHED"));
        assertEquals(60, count("ACCESS_DENIED"));
    }

    @Test
    void notStaffLoginsAreNeitherLimitedNorCounted() throws Exception {
        String unlinked = "test|zzz-unlinked-" + uniq();
        for (int n = 1; n <= 40; n++) {
            MvcResult r = as(staffAs(unlinked), get("/api/patients/" + n + "/medical"));
            assertEquals(403, r.getResponse().getStatus(), "call " + n);
            assertEquals("NOT_STAFF", json(r).get("error").asText());
        }
        assertEquals(0L, jdbc.queryForObject("select count(*) from audit_events where actor_sub = ? and action = 'STAFF_LIMIT_REACHED'", Long.class, unlinked));
    }
}
