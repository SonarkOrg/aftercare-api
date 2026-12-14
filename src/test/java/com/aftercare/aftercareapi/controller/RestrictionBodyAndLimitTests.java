package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AccessRole;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** PRIV-A-07: routes that carry the patient id in the body, the denial bucket, and the notifications that must keep going. Own context. */
@TestPropertySource(properties = {"aftercare.staff-limits.denials-per-hour=3"})
class RestrictionBodyAndLimitTests extends DeskTestBase {

    private long restrictedNurse(long patient, String sub, String... sections) throws Exception {
        ensureStaff(sub, "Zzz-Test " + sub, "NURSE", true);
        long id = count("select id from staff_members where auth0subject = ?", sub);
        MvcResult r = as(asRole(AccessRole.ADMIN), post("/api/patients/" + patient + "/restrictions").contentType(MediaType.APPLICATION_JSON)
                .content(om.writeValueAsString(Map.of("targetKind", "STAFF", "targetStaffId", id, "sections", List.of(sections),
                        "noticeReceivedOn", LocalDate.now(clock).toString(), "consequencesExplained", true))));
        assertEquals(201, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        return id;
    }

    @Test
    void creatingAnAppointmentOrAWalkInForARestrictedPatientIsRefused() throws Exception {
        long p = patient();
        String sub = "zzz-a07-body-" + uniq();
        restrictedNurse(p, sub, "APPOINTMENTS");
        String tomorrow = LocalDate.now(clock).plusDays(1).atTime(11, 0).toString() + ":00";
        MvcResult create = as(staffAs(sub), post("/api/appointments").contentType(MediaType.APPLICATION_JSON)
                .content("{\"patientId\":%d,\"type\":\"GENERAL_CONSULT\",\"specialty\":\"%s\",\"scheduledAt\":\"%s\",\"durationMinutes\":30}".formatted(p, ORTHO, tomorrow)));
        assertEquals(403, create.getResponse().getStatus());
        assertEquals("RESTRICTED", json(create).get("error").asText());
        MvcResult walk = as(staffAs(sub), post("/api/appointments/walk-in").contentType(MediaType.APPLICATION_JSON)
                .content("{\"patientId\":%d,\"type\":\"GENERAL_CONSULT\",\"specialty\":\"%s\"}".formatted(p, ORTHO)));
        assertEquals(403, walk.getResponse().getStatus());
        assertEquals("RESTRICTED", json(walk).get("error").asText());
        assertEquals(0, count("select count(*) from appointments where patient_id = ?", p));
        // the same nurse may still create for another patient, and another nurse for this one
        long other = patient();
        assertEquals(201, as(staffAs(sub), post("/api/appointments").contentType(MediaType.APPLICATION_JSON)
                .content("{\"patientId\":%d,\"type\":\"GENERAL_CONSULT\",\"specialty\":\"%s\",\"scheduledAt\":\"%s\",\"durationMinutes\":30}".formatted(other, ORTHO, tomorrow))).getResponse().getStatus());
        assertEquals(201, as(asRole(AccessRole.NURSE), post("/api/appointments").contentType(MediaType.APPLICATION_JSON)
                .content("{\"patientId\":%d,\"type\":\"GENERAL_CONSULT\",\"specialty\":\"%s\",\"scheduledAt\":\"%s\",\"durationMinutes\":30}".formatted(p, ORTHO, tomorrow))).getResponse().getStatus());
    }

    @Test
    void flaggingARestrictedFileAsTheOtherOfAPairIsRefused() throws Exception {
        long restricted = patient();
        long mine = patient();
        String sub = "zzz-a07-flag-" + uniq();
        restrictedNurse(restricted, sub, "DEMOGRAPHICS");
        MvcResult r = as(staffAs(sub), post("/api/patients/" + mine + "/duplicate-flags").contentType(MediaType.APPLICATION_JSON)
                .content("{\"otherPatientId\":" + restricted + "}"));
        assertEquals(403, r.getResponse().getStatus());
        assertEquals("RESTRICTED", json(r).get("error").asText());
    }

    @Test
    void refusalsSpendTheDenialBucketAndAnEmptyBucketAnswers429WithoutAnAuditRow() throws Exception {
        long p = patient();
        String sub = "zzz-a07-limit-" + uniq();
        restrictedNurse(p, sub, "ALL");
        for (int i = 0; i < 3; i++) {
            assertEquals(403, as(staffAs(sub), get("/api/patients/" + p + "/medical")).getResponse().getStatus());
        }
        assertEquals(3, count("select count(*) from audit_events where patient_id = ? and action = 'ACCESS_DENIED' and actor_sub = ?", p, sub));
        MvcResult limited = as(staffAs(sub), get("/api/patients/" + p + "/medical"));
        assertEquals(429, limited.getResponse().getStatus());
        assertEquals("RATE_LIMITED", json(limited).get("error").asText());
        assertNotNull(limited.getResponse().getHeader("Retry-After"));
        assertEquals(3, count("select count(*) from audit_events where patient_id = ? and action = 'ACCESS_DENIED' and actor_sub = ?", p, sub));
    }

    @org.springframework.beans.factory.annotation.Autowired
    com.aftercare.aftercareapi.Services.RestrictionService restrictionService;

    @Test
    void workOutsideAStaffRequestIsNeverRestricted() throws Exception {
        // jobs, the seeder and the patient links have no staff request: nothing is hidden and nothing is refused,
        // so the clinic's automated notifications to the patient keep going
        long p = patient();
        restrictedNurse(p, "zzz-a07-sys-" + uniq(), "ALL");
        for (com.aftercare.aftercareapi.Enums.RestrictedSection s : com.aftercare.aftercareapi.Enums.RestrictedSection.values()) {
            assertTrue(restrictionService.hiddenPatientIds(s).isEmpty(), s.name());
            assertDoesNotThrow(() -> restrictionService.check(p, s));
        }
        assertFalse(restrictionService.callerHasRestrictions());
    }
}
