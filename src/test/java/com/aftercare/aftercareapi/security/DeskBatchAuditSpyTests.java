package com.aftercare.aftercareapi.security;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Services.AuditService;
import com.aftercare.aftercareapi.support.DeskTestData;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.*;

/** PRIV-A-40 acceptance 5: a search that returns 3 patients is audited by ONE batch call that writes 3 rows, never one call per row. */
class DeskBatchAuditSpyTests extends DeskTestData {

    @MockitoSpyBean
    AuditService audit;

    @Test
    void aThreePatientSearchIsOneBatchCallAndThreeRows() throws Exception {
        String last = "Batch" + letters();
        long[] ids = {
                newPatientWith("Zzz-Test Ann", last, "1960-01-01", null),
                newPatientWith("Zzz-Test Bea", last, "1961-02-02", null),
                newPatientWith("Zzz-Test Cyd", last, "1962-03-03", null)};
        Mockito.clearInvocations(audit);
        MvcResult r = send(asRole(AccessRole.RECEPTION), "POST", "/api/patients/search", "{\"query\":\"" + last + "\"}");
        assertEquals(200, r.getResponse().getStatus(), raw(r));
        Mockito.verify(audit, Mockito.times(1)).recordAccessBatch(Mockito.any(), Mockito.eq(AuditAction.PATIENT_SEARCHED), Mockito.any(),
                Mockito.argThat(c -> c != null && c.size() == 3), Mockito.any(), Mockito.any());
        Mockito.verify(audit, Mockito.never()).recordAccess(Mockito.any(), Mockito.eq(AuditAction.PATIENT_SEARCHED), Mockito.any(), Mockito.any(),
                Mockito.any(), Mockito.any());
        for (long id : ids) {
            assertEquals(1, auditCount(id, "PATIENT_SEARCHED"), "one row per patient " + id);
        }
    }
}
