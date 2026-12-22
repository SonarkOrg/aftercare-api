package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.Services.DocumentStorage;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** PRIV-A-11: 409 EXPORT_TOO_LARGE is decided from the row sizes, before any document bytes are read. */
@TestPropertySource(properties = "aftercare.export.max-document-bytes=10")
class PatientExportSizeTests extends ExportTestBase {

    @MockitoSpyBean
    DocumentStorage storage;

    @Test
    void documentsOverTheLimitAreRefusedWithoutReadingThemAndWithoutAnExportRow() throws Exception {
        Seed s = seed();
        long size = jdbc.queryForObject("select sum(size_bytes) from patient_documents where patient_id = ? and deleted_at is null", Long.class, s.patient());
        assertTrue(size > 10, "the fixture document is bigger than the test limit (10): " + size);
        clearInvocations(storage);
        for (String format : new String[]{"FHIR", "PDF"}) {
            MvcResult r = export(asRole(AccessRole.NURSE), s.patient(), body(format, "INTERNAL", true, false));
            assertEquals(409, r.getResponse().getStatus(), format);
            assertEquals("EXPORT_TOO_LARGE", json(r).get("error").asText());
            assertEquals(10, json(r).get("details").get("maxDocumentBytes").asLong());
            assertEquals(size, json(r).get("details").get("documentBytes").asLong());
        }
        verify(storage, never()).load(anyString());
        assertEquals(0, auditCount(s.patient(), "PATIENT_EXPORTED"));
        // without the documents the same file exports fine, and still does not read them
        assertEquals(200, export(asRole(AccessRole.NURSE), s.patient(), body("FHIR", "INTERNAL", false, false)).getResponse().getStatus());
        verify(storage, never()).load(anyString());
        assertEquals(1, auditCount(s.patient(), "PATIENT_EXPORTED"));
    }
}
