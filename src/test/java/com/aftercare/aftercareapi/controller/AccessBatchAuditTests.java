package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Models.Dto.DeskPatientDTO;
import com.aftercare.aftercareapi.Models.Patient;
import com.aftercare.aftercareapi.Services.Actor;
import com.aftercare.aftercareapi.Services.AuditService;
import com.aftercare.aftercareapi.Services.DeskPatients;
import com.aftercare.aftercareapi.Services.PhiCrypto;
import com.aftercare.aftercareapi.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** {@code AuditService.recordAccessBatch} (phase 1B) and the card shape of {@code DeskPatients}. */
class AccessBatchAuditTests extends IntegrationTest {

    @Autowired
    AuditService audit;
    @Autowired
    PhiCrypto crypto;

    @Test
    void oneRowPerDistinctPatientInOneCall() throws Exception {
        long p1 = newPatient();
        long p2 = newPatient();
        Actor actor = new Actor("test|batch-" + uniqueSuffix(), "Batch Tester");
        audit.recordAccessBatch(actor, AuditAction.PATIENT_SEARCHED, AuditResource.PATIENT, List.of(p1, p2, p1), "by=NAME; results=2", null);
        for (long p : new long[]{p1, p2}) {
            List<Map<String, Object>> rows = jdbc.queryForList("select action, resource_type, resource_id, detail, probe_hash, actor_role from audit_events where patient_id = ? and actor_sub = ?", p, actor.sub());
            assertEquals(1, rows.size());
            assertEquals("PATIENT_SEARCHED", rows.get(0).get("action"));
            assertEquals("PATIENT", rows.get(0).get("resource_type"));
            assertEquals("by=NAME; results=2", rows.get(0).get("detail"));
            assertNull(rows.get(0).get("probe_hash"));
            assertNull(rows.get(0).get("actor_role"), "no authentication for this actor, so no role snapshot");
        }
    }

    @Test
    void anEmptyResultWritesOneRowWithTheProbeHashAndNoPatient() {
        Actor actor = new Actor("test|probe-" + uniqueSuffix(), "Probe Tester");
        String probe = crypto.keyedHash("aftercare/audit-probe/v1", "ZZZZ00000000");
        audit.recordAccessBatch(actor, AuditAction.PATIENT_SEARCHED, AuditResource.PATIENT, List.of(), "by=HEALTH_NUMBER; results=0", probe);
        List<Map<String, Object>> rows = jdbc.queryForList("select patient_id, probe_hash, detail from audit_events where actor_sub = ?", actor.sub());
        assertEquals(1, rows.size());
        assertNull(rows.get(0).get("patient_id"));
        assertEquals(probe, rows.get(0).get("probe_hash"));
        assertFalse(rows.get(0).get("detail").toString().contains("ZZZZ"));
    }

    @Test
    void deskPatientsCardShape() {
        LocalDate today = LocalDate.of(2026, 11, 26);
        Patient none = Patient.builder().id(1L).firstName("Zzz-Test").lastName("Card").build();
        DeskPatientDTO d = DeskPatients.toDto(none, today);
        assertFalse(d.card().onFile());
        assertEquals("NONE", d.card().status().name());
        assertNull(d.card().expiry());
        assertFalse(d.possibleDuplicate());

        Patient withCard = Patient.builder().id(2L).firstName("Zzz-Test").lastName("Card").healthNumberEnc("v1:x")
                .healthNumberMasked("•••• •••• •12")
                .healthCardExpiryYear(2026).healthCardExpiryMonth(10).healthCardExpirySource("STAFF").build();
        DeskPatientDTO e = DeskPatients.toDto(withCard, today, true);
        assertTrue(e.card().onFile());
        assertEquals("2026-10", e.card().expiry());
        assertEquals("EXPIRED", e.card().status().name());
        assertEquals("STAFF", e.card().expirySource());
        assertTrue(e.possibleDuplicate());
        assertFalse(e.toString().contains("•"), "the mask never reaches a desk DTO");
    }
}
