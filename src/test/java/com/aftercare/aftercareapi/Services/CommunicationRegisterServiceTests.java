package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.CommunicationNature;
import com.aftercare.aftercareapi.Enums.CommunicationSource;
import com.aftercare.aftercareapi.Enums.RecipientKind;
import com.aftercare.aftercareapi.Models.CommunicationRegisterEntry;
import com.aftercare.aftercareapi.Repositories.CommunicationRegisterRepository;
import com.aftercare.aftercareapi.support.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CommunicationRegisterServiceTests extends IntegrationTest {

    private static final long P = 990_101L;
    private static final Actor ACTOR = new Actor("zzz|register-actor", "Zzz-Test Actor");

    @Autowired
    CommunicationRegisterService service;
    @Autowired
    CommunicationRegisterRepository repo;
    @Autowired
    PlatformTransactionManager tm;

    @AfterEach
    void cleanup() {
        jdbc.update("delete from communication_register where patient_id = ?", P);
        jdbc.update("delete from audit_events where actor_sub = ?", ACTOR.sub());
    }

    private CommunicationRegisterEntry record() {
        return service.record(ACTOR, P, LocalDate.parse("2026-10-01"), CommunicationNature.WHOLE_FILE, null, RecipientKind.INSURER,
                "Zzz-Test Assureur secret", "Zzz purpose secret", "Zzz basis secret", CommunicationSource.MANUAL, null);
    }

    @Test
    void recordOutsideATransactionThrows() {
        assertThrows(IllegalTransactionStateException.class, this::record);
        assertEquals(0, jdbc.queryForObject("select count(*) from communication_register where patient_id = ?", Integer.class, P));
    }

    @Test
    void recordInsideATransactionSavesTheRowAndOneAuditRowWithoutPhi() {
        CommunicationRegisterEntry e = new TransactionTemplate(tm).execute(s -> record());
        assertNotNull(e.getId());
        Map<String, Object> row = jdbc.queryForMap("select source, recorded_by_sub, recorded_by_name, recipient_name from communication_register where id = ?", e.getId());
        assertEquals("MANUAL", row.get("SOURCE"));
        assertEquals(ACTOR.sub(), row.get("RECORDED_BY_SUB"));
        assertEquals(ACTOR.name(), row.get("RECORDED_BY_NAME"));
        List<Map<String, Object>> audit = jdbc.queryForList("select action, resource_type, patient_id, resource_id, detail from audit_events where actor_sub = ?", ACTOR.sub());
        assertEquals(1, audit.size());
        assertEquals("COMMUNICATION_RECORDED", audit.get(0).get("ACTION"));
        assertEquals("COMMUNICATION", audit.get(0).get("RESOURCE_TYPE"));
        assertEquals(P, ((Number) audit.get(0).get("PATIENT_ID")).longValue());
        assertEquals(e.getId(), ((Number) audit.get(0).get("RESOURCE_ID")).longValue());
        String detail = (String) audit.get(0).get("DETAIL");
        assertEquals("nature=WHOLE_FILE; recipient=INSURER", detail);
        assertFalse(detail.contains("secret"));
    }

    @Test
    void aRollbackLeavesNeitherTheRowNorTheAuditRow() {
        new TransactionTemplate(tm).executeWithoutResult(s -> {
            record();
            s.setRollbackOnly();
        });
        assertEquals(0, jdbc.queryForObject("select count(*) from communication_register where patient_id = ?", Integer.class, P));
        assertEquals(0, jdbc.queryForObject("select count(*) from audit_events where actor_sub = ?", Integer.class, ACTOR.sub()));
    }

    private com.aftercare.aftercareapi.Services.CommunicationRequestValidator.Valid valid(Long correctsId) {
        return CommunicationRequestValidator.validate(new com.aftercare.aftercareapi.Models.Dto.CommunicationRequest("2026-10-01", "DOCUMENT", null,
                "LAWYER", "Zzz-Test Avocat", "Zzz purpose", "Zzz basis", correctsId), LocalDate.parse("2026-10-14"));
    }

    @Test
    void recordManualForAnUnknownPatientIs404() {
        assertThrows(com.aftercare.aftercareapi.Exceptions.Patients.PatientNotFoundException.class,
                () -> service.recordManual(ACTOR, 999_999_999L, valid(null)));
    }

    @Test
    void correctsIdOfAnotherPatientIsAFieldError() throws Exception {
        long p1 = newPatientMinimal("Zzz-Test", "Cor-Un");
        long p2 = newPatientMinimal("Zzz-Test", "Cor-Deux");
        var other = service.recordManual(ACTOR, p2, valid(null));
        var ex = assertThrows(com.aftercare.aftercareapi.Exceptions.ApiException.class, () -> service.recordManual(ACTOR, p1, valid(other.getId())));
        assertEquals(java.util.Set.of("correctsId"), ex.getFieldErrors().keySet());
        assertEquals(0, jdbc.queryForObject("select count(*) from communication_register where patient_id = ?", Integer.class, p1));
        jdbc.update("delete from communication_register where patient_id in (?, ?)", p1, p2);
    }

    @Test
    void aCorrectionIsANewRowAndTheOriginalIsUnchanged() throws Exception {
        long p = newPatientMinimal("Zzz-Test", "Cor-Trois");
        var first = service.recordManual(ACTOR, p, valid(null));
        var second = service.recordManual(ACTOR, p, valid(first.getId()));
        assertNotEquals(first.getId(), second.getId());
        assertEquals(first.getId(), second.getCorrectsId());
        assertNull(jdbc.queryForObject("select corrects_id from communication_register where id = ?", Long.class, first.getId()));
        assertEquals("MANUAL", jdbc.queryForObject("select source from communication_register where id = ?", String.class, second.getId()));
        jdbc.update("delete from communication_register where patient_id = ?", p);
    }
}
