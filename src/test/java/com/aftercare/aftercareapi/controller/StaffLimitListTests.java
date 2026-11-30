package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** PRIV-A-05 list limit (3 per hour here). One endpoint per test method, a fresh staff subject each. Fake data only. */
@TestPropertySource(properties = "aftercare.staff-limits.lists-per-hour=3")
class StaffLimitListTests extends IntegrationTest {

    private String sub;

    private RequestPostProcessor fresh(String accessRole) {
        sub = "test|zzz-list-" + uniq();
        ensureStaff(sub, "Zzz-Test List", accessRole, true);
        return staffAs(sub);
    }

    private long count(String action) {
        return jdbc.queryForObject("select count(*) from audit_events where actor_sub = ? and action = ?", Long.class, sub, action);
    }

    /** Three calls pass, the fourth is a 429 with Retry-After and one STAFF_LIMIT_REACHED kind=list row. */
    private void assertFourthRefused(String accessRole, String url) throws Exception {
        RequestPostProcessor who = fresh(accessRole);
        for (int i = 0; i < 3; i++) {
            assertEquals(200, as(who, get(url)).getResponse().getStatus(), url + " call " + (i + 1));
        }
        MvcResult refused = as(who, get(url));
        assertEquals(429, refused.getResponse().getStatus(), url);
        JsonNode body = json(refused);
        assertEquals("RATE_LIMITED", body.get("error").asText());
        assertEquals("Too many list requests; try again later", body.get("message").asText());
        long retry = body.get("details").get("retryAfterSeconds").asLong();
        assertTrue(retry >= 1);
        assertEquals(Long.toString(retry), refused.getResponse().getHeader("Retry-After"));
        assertEquals(1, count("STAFF_LIMIT_REACHED"));
        assertEquals("kind=list", jdbc.queryForObject("select detail from audit_events where actor_sub = ? and action = 'STAFF_LIMIT_REACHED'", String.class, sub));
        assertEquals(429, as(who, get(url)).getResponse().getStatus());
        assertEquals(1, count("STAFF_LIMIT_REACHED"));
    }

    @Test
    void patientList() throws Exception {
        newPatient();
        assertFourthRefused("NURSE", "/api/patients");
    }

    /** Typed search (first page) is the web's debounced search box: not charged. Paging a search or a blank q is charged. */
    @Test
    void typedPatientSearchFirstPageIsNotChargedButPagingAndBlankAre() throws Exception {
        newPatient();
        RequestPostProcessor who = fresh("NURSE");
        for (int i = 0; i < 8; i++) {
            assertEquals(200, as(who, get("/api/patients?q=zzz")).getResponse().getStatus(), "typed call " + i);
        }
        assertEquals(200, as(who, get("/api/patients?q=zzz&page=1")).getResponse().getStatus());
        assertEquals(200, as(who, get("/api/patients").param("q", " ")).getResponse().getStatus());
        assertEquals(200, as(who, get("/api/patients?q=zzz&page=2")).getResponse().getStatus());
        assertEquals(429, as(who, get("/api/patients?q=zzz&page=3")).getResponse().getStatus());
        assertEquals(1, count("STAFF_LIMIT_REACHED"));
    }

    @Test
    void alerts() throws Exception {
        assertFourthRefused("NURSE", "/api/alerts");
    }

    @Test
    void checkIns() throws Exception {
        assertFourthRefused("NURSE", "/api/check-ins");
    }

    @Test
    void inbox() throws Exception {
        assertFourthRefused("NURSE", "/api/messages/inbox");
    }

    @Test
    void auditLogAllAndPerPatientShareTheBucketAndRefusedCallsAreNotLogged() throws Exception {
        long p = newPatient();
        RequestPostProcessor who = fresh("ADMIN");
        assertEquals(200, as(who, get("/api/audit")).getResponse().getStatus());
        assertEquals(200, as(who, get("/api/patients/" + p + "/audit")).getResponse().getStatus());
        assertEquals(200, as(who, get("/api/audit")).getResponse().getStatus());
        assertEquals(3, count("AUDIT_LOG_VIEWED"));
        assertEquals(429, as(who, get("/api/patients/" + p + "/audit")).getResponse().getStatus());
        assertEquals(429, as(who, get("/api/audit")).getResponse().getStatus());
        assertEquals(3, count("AUDIT_LOG_VIEWED"), "a refused audit read must not write an AUDIT_LOG_VIEWED row");
        assertEquals(1, count("STAFF_LIMIT_REACHED"));
    }

    @Test
    void pollingEndpointsAreNotCharged() throws Exception {
        RequestPostProcessor who = fresh("NURSE");
        for (int i = 0; i < 8; i++) {
            assertEquals(200, as(who, get("/api/messages/unread-count")).getResponse().getStatus());
            assertEquals(200, as(who, get("/api/appointments/arrivals")).getResponse().getStatus());
        }
        assertEquals(200, as(who, get("/api/alerts")).getResponse().getStatus());
    }

    @Test
    void anotherSubjectIsNotAffected() throws Exception {
        RequestPostProcessor first = fresh("NURSE");
        for (int i = 0; i < 4; i++) as(first, get("/api/alerts"));
        assertEquals(429, as(first, get("/api/alerts")).getResponse().getStatus());
        assertEquals(200, as(fresh("NURSE"), get("/api/alerts")).getResponse().getStatus());
    }
}
