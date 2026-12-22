package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.fasterxml.jackson.databind.JsonNode;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** PRIV-A-11 acceptance 1, 3, 4, 5 (no limit), 6 and the register path. Fake "Zzz-Test" data only. */
class PatientExportTests extends ExportTestBase {

    @Test
    void fhirBundleHasOneEntryPerLiveRowAndLeavesOutDeletedOnes() throws Exception {
        Seed s = seed();
        MvcResult r = export(asRole(AccessRole.NURSE), s.patient(), body("FHIR", "INTERNAL", false, false));
        assertEquals(200, r.getResponse().getStatus(), raw(r));
        JsonNode b = om.readTree(raw(r));
        assertEquals("Bundle", b.get("resourceType").asText());
        assertEquals("collection", b.get("type").asText());
        Map<String, List<JsonNode>> t = byType(b);
        assertEquals(1, t.get("Patient").size());
        assertEquals(1, t.get("AllergyIntolerance").size(), "the soft-deleted allergy is absent");
        assertEquals(1, t.get("MedicationStatement").size());
        assertEquals(1, t.get("Procedure").size());
        assertEquals(1, t.get("Condition").size());
        assertEquals(1, t.get("EpisodeOfCare").size());
        assertEquals(2, t.get("QuestionnaireResponse").size(), "one check-in and one intake");
        assertEquals(2, t.get("Communication").size());
        assertEquals(1, t.get("CareTeam").size());
        assertEquals(2, t.get("DocumentReference").size(), "one live note and one live document");
        assertTrue(t.get("Appointment").size() >= 1);
        assertFalse(t.get("Flag").isEmpty(), "the 38.4 check-in raised an alert");
        assertEquals("Zzz-Test Luc", t.get("Patient").get(0).get("contact").get(0).get("name").get("text").asText());
        String all = b.toString();
        assertFalse(all.contains(s.deletedNote()));
        assertFalse(all.contains(s.deletedAllergy()));
        assertFalse(all.contains(s.deletedDocTitle()));
        assertTrue(all.contains("zzz-doc-vivant"));
        // every reference resolves to an entry fullUrl
        Set<String> urls = new HashSet<>();
        b.get("entry").forEach(e -> urls.add(e.get("fullUrl").asText()));
        List<String> refs = new ArrayList<>();
        collect(b, refs);
        assertFalse(refs.isEmpty());
        refs.forEach(ref -> assertTrue(urls.contains(ref), ref));
        // documents are listed, bytes only when asked
        JsonNode doc = t.get("DocumentReference").stream().filter(d -> d.get("content").get(0).get("attachment").has("title")).findFirst().orElseThrow();
        assertFalse(doc.get("content").get(0).get("attachment").has("data"));
    }

    @Test
    void theBundleOfARealFileValidatesAgainstTheOfficialR4Schema() throws Exception {
        Seed s = seed();
        com.aftercare.aftercareapi.export.FhirBundleSchemaTests.load();
        JsonNode b = om.readTree(raw(export(asRole(AccessRole.PHYSICIAN), s.patient(), body("FHIR", "PATIENT", true, true))));
        assertEquals(java.util.List.of(), com.aftercare.aftercareapi.export.FhirBundleSchemaTests.validate(b));
    }

    private static void collect(JsonNode n, List<String> out) {
        if (n.isObject()) {
            n.fields().forEachRemaining(f -> {
                if (f.getKey().equals("reference") && f.getValue().isTextual()) out.add(f.getValue().asText());
                else collect(f.getValue(), out);
            });
        } else if (n.isArray()) {
            n.forEach(x -> collect(x, out));
        }
    }

    @Test
    void includeDocumentsAddsTheBytesAsBase64() throws Exception {
        Seed s = seed();
        JsonNode b = om.readTree(raw(export(asRole(AccessRole.NURSE), s.patient(), body("FHIR", "INTERNAL", true, false))));
        JsonNode att = byType(b).get("DocumentReference").stream().map(d -> d.get("content").get(0).get("attachment"))
                .filter(a -> a.has("title")).findFirst().orElseThrow();
        assertEquals(new String(Base64.getDecoder().decode(att.get("data").asText()), java.nio.charset.StandardCharsets.ISO_8859_1), PDF);
    }

    @Test
    void rawJsonNeverHoldsLinkCodesHashesMasksTheNamOrAMessageAuthor() throws Exception {
        Seed s = seed();
        String hash = jdbc.queryForObject("select health_number_hash from patients where id = ?", String.class, s.patient());
        String raw = raw(export(asRole(AccessRole.NURSE), s.patient(), body("FHIR", "PATIENT", true, false)));
        assertFalse(raw.contains(s.linkCode()), "link code");
        assertFalse(raw.contains(s.nam()), "NAM");
        assertFalse(raw.contains(s.nam().substring(0, 4)), "no NAM fragment (a mask)");
        assertFalse(raw.contains(hash), "blind index");
        assertFalse(raw.contains(s.authorName()), "staff author of a message");
        for (String banned : new String[]{"codeHash", "code_hash", "code_enc", "health_number_hash", "probe_hash", "health_number_masked", "healthNumberMasked"}) {
            assertFalse(raw.contains(banned), banned);
        }
        JsonNode comms = om.readTree(raw);
        for (JsonNode c : byType(comms).get("Communication")) {
            String sender = c.get("sender").toString();
            assertTrue(sender.contains("Équipe de soins") || sender.contains("urn:uuid:"), sender);
        }
    }

    @Test
    void healthNumberIsIncludedOnceWithBothAuditRowsAndNeverOtherwise() throws Exception {
        Seed s = seed();
        long before = auditCount(s.patient(), "PATIENT_EXPORTED");
        String raw = raw(export(asRole(AccessRole.PHYSICIAN), s.patient(), body("FHIR", "PATIENT", false, true)));
        assertEquals(1, raw.split(s.nam(), -1).length - 1, "the NAM appears exactly once");
        JsonNode id = byType(om.readTree(raw)).get("Patient").get(0).get("identifier").get(0);
        assertEquals("JHN", id.get("type").get("coding").get(0).get("code").asText());
        assertEquals("https://fhir.infoway-inforoute.ca/NamingSystem/ca-qc-patient-healthcare-id", id.get("system").asText());
        assertEquals("RAMQ", id.get("assigner").get("display").asText());
        assertEquals(before + 1, auditCount(s.patient(), "PATIENT_EXPORTED"));
        assertEquals(1, auditCount(s.patient(), "HEALTH_NUMBER_REVEALED"));
        assertEquals("format=FHIR; destination=PATIENT; documents=false; nam=true", jdbc.queryForObject(
                "select detail from audit_events where patient_id = ? and action = 'PATIENT_EXPORTED' order by id desc limit 1", String.class, s.patient()));
        assertEquals("reason: export", jdbc.queryForObject(
                "select detail from audit_events where patient_id = ? and action = 'HEALTH_NUMBER_REVEALED'", String.class, s.patient()));
        // the audit rows are attributed to the physician
        assertEquals(SUB_PHYSICIAN, jdbc.queryForObject("select actor_sub from audit_events where patient_id = ? and action = 'HEALTH_NUMBER_REVEALED'", String.class, s.patient()));
    }

    @Test
    void askingForTheNamOfAFileWithoutOneGivesNoIdentifierAndNoRevealRow() throws Exception {
        long p = newPatientMinimal("Zzz-Test-" + letters(), "Zzz-Export-" + letters());
        MvcResult r = export(asRole(AccessRole.NURSE), p, body("FHIR", "INTERNAL", false, true));
        assertEquals(200, r.getResponse().getStatus(), raw(r));
        assertNull(byType(om.readTree(raw(r))).get("Patient").get(0).get("identifier"));
        assertEquals(0, auditCount(p, "HEALTH_NUMBER_REVEALED"));
        assertEquals("format=FHIR; destination=INTERNAL; documents=false; nam=false", jdbc.queryForObject(
                "select detail from audit_events where patient_id = ? and action = 'PATIENT_EXPORTED'", String.class, p));
    }

    @Test
    void pdfStartsWithTheMagicHasTheNameSectionsAndFrenchGlyphs() throws Exception {
        Seed s = seed();
        MvcResult r = export(asRole(AccessRole.NURSE), s.patient(), body("PDF", "PATIENT", false, false));
        assertEquals(200, r.getResponse().getStatus());
        byte[] pdf = r.getResponse().getContentAsByteArray();
        assertEquals("%PDF-", new String(pdf, 0, 5, java.nio.charset.StandardCharsets.ISO_8859_1));
        assertEquals("application/pdf", r.getResponse().getContentType());
        String t;
        try (PDDocument d = Loader.loadPDF(pdf)) {
            t = new PDFTextStripper().getText(d);
        }
        assertTrue(t.contains(s.lastName()) && t.contains(s.firstName()), t);
        assertTrue(t.contains("Allergies"));
        assertTrue(t.contains("« œdème »"), t);
        assertFalse(t.contains("\u25A1") || t.contains("\uFFFD"), "no replacement glyph");
        assertFalse(t.contains(s.nam()));
        assertEquals("format=PDF; destination=PATIENT; documents=false; nam=false", jdbc.queryForObject(
                "select detail from audit_events where patient_id = ? and action = 'PATIENT_EXPORTED'", String.class, s.patient()));
    }

    @Test
    void thePdfOfARealFileReadsAsWordsNotCodes() throws Exception {
        Seed s = seed();
        byte[] pdf = export(asRole(AccessRole.NURSE), s.patient(), body("PDF", "PATIENT", false, false)).getResponse().getContentAsByteArray();
        String t;
        try (PDDocument d = Loader.loadPDF(pdf)) {
            t = new PDFTextStripper().getText(d);
        }
        assertTrue(t.contains("intensité de votre douleur") || t.contains("how bad is your pain"), "question text of the answered definition\n" + t);
        assertFalse(java.util.regex.Pattern.compile("[A-Z]{2,}_[A-Z_]+").matcher(t).find(), t);
        assertFalse(java.util.regex.Pattern.compile("(?<![\\p{L}\\p{N}])(true|false|null)(?![\\p{L}\\p{N}])").matcher(t).find(), t);
        assertFalse(t.contains("PAIN") || t.contains("TEMPERATURE"), t);
    }

    @Test
    void responseHeadersAreDownloadOnlyAndNothingIsWrittenButOneAuditRow() throws Exception {
        Seed s = seed();
        Map<String, Long> before = tableCounts();
        for (String format : List.of("FHIR", "PDF")) {
            MvcResult r = export(asRole(AccessRole.NURSE), s.patient(), body(format, "INTERNAL", true, false));
            assertEquals(200, r.getResponse().getStatus());
            var h = r.getResponse();
            assertEquals("no-store", h.getHeader("Cache-Control"));
            assertEquals("nosniff", h.getHeader("X-Content-Type-Options"));
            assertEquals("default-src 'none'; sandbox", h.getHeader("Content-Security-Policy"));
            String ext = format.equals("FHIR") ? "json" : "pdf";
            assertTrue(h.getHeader("Content-Disposition").matches("attachment; filename=\"dossier-" + s.patient() + "-\\d{8}\\." + ext + "\""),
                    h.getHeader("Content-Disposition"));
            assertEquals(format.equals("FHIR") ? "application/fhir+json" : "application/pdf", h.getContentType());
        }
        Map<String, Long> after = tableCounts();
        for (var e : before.entrySet()) {
            long delta = after.get(e.getKey()) - e.getValue();
            assertEquals(e.getKey().equals("audit_events") ? 2 : 0, delta, e.getKey());
        }
    }

    @Test
    void negativesAreRefusedBeforeAnythingIsRead() throws Exception {
        Seed s = seed();
        assertEquals(403, export(asRole(AccessRole.RECEPTION), s.patient(), body("FHIR", "INTERNAL", false, false)).getResponse().getStatus());
        MvcResult xml = export(asRole(AccessRole.NURSE), s.patient(), body("XML", "INTERNAL", false, false));
        assertEquals(400, xml.getResponse().getStatus());
        assertEquals("VALIDATION_FAILED", json(xml).get("error").asText());
        assertTrue(json(xml).get("fieldErrors").has("format"));
        MvcResult dest = export(asRole(AccessRole.NURSE), s.patient(), body("FHIR", "EVERYONE", false, false));
        assertEquals(400, dest.getResponse().getStatus());
        assertTrue(json(dest).get("fieldErrors").has("destination"));
        MvcResult empty = export(asRole(AccessRole.NURSE), s.patient(), "{}");
        assertEquals(400, empty.getResponse().getStatus());
        assertTrue(json(empty).get("fieldErrors").has("format"));
        assertTrue(json(empty).get("fieldErrors").has("destination"));
        assertEquals(400, export(asRole(AccessRole.NURSE), 999999, "{}").getResponse().getStatus(), "the body is validated before the lookup");
        assertEquals(404, export(asRole(AccessRole.NURSE), 999999, body("FHIR", "INTERNAL", false, false)).getResponse().getStatus());
        assertEquals(0, auditCount(s.patient(), "PATIENT_EXPORTED"), "no refused call leaves an export row");
    }

    @Test
    void aCallerWithoutTheRevealPermissionCannotAskForTheNam() throws Exception {
        Seed s = seed();
        var controller = applicationContext.getBean(PatientExportController.class);
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.TestingAuthenticationToken("x", "y",
                        "STAFF", "PERM_CLINICAL_READ"));
        try {
            var req = new com.aftercare.aftercareapi.Models.Dto.PatientExportRequest("FHIR", "INTERNAL", false, true, null);
            var ex = assertThrows(com.aftercare.aftercareapi.Exceptions.ApiException.class, () -> controller.export(s.patient(), req, null));
            assertEquals(403, ex.getStatus().value());
            assertEquals("FORBIDDEN", ex.getError());
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
        assertEquals(0, auditCount(s.patient(), "PATIENT_EXPORTED"));
    }

    @org.springframework.beans.factory.annotation.Autowired
    org.springframework.context.ApplicationContext applicationContext;

    // ---- the register path (decision 1)

    private String thirdParty(String format, String registerJson) {
        return "{\"format\":\"" + format + "\",\"destination\":\"THIRD_PARTY\",\"includeDocuments\":false,\"includeHealthNumber\":false"
                + (registerJson == null ? "" : ",\"register\":" + registerJson) + "}";
    }

    private static final String REGISTER = "{\"communicatedOn\":\"2026-10-14\",\"nature\":\"WHOLE_FILE\",\"recipientKind\":\"INSURER\","
            + "\"recipientName\":\"Zzz-Test Assureur\",\"purpose\":\"Zzz-Test demande de l'assureur\",\"justification\":\"Zzz-Test consentement écrit\"}";

    @Test
    void thirdPartyNeedsTheRegisterFieldsAndWritesBothRowsInOneTransaction() throws Exception {
        Seed s = seed();
        MvcResult missing = export(asRole(AccessRole.NURSE), s.patient(), thirdParty("FHIR", null));
        assertEquals(400, missing.getResponse().getStatus());
        JsonNode fe = json(missing).get("fieldErrors");
        for (String f : List.of("register.communicatedOn", "register.nature", "register.recipientKind", "register.recipientName", "register.purpose", "register.justification")) {
            assertTrue(fe.has(f), f + " in " + fe);
        }
        MvcResult bad = export(asRole(AccessRole.NURSE), s.patient(), thirdParty("FHIR",
                "{\"communicatedOn\":\"2999-01-01\",\"nature\":\"NOPE\",\"recipientKind\":\"INSURER\",\"recipientName\":\"x\",\"purpose\":\"p\",\"justification\":\"j\"}"));
        assertEquals(400, bad.getResponse().getStatus());
        assertTrue(json(bad).get("fieldErrors").has("register.communicatedOn"));
        assertTrue(json(bad).get("fieldErrors").has("register.nature"));
        assertEquals(0, count("select count(*) from communication_register where patient_id = ?", s.patient()));
        assertEquals(0, auditCount(s.patient(), "PATIENT_EXPORTED"));

        MvcResult ok = export(asRole(AccessRole.NURSE), s.patient(), thirdParty("PDF", REGISTER));
        assertEquals(200, ok.getResponse().getStatus(), raw(ok));
        assertEquals(1, count("select count(*) from communication_register where patient_id = ? and source = 'EXPORT' and recipient_kind = 'INSURER'", s.patient()));
        assertEquals(1, auditCount(s.patient(), "PATIENT_EXPORTED"));
        assertEquals(1, auditCount(s.patient(), "COMMUNICATION_RECORDED"));
        assertEquals("format=PDF; destination=THIRD_PARTY; documents=false; nam=false", jdbc.queryForObject(
                "select detail from audit_events where patient_id = ? and action = 'PATIENT_EXPORTED'", String.class, s.patient()));
    }

    @Test
    void aRegisterWithAnotherDestinationIsRefused() throws Exception {
        Seed s = seed();
        for (String dest : List.of("INTERNAL", "PATIENT")) {
            MvcResult r = export(asRole(AccessRole.NURSE), s.patient(), "{\"format\":\"FHIR\",\"destination\":\"" + dest + "\",\"register\":" + REGISTER + "}");
            assertEquals(400, r.getResponse().getStatus(), dest);
            assertTrue(json(r).get("fieldErrors").has("register"), dest);
        }
        assertEquals(0, count("select count(*) from communication_register where patient_id = ?", s.patient()));
    }

    @Test
    void aRegisterFailureAfterTheReadRollsBackTheAuditRowAndSendsNoBody() throws Exception {
        Seed s = seed();
        Seed other = seed();
        long foreign = other.patient();
        jdbc.update("insert into communication_register (patient_id, communicated_on, nature, recipient_kind, recipient_name, purpose, justification, "
                + "source, recorded_at, recorded_by_sub) values (?, date '2026-10-01', 'OTHER', 'OTHER', 'Zzz-Test Dest', 'zzz', 'zzz', 'MANUAL', ?, 'zzz')",
                foreign, Timestamp.from(Instant.parse("2026-10-02T12:00:00Z")));
        long foreignEntry = jdbc.queryForObject("select id from communication_register where patient_id = ?", Long.class, foreign);
        MvcResult r = export(asRole(AccessRole.NURSE), s.patient(), thirdParty("FHIR", REGISTER.replace("}", ",\"correctsId\":" + foreignEntry + "}")));
        assertEquals(400, r.getResponse().getStatus());
        assertTrue(json(r).get("fieldErrors").has("register.correctsId"), json(r).toString());
        assertEquals(0, r.getResponse().getContentAsByteArray().length == 0 ? 0 : (r.getResponse().getContentType().contains("fhir") ? 1 : 0), "no export body");
        assertEquals(0, auditCount(s.patient(), "PATIENT_EXPORTED"));
        assertEquals(0, count("select count(*) from communication_register where patient_id = ?", s.patient()));
    }

    private long count(String sql, long p) {
        return jdbc.queryForObject(sql, Long.class, p);
    }

    // ---- art. 7 restrictions (decision 4)

    @Test
    void aRestrictionOnAnySectionOfTheCallerBlocksTheExport() throws Exception {
        Seed s = seed();
        as(asRole(AccessRole.NURSE), org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/me")); // links the staff row
        long nurse = jdbc.queryForObject("select id from staff_members where auth0subject = ?", Long.class, SUB_NURSE);
        for (var section : com.aftercare.aftercareapi.Enums.RestrictedSection.values()) {
            jdbc.update("delete from patient_restriction_overrides where patient_id = ?", s.patient());
            jdbc.update("delete from patient_access_restrictions where patient_id = ?", s.patient());
            jdbc.update("insert into patient_access_restrictions (patient_id, target_kind, target_staff_id, target_role, sections, notice_received_on, "
                    + "consequences_explained, recorded_at, recorded_by_sub) values (?, 'STAFF', ?, null, ?, date '2026-10-01', true, ?, 'zzz')",
                    s.patient(), nurse, section.name(), Timestamp.from(Instant.parse("2026-10-02T12:00:00Z")));
            MvcResult r = export(asRole(AccessRole.NURSE), s.patient(), body("FHIR", "INTERNAL", false, false));
            assertEquals(403, r.getResponse().getStatus(), section.name());
            assertEquals("RESTRICTED", json(r).get("error").asText(), section.name());
            // another caller is not affected
            assertEquals(200, export(asRole(AccessRole.PHYSICIAN), s.patient(), body("FHIR", "INTERNAL", false, false)).getResponse().getStatus(), section.name());
        }
        jdbc.update("delete from patient_restriction_overrides where patient_id = ?", s.patient());
        jdbc.update("delete from patient_access_restrictions where patient_id = ?", s.patient());
    }

    @Test
    void aPatientIdThatIsNotPlainDigitsIsNotARoute() throws Exception {
        for (String id : List.of("0x1", "+1", "1.0")) {
            MvcResult r = as(asRole(AccessRole.NURSE), org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/patients/" + id + "/export")
                    .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(body("FHIR", "INTERNAL", false, false)));
            assertNotEquals(200, r.getResponse().getStatus(), id);
        }
    }
}
