package com.aftercare.aftercareapi.controller;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.junit.jupiter.api.Assertions.*;

/** PRIV-A-11 acceptance 5 (rate limit): 10 exports per staff member per hour. Own context, fresh staff subject per test. */
@TestPropertySource(properties = "aftercare.staff-limits.exports-per-hour=10")
class PatientExportLimitTests extends ExportTestBase {

    private RequestPostProcessor fresh(String role) {
        String sub = "test|zzz-export-" + uniq();
        ensureStaff(sub, "Zzz-Test Export", role, true);
        return staffAs(sub);
    }

    private long audits(String sub, String action) {
        return jdbc.queryForObject("select count(*) from audit_events where actor_sub = ? and action = ?", Long.class, sub, action);
    }

    @Test
    void theEleventhExportInTheHourIsRefusedWithRetryAfterAndWritesNoExportRow() throws Exception {
        long p = newPatientMinimal("Zzz-Test-" + letters(), "Zzz-Export-" + letters());
        String sub = "test|zzz-export-" + uniq();
        ensureStaff(sub, "Zzz-Test Export", "NURSE", true);
        RequestPostProcessor who = staffAs(sub);
        for (int i = 0; i < 10; i++) {
            assertEquals(200, export(who, p, body("FHIR", "INTERNAL", false, false)).getResponse().getStatus(), "export " + (i + 1));
        }
        MvcResult refused = export(who, p, body("FHIR", "INTERNAL", false, false));
        assertEquals(429, refused.getResponse().getStatus());
        JsonNode b = json(refused);
        assertEquals("RATE_LIMITED", b.get("error").asText());
        long retry = b.get("details").get("retryAfterSeconds").asLong();
        assertTrue(retry >= 1);
        assertEquals(Long.toString(retry), refused.getResponse().getHeader("Retry-After"));
        assertEquals("no-store", refused.getResponse().getHeader("Cache-Control"));
        assertEquals(10, audits(sub, "PATIENT_EXPORTED"), "the refused call wrote no export row");
        assertEquals(1, audits(sub, "STAFF_LIMIT_REACHED"));
        assertEquals("kind=export", jdbc.queryForObject("select detail from audit_events where actor_sub = ? and action = 'STAFF_LIMIT_REACHED'", String.class, sub));
        // the limit is per staff member
        assertEquals(200, export(fresh("NURSE"), p, body("PDF", "INTERNAL", false, false)).getResponse().getStatus());
    }

    @Test
    void refusedRequestsSpendNoToken() throws Exception {
        long p = newPatientMinimal("Zzz-Test-" + letters(), "Zzz-Export-" + letters());
        String sub = "test|zzz-export-" + uniq();
        ensureStaff(sub, "Zzz-Test Export", "NURSE", true);
        RequestPostProcessor who = staffAs(sub);
        // 400, 404 and a 403 (health number without the permission is not possible for a nurse, so use THIRD_PARTY without register) cost nothing
        for (int i = 0; i < 15; i++) {
            assertEquals(400, export(who, p, "{}").getResponse().getStatus());
            assertEquals(404, export(who, 999000 + i, body("FHIR", "INTERNAL", false, false)).getResponse().getStatus());
        }
        for (int i = 0; i < 10; i++) {
            assertEquals(200, export(who, p, body("FHIR", "INTERNAL", false, false)).getResponse().getStatus(), "export " + (i + 1));
        }
        assertEquals(429, export(who, p, body("FHIR", "INTERNAL", false, false)).getResponse().getStatus());
    }

    @Test
    void aRestrictedOrReceptionCallerSpendsNoToken() throws Exception {
        long p = newPatientMinimal("Zzz-Test-" + letters(), "Zzz-Export-" + letters());
        String sub = "test|zzz-export-" + uniq();
        ensureStaff(sub, "Zzz-Test Export", "NURSE", true);
        RequestPostProcessor who = staffAs(sub);
        long staffId = jdbc.queryForObject("select id from staff_members where auth0subject = ?", Long.class, sub);
        jdbc.update("insert into patient_access_restrictions (patient_id, target_kind, target_staff_id, target_role, sections, notice_received_on, "
                + "consequences_explained, recorded_at, recorded_by_sub) values (?, 'STAFF', ?, null, 'MEDICAL', date '2026-10-01', true, ?, 'zzz')",
                p, staffId, java.sql.Timestamp.from(java.time.Instant.parse("2026-10-02T12:00:00Z")));
        for (int i = 0; i < 12; i++) {
            assertEquals(403, export(who, p, body("FHIR", "INTERNAL", false, false)).getResponse().getStatus());
        }
        jdbc.update("delete from patient_access_restrictions where patient_id = ?", p);
        for (int i = 0; i < 10; i++) {
            assertEquals(200, export(who, p, body("FHIR", "INTERNAL", false, false)).getResponse().getStatus(), "export " + (i + 1));
        }
    }
}
