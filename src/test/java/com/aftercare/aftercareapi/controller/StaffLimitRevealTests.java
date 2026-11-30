package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** PRIV-A-05 acceptance 1, 2, 4 (see StaffLimitRevealDisabledTests), 5. Fake data only. */
@TestPropertySource(properties = "aftercare.staff-limits.reveals-per-hour=20")
class StaffLimitRevealTests extends IntegrationTest {

    private long patientWithNumber() throws Exception {
        long p = newPatient();
        String nam = uniqueNam();
        MvcResult r = as(staffAs(SUB_ADMIN), put("/api/patients/" + p + "/health-number")
                .contentType(MediaType.APPLICATION_JSON).content("{\"healthNumber\":\"" + nam + "\"}"));
        assertEquals(200, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        return p;
    }

    private RequestPostProcessor freshNurse() {
        String sub = "test|zzz-reveal-" + uniq();
        ensureStaff(sub, "Zzz-Test Reveal", "NURSE", true);
        return staffAs(sub);
    }

    private MvcResult reveal(RequestPostProcessor who, long p) throws Exception {
        return as(who, post("/api/patients/" + p + "/health-number/reveal").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Zzz-Test billing check\"}"));
    }

    private long count(String sub, String action) {
        return jdbc.queryForObject("select count(*) from audit_events where actor_sub = ? and action = ?", Long.class, sub, action);
    }

    @Test
    void twentyRevealsThenRefusedWithRetryAfterAndOneAuditRow() throws Exception {
        long p = patientWithNumber();
        String sub = "test|zzz-reveal-" + uniq();
        ensureStaff(sub, "Zzz-Test Reveal", "NURSE", true);
        RequestPostProcessor who = staffAs(sub);
        for (int i = 0; i < 20; i++) {
            assertEquals(200, reveal(who, p).getResponse().getStatus(), "reveal " + (i + 1));
        }
        MvcResult refused = reveal(who, p);
        assertEquals(429, refused.getResponse().getStatus());
        JsonNode body = json(refused);
        assertEquals("RATE_LIMITED", body.get("error").asText());
        assertEquals("Too many health number reveals; try again later", body.get("message").asText());
        long retry = body.get("details").get("retryAfterSeconds").asLong();
        assertTrue(retry >= 1);
        assertEquals(Long.toString(retry), refused.getResponse().getHeader("Retry-After"));
        assertFalse(refused.getResponse().getContentAsString().contains("healthNumber"));
        assertEquals(20, count(sub, "HEALTH_NUMBER_REVEALED"));
        assertEquals(1, count(sub, "STAFF_LIMIT_REACHED"));
        var row = jdbc.queryForMap("select detail, resource_type, patient_id from audit_events where actor_sub = ? and action = 'STAFF_LIMIT_REACHED'", sub);
        assertEquals("kind=reveal", row.get("DETAIL"));
        assertEquals("ENDPOINT", row.get("RESOURCE_TYPE"));
        assertNull(row.get("PATIENT_ID"));
        // a second refusal in the same hour writes no second row
        assertEquals(429, reveal(who, p).getResponse().getStatus());
        assertEquals(1, count(sub, "STAFF_LIMIT_REACHED"));
        assertEquals(20, count(sub, "HEALTH_NUMBER_REVEALED"));
    }

    @Test
    void refillGivesOneMoreRevealAfterThreeMinutes() throws Exception {
        long p = patientWithNumber();
        RequestPostProcessor who = freshNurse();
        for (int i = 0; i < 20; i++) reveal(who, p);
        assertEquals(429, reveal(who, p).getResponse().getStatus());
        clock.plus(Duration.ofMinutes(3));
        assertEquals(200, reveal(who, p).getResponse().getStatus());
    }

    @Test
    void anotherSubjectIsNotAffected() throws Exception {
        long p = patientWithNumber();
        RequestPostProcessor first = freshNurse();
        for (int i = 0; i < 21; i++) reveal(first, p);
        assertEquals(429, reveal(first, p).getResponse().getStatus());
        assertEquals(200, reveal(freshNurse(), p).getResponse().getStatus());
    }
}
