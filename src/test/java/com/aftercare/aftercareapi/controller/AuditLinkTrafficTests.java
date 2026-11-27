package com.aftercare.aftercareapi.controller;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.aftercare.aftercareapi.Services.AccessLinkService;
import com.aftercare.aftercareapi.Services.PhiCrypto;
import com.aftercare.aftercareapi.Services.jobs.LinkFailureAuditJob;
import com.aftercare.aftercareapi.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** PRIV-A-02: patient-link traffic (actor patient:link:{id}, throttled) and the hourly failed-lookup flush. */
@TestPropertySource(properties = {"aftercare.rate-limit.enabled=true"})
class AuditLinkTrafficTests extends IntegrationTest {

    @Autowired
    LinkFailureAuditJob job;
    @Autowired
    PhiCrypto crypto;

    private ListAppender<ILoggingEvent> logs;
    private Logger root;

    @BeforeEach
    void captureLogs() {
        root = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        logs = new ListAppender<>();
        logs.start();
        root.addAppender(logs);
    }

    @AfterEach
    void stopCapture() {
        root.detachAppender(logs);
    }

    private static RequestPostProcessor from(String ip) {
        return req -> {
            req.setRemoteAddr(ip);
            return req;
        };
    }

    private long linkId(String code) {
        return jdbc.queryForObject("select id from patient_access_links where code_hash = ?", Long.class, AccessLinkService.hash(code));
    }

    private void assertNoCodeAnywhere(String code) {
        String hash = AccessLinkService.hash(code);
        for (Map<String, Object> row : jdbc.queryForList("select * from audit_events")) {
            for (Object v : row.values()) {
                if (v != null) {
                    String s = v.toString();
                    assertFalse(s.contains(code) || s.contains(hash), "a column holds the code or its hash");
                }
            }
        }
        for (ILoggingEvent e : logs.list) {
            assertFalse(e.getFormattedMessage().contains(code), "a log line holds the code");
        }
    }

    @Test
    void openingALinkWritesOneThrottledRowForThePatientLinkActorAndNeverTheCode() throws Exception {
        long p = newPatient();
        String code = newFollowUp(p, "VISCERAL_SURGERY", "2026-10-13", null).get("accessCode").asText();
        long id = linkId(code);
        for (int i = 0; i < 10; i++) {
            assertEquals(200, mockMvc.perform(get("/api/public/q/" + code).with(from("198.51.100.31"))).andReturn().getResponse().getStatus());
        }
        assertEquals(1L, jdbc.queryForObject("select count(*) from audit_events where action = 'LINK_OPENED' and actor_sub = ?",
                Long.class, "patient:link:" + id));
        Map<String, Object> row = jdbc.queryForMap("select patient_id, resource_type, resource_id, actor_name, actor_role from audit_events "
                + "where action = 'LINK_OPENED' and actor_sub = ?", "patient:link:" + id);
        assertEquals(p, ((Number) row.get("patient_id")).longValue());
        assertEquals("ACCESS_LINK", row.get("resource_type"));
        assertEquals(id, ((Number) row.get("resource_id")).longValue());
        assertEquals("Patient", row.get("actor_name"));
        assertNull(row.get("actor_role"));
        // five minutes later the next open is logged again
        clock.plus(Duration.ofMinutes(6));
        mockMvc.perform(get("/api/public/q/" + code).with(from("198.51.100.31")));
        assertEquals(2L, jdbc.queryForObject("select count(*) from audit_events where action = 'LINK_OPENED' and actor_sub = ?",
                Long.class, "patient:link:" + id));
        assertNoCodeAnywhere(code);
    }

    @Test
    void submitAndThreadReadsAreAudited() throws Exception {
        long p = newPatient();
        String code = newFollowUp(p, "VISCERAL_SURGERY", "2026-10-13", null).get("accessCode").asText();
        long id = linkId(code);
        assertEquals(200, mockMvc.perform(get("/api/public/q/" + code + "/messages").with(from("198.51.100.32"))).andReturn().getResponse().getStatus());
        assertEquals(200, mockMvc.perform(get("/api/public/q/" + code + "/messages?before=9223372036854775807").with(from("198.51.100.32")))
                .andReturn().getResponse().getStatus());
        assertEquals(1L, jdbc.queryForObject("select count(*) from audit_events where action = 'LINK_THREAD_VIEWED' and actor_sub = ? "
                + "and resource_type = 'MESSAGE' and patient_id = ?", Long.class, "patient:link:" + id, p), "throttled like the open");
        assertEquals(201, mockMvc.perform(post("/api/public/q/" + code).contentType(MediaType.APPLICATION_JSON)
                .content(checkInBody(2, 36.8, false)).with(from("198.51.100.32"))).andReturn().getResponse().getStatus());
        assertEquals(1L, jdbc.queryForObject("select count(*) from audit_events where action = 'LINK_SUBMITTED' and actor_sub = ? "
                + "and detail = 'kind=follow-up'", Long.class, "patient:link:" + id));
        // a refused second submission is not a submission
        mockMvc.perform(post("/api/public/q/" + code).contentType(MediaType.APPLICATION_JSON)
                .content(checkInBody(2, 36.8, false)).with(from("198.51.100.32")));
        assertEquals(1L, jdbc.queryForObject("select count(*) from audit_events where action = 'LINK_SUBMITTED' and actor_sub = ?",
                Long.class, "patient:link:" + id));
        assertNoCodeAnywhere(code);
    }

    @Test
    void failedLookupsAreFlushedAsOneRowPerClientKeyWithACountAndNoCode() throws Exception {
        jdbc.update("delete from audit_events where action = 'LINK_LOOKUP_FAILED'");
        job.flush(); // empty the counter of the other tests of this context
        jdbc.update("delete from audit_events where action = 'LINK_LOOKUP_FAILED'");
        String ip = "198.51.100.77";
        List<String> codes = new java.util.ArrayList<>();
        int notFound = 0;
        for (int i = 0; i < 12; i++) {
            String c = AccessLinkService.generateCode();
            codes.add(c);
            if (mockMvc.perform(get("/api/public/q/" + c).with(from(ip))).andReturn().getResponse().getStatus() == 404) {
                notFound++;
            }
        }
        // the per-IP failure bucket (10) answers 429 from the 11th request on: only real lookups are counted
        assertEquals(10, notFound);
        assertEquals(1, job.flush());
        List<Map<String, Object>> rows = jdbc.queryForList("select * from audit_events where action = 'LINK_LOOKUP_FAILED'");
        assertEquals(1, rows.size());
        Map<String, Object> row = rows.get(0);
        assertNull(row.get("patient_id"));
        assertEquals("ACCESS_LINK", row.get("resource_type"));
        assertEquals("ip=" + crypto.keyedHash("aftercare/audit-ip/v1", ip).substring(0, 16) + "; count=10", row.get("detail"));
        for (Object v : row.values()) {
            if (v != null) {
                assertFalse(v.toString().contains(ip), "the address itself is never written");
                for (String c : codes) {
                    assertFalse(v.toString().contains(c));
                }
            }
        }
        // drained: a second flush writes nothing
        assertEquals(0, job.flush());
        assertEquals(1L, jdbc.queryForObject("select count(*) from audit_events where action = 'LINK_LOOKUP_FAILED'", Long.class));
        for (String c : codes) {
            for (ILoggingEvent e : logs.list) {
                assertFalse(e.getFormattedMessage().contains(c));
            }
        }
    }
}
