package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Services.PhiCrypto;
import com.aftercare.aftercareapi.support.DeskTestData;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;

/** A failure after the insert of a quick create rolls the patient back (own context: PhiCrypto is a spy). */
class QuickPatientRollbackTests extends DeskTestData {

    @MockitoSpyBean
    PhiCrypto crypto;

    @Test
    void aFailureWhileEncryptingTheNumberLeavesNoPatientAndNoAuditRow() throws Exception {
        String last = "Rollback" + letters();
        String sub = newStaffSub("RECEPTION");
        doThrow(new IllegalStateException("Encryption failed")).when(crypto).encrypt(anyString(), anyLong());
        String body = "{\"firstName\":\"Zzz-Test Roll\",\"lastName\":\"" + last + "\",\"dateOfBirth\":\"1949-10-11\",\"healthNumber\":\""
                + namFor(LocalDate.of(1949, 10, 11), false) + "\"}";
        try {
            MvcResult r = send(staffAs(sub), "POST", "/api/patients/quick", body);
            assertTrue(r.getResponse().getStatus() >= 500, "status " + r.getResponse().getStatus());
        } catch (jakarta.servlet.ServletException unhandled) {
            // the exception reached the container: the transaction was rolled back all the same
        }
        assertEquals(0, jdbc.queryForObject("select count(*) from patients where last_name = ?", Integer.class, last));
        assertEquals(0, jdbc.queryForObject("select count(*) from audit_events where actor_sub = ?", Integer.class, sub));
    }
}
