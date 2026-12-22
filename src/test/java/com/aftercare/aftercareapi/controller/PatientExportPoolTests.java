package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AccessRole;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * PRIV-A-11 acceptance 7: with a single pooled connection the export still works, because the read transaction is closed before
 * the audit transaction starts and nothing nests a REQUIRES_NEW audit inside the read.
 */
@TestPropertySource(properties = {
        "spring.datasource.hikari.maximum-pool-size=1",
        "spring.datasource.hikari.connection-timeout=2000",
        "spring.datasource.url=jdbc:h2:mem:exportpoolofone;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
        "spring.flyway.url=jdbc:h2:mem:exportpoolofone;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
        "spring.flyway.user=sa",
        "spring.flyway.password="})
class PatientExportPoolTests extends ExportTestBase {

    @Test
    void bothFormatsAndTheThirdPartyRegisterWorkWithAPoolOfOne() throws Exception {
        Seed s = seed();
        for (String format : new String[]{"FHIR", "PDF"}) {
            MvcResult r = export(asRole(AccessRole.PHYSICIAN), s.patient(), body(format, "PATIENT", true, true));
            assertEquals(200, r.getResponse().getStatus(), format);
        }
        assertEquals(2, auditCount(s.patient(), "PATIENT_EXPORTED"));
        assertEquals(2, auditCount(s.patient(), "HEALTH_NUMBER_REVEALED"));
        MvcResult third = export(asRole(AccessRole.PHYSICIAN), s.patient(), "{\"format\":\"PDF\",\"destination\":\"THIRD_PARTY\",\"register\":"
                + "{\"communicatedOn\":\"2026-10-14\",\"nature\":\"WHOLE_FILE\",\"recipientKind\":\"INSURER\",\"recipientName\":\"Zzz-Test Assureur\","
                + "\"purpose\":\"Zzz-Test demande\",\"justification\":\"Zzz-Test consentement\"}}");
        assertEquals(200, third.getResponse().getStatus());
        assertEquals(1, auditCount(s.patient(), "COMMUNICATION_RECORDED"));
        // a refusal (restricted section) also needs its own audit connection and must not hang
        assertEquals(403, export(asRole(AccessRole.RECEPTION), s.patient(), body("FHIR", "INTERNAL", false, false)).getResponse().getStatus());
    }
}
