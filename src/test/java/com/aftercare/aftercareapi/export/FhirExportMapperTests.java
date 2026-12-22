package com.aftercare.aftercareapi.export;

import com.aftercare.aftercareapi.Enums.Language;
import com.aftercare.aftercareapi.Services.export.ExportData;
import com.aftercare.aftercareapi.Services.export.FhirExportMapper;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** PRIV-A-11 acceptance 1 and 3 at the mapper level (pure, no database). */
class FhirExportMapperTests {

    private static Map<String, List<JsonNode>> byType(JsonNode bundle) {
        Map<String, List<JsonNode>> out = new TreeMap<>();
        for (JsonNode e : bundle.get("entry")) {
            out.computeIfAbsent(e.get("resource").get("resourceType").asText(), k -> new ArrayList<>()).add(e.get("resource"));
        }
        return out;
    }

    @Test
    void bundleHasOneEntryPerSourceRow() {
        JsonNode b = FhirExportMapper.toBundle(ExportFixtures.full(false, false));
        assertEquals("Bundle", b.get("resourceType").asText());
        assertEquals("collection", b.get("type").asText());
        assertEquals("2026-12-22T15:00:00Z", b.get("timestamp").asText());
        Map<String, List<JsonNode>> t = byType(b);
        assertEquals(1, t.get("Patient").size());
        assertEquals(2, t.get("AllergyIntolerance").size());
        assertEquals(1, t.get("MedicationStatement").size());
        assertEquals(1, t.get("Procedure").size());
        assertEquals(1, t.get("Condition").size());
        assertEquals(1, t.get("EpisodeOfCare").size());
        assertEquals(2, t.get("QuestionnaireResponse").size());
        assertEquals(1, t.get("Flag").size());
        assertEquals(1, t.get("Appointment").size());
        assertEquals(2, t.get("DocumentReference").size()); // one note + one document
        assertEquals(2, t.get("Communication").size());
        assertEquals(1, t.get("CareTeam").size());
        assertEquals(b.get("entry").size(), t.values().stream().mapToInt(List::size).sum());
    }

    @Test
    void everyReferenceResolvesToAnEntryFullUrl() {
        JsonNode b = FhirExportMapper.toBundle(ExportFixtures.full(true, true));
        Set<String> urls = new HashSet<>();
        for (JsonNode e : b.get("entry")) {
            assertTrue(e.get("fullUrl").asText().startsWith("urn:uuid:"));
            assertTrue(urls.add(e.get("fullUrl").asText()), "duplicate fullUrl");
            assertEquals("urn:uuid:" + e.get("resource").get("id").asText(), e.get("fullUrl").asText());
        }
        List<String> refs = new ArrayList<>();
        collectReferences(b, refs);
        assertFalse(refs.isEmpty());
        for (String r : refs) {
            assertTrue(urls.contains(r), "unresolved reference " + r);
        }
    }

    private static void collectReferences(JsonNode n, List<String> out) {
        if (n.isObject()) {
            n.fields().forEachRemaining(f -> {
                if (f.getKey().equals("reference") && f.getValue().isTextual()) {
                    out.add(f.getValue().asText());
                } else {
                    collectReferences(f.getValue(), out);
                }
            });
        } else if (n.isArray()) {
            n.forEach(x -> collectReferences(x, out));
        }
    }

    @Test
    void patientResourceCarriesDemographicsAndContactsButNoNamWhenNotAsked() {
        JsonNode b = FhirExportMapper.toBundle(ExportFixtures.full(false, false));
        JsonNode p = byType(b).get("Patient").get(0);
        assertEquals("Éloïse-Œuvre", p.get("name").get(0).get("family").asText());
        assertEquals("Zzz-Test", p.get("name").get(0).get("given").get(0).asText());
        assertEquals("1990-01-15", p.get("birthDate").asText());
        assertEquals("female", p.get("gender").asText());
        assertEquals("fr-CA", p.get("communication").get(0).get("language").get("coding").get(0).get("code").asText());
        assertEquals("H2X 1Y4", p.get("address").get(0).get("postalCode").asText());
        assertEquals("Zzz-Test Luc", p.get("contact").get(0).get("name").get("text").asText());
        assertNull(p.get("identifier"));
        assertFalse(b.toString().contains(ExportFixtures.NAM));
    }

    @Test
    void healthNumberAppearsOnceAsAJhnIdentifierOnlyWhenIncluded() {
        JsonNode b = FhirExportMapper.toBundle(ExportFixtures.full(false, true));
        JsonNode id = byType(b).get("Patient").get(0).get("identifier").get(0);
        assertEquals(ExportFixtures.NAM, id.get("value").asText());
        assertEquals("JHN", id.get("type").get("coding").get(0).get("code").asText());
        assertEquals("http://terminology.hl7.org/CodeSystem/v2-0203", id.get("type").get("coding").get(0).get("system").asText());
        assertEquals("https://fhir.infoway-inforoute.ca/NamingSystem/ca-qc-patient-healthcare-id", id.get("system").asText());
        assertEquals("RAMQ", id.get("assigner").get("display").asText());
        assertEquals(1, b.toString().split(ExportFixtures.NAM, -1).length - 1);
    }

    @Test
    void genderIsOmittedWhenItDoesNotMapAndNeverDerivedFromTheNam() {
        for (String g : new String[]{null, "", "unknown?", "Prefer not"}) {
            ExportData d = ExportFixtures.full(false, true);
            ExportData.Pt p = d.patient();
            ExportData d2 = new ExportData(d.generatedAt(), d.clinicName(), d.language(), false,
                    new ExportData.Pt(p.id(), p.firstName(), p.lastName(), p.dateOfBirth(), p.email(), p.phone(), g, p.city(), p.state(),
                            p.zip(), p.preferredLanguage(), p.healthNumber()), d.contacts(), d.allergies(), d.medications(),
                    d.procedures(), d.diagnoses(), d.followUps(), d.responses(), d.alerts(), d.appointments(), d.notes(), d.documents(),
                    d.messages(), d.careTeam());
            assertNull(byType(FhirExportMapper.toBundle(d2)).get("Patient").get(0).get("gender"), String.valueOf(g));
        }
        assertEquals("male", gender("M"));
        assertEquals("male", gender("male"));
        assertEquals("other", gender("X"));
        assertEquals("female", gender("Femme"));
    }

    private String gender(String g) {
        ExportData d = ExportFixtures.full(false, false);
        ExportData.Pt p = d.patient();
        ExportData d2 = new ExportData(d.generatedAt(), d.clinicName(), d.language(), false,
                new ExportData.Pt(p.id(), p.firstName(), p.lastName(), p.dateOfBirth(), p.email(), p.phone(), g, p.city(), p.state(),
                        p.zip(), p.preferredLanguage(), null), d.contacts(), d.allergies(), d.medications(),
                d.procedures(), d.diagnoses(), d.followUps(), d.responses(), d.alerts(), d.appointments(), d.notes(), d.documents(),
                d.messages(), d.careTeam());
        return byType(FhirExportMapper.toBundle(d2)).get("Patient").get(0).get("gender").asText();
    }

    @Test
    void clinicalResourcesCarryTheirCodes() {
        Map<String, List<JsonNode>> t = byType(FhirExportMapper.toBundle(ExportFixtures.full(false, false)));
        JsonNode cond = t.get("Condition").get(0);
        assertEquals("http://hl7.org/fhir/sid/icd-10", cond.get("code").get("coding").get(0).get("system").asText());
        assertEquals("K80.2", cond.get("code").get("coding").get(0).get("code").asText());
        JsonNode severe = t.get("AllergyIntolerance").get(0);
        assertEquals("high", severe.get("criticality").asText());
        assertEquals("active", severe.get("clinicalStatus").get("coding").get(0).get("code").asText());
        assertEquals("finished", t.get("EpisodeOfCare").get(0).get("status").asText());
        assertEquals("fulfilled", t.get("Appointment").get(0).get("status").asText());
    }

    @Test
    void storedQuestionnaireResponsesAreReusedWithSubjectAndAuthored() {
        List<JsonNode> qrs = byType(FhirExportMapper.toBundle(ExportFixtures.full(false, false))).get("QuestionnaireResponse");
        JsonNode checkIn = qrs.get(0);
        assertEquals("completed", checkIn.get("status").asText());
        assertEquals("2026-10-12T13:00:00Z", checkIn.get("authored").asText());
        assertTrue(checkIn.get("subject").get("reference").asText().startsWith("urn:uuid:"));
        assertEquals("https://aftercare.example/fhir/Questionnaire/followup-visceral-surgery|2", checkIn.get("questionnaire").asText());
        assertEquals(3, checkIn.get("item").size());
        assertEquals("Douleur à l'épaule", qrs.get(1).get("item").get(0).get("answer").get(0).get("valueString").asText());
    }

    @Test
    void notesAndDocumentsAreDocumentReferencesAndBytesOnlyWhenIncluded() {
        for (boolean inc : new boolean[]{false, true}) {
            List<JsonNode> docs = byType(FhirExportMapper.toBundle(ExportFixtures.full(inc, false))).get("DocumentReference");
            JsonNode note = docs.get(0);
            assertEquals("clinical-note", note.get("category").get(0).get("text").asText());
            String text = new String(Base64.getDecoder().decode(note.get("content").get(0).get("attachment").get("data").asText()),
                    java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(text.contains("« œdème léger »"));
            JsonNode doc = docs.get(1);
            assertEquals("application/pdf", doc.get("content").get(0).get("attachment").get("contentType").asText());
            assertEquals("sha256=" + "ab".repeat(32), doc.get("description").asText());
            assertEquals(inc, doc.get("content").get(0).get("attachment").has("data"));
        }
    }

    @Test
    void staffNamesNeverAppearOnMessagesAndNoInternalColumnLeaks() {
        String raw = FhirExportMapper.toBundle(ExportFixtures.full(true, false)).toString();
        List<JsonNode> comms = byType(FhirExportMapper.toBundle(ExportFixtures.full(false, false))).get("Communication");
        assertEquals("Équipe de soins", comms.get(1).get("sender").get("display").asText());
        assertEquals(1, raw.split(ExportFixtures.STAFF_NAME, -1).length - 1, "staff name only as care team member");
        for (String banned : new String[]{"codeHash", "code_hash", "health_number_hash", "probe_hash", "healthNumberMasked", "••", "code_enc"}) {
            assertFalse(raw.contains(banned), banned);
        }
    }

    @Test
    void requiredElementsOfEveryResourceArePresent() {
        // R4 minimum cardinality 1 (the official JSON schema does not enforce it)
        Map<String, List<String>> required = Map.of(
                "AllergyIntolerance", List.of("patient"), "MedicationStatement", List.of("status", "medicationCodeableConcept", "subject"),
                "Procedure", List.of("status", "subject"), "Condition", List.of("subject"), "EpisodeOfCare", List.of("status", "patient"),
                "QuestionnaireResponse", List.of("status"), "Flag", List.of("status", "code", "subject"),
                "Appointment", List.of("status", "participant"), "DocumentReference", List.of("status", "content"),
                "Communication", List.of("status"));
        Map<String, List<JsonNode>> t = byType(FhirExportMapper.toBundle(ExportFixtures.full(true, true)));
        for (var e : required.entrySet()) {
            for (JsonNode r : t.get(e.getKey())) {
                for (String f : e.getValue()) {
                    assertTrue(r.has(f), e.getKey() + " needs " + f);
                }
            }
        }
        for (JsonNode a : t.get("Appointment")) {
            for (JsonNode part : a.get("participant")) {
                assertTrue(part.has("status"));
            }
        }
    }

    @Test
    void questionnaireItemsCarryTheQuestionTextAndKeepLinkIdsAndAnswers() {
        for (boolean fr : new boolean[]{true, false}) {
            ExportData d = ExportFixtures.in(ExportFixtures.full(false, false), fr ? Language.FR : Language.EN);
            JsonNode checkIn = byType(FhirExportMapper.toBundle(d)).get("QuestionnaireResponse").get(0);
            JsonNode pain = checkIn.get("item").get(0);
            assertEquals("PAIN", pain.get("linkId").asText());
            assertEquals(4, pain.get("answer").get(0).get("valueInteger").asInt());
            assertEquals(fr ? "Sur une échelle de 0 à 10, quelle est l'intensité de votre douleur aujourd'hui?"
                    : "On a scale of 0 to 10, how bad is your pain today?", pain.get("text").asText());
            assertEquals("WOUND_REDNESS", checkIn.get("item").get(2).get("linkId").asText());
            assertFalse(checkIn.get("item").get(2).get("answer").get(0).get("valueBoolean").asBoolean());
            assertTrue(checkIn.get("item").get(2).has("text"));
        }
    }

    @Test
    void anItemWithoutADefinitionTextHasNoTextMember() {
        ExportData d = ExportFixtures.full(false, false);
        ExportData.Response r = d.responses().get(0);
        ExportData.Response bare = new ExportData.Response(r.id(), r.kind(), r.submittedAt(), r.questionnaire(), r.responseJson(), null);
        JsonNode qr = byType(FhirExportMapper.toBundle(ExportFixtures.withResponses(d, List.of(bare)))).get("QuestionnaireResponse").get(0);
        assertFalse(qr.get("item").get(0).has("text"));
    }

    @Test
    void codesStayAsCodesWithAReadableDisplayBesideThem() {
        JsonNode b = FhirExportMapper.toBundle(ExportFixtures.full(false, false));
        Map<String, List<JsonNode>> t = byType(b);
        JsonNode type = t.get("Appointment").get(0).get("appointmentType");
        assertEquals("POST_OP_FOLLOWUP", type.get("coding").get(0).get("code").asText());
        assertEquals("Visite de suivi postopératoire", type.get("coding").get(0).get("display").asText());
        assertEquals("Visite de suivi postopératoire", type.get("text").asText());
        assertEquals("Chirurgie viscérale", t.get("Appointment").get(0).get("specialty").get(0).get("text").asText());
        assertEquals("VISCERAL_SURGERY", t.get("EpisodeOfCare").get(0).get("type").get(0).get("coding").get(0).get("code").asText());
        JsonNode doc = t.get("DocumentReference").stream().filter(x -> x.get("category").get(0).has("coding")).findFirst().orElseThrow();
        assertEquals("DISCHARGE_SUMMARY", doc.get("category").get(0).get("coding").get(0).get("code").asText());
        assertEquals("Résumé de congé", doc.get("category").get(0).get("text").asText());
        JsonNode role = t.get("CareTeam").get(0).get("participant").get(0).get("role").get(0);
        assertEquals("NURSE", role.get("coding").get(0).get("code").asText());
        assertEquals("Infirmier(ère)", role.get("text").asText());
        JsonNode flag = t.get("Flag").get(0).get("code");
        assertEquals("HIGH", flag.get("coding").get(0).get("code").asText());
        assertTrue(flag.get("text").asText().startsWith("Élevée"), flag.toString());
        ExportData en = ExportFixtures.in(ExportFixtures.full(false, false), Language.EN);
        assertEquals("Post-op follow-up", byType(FhirExportMapper.toBundle(en)).get("Appointment").get(0).get("appointmentType").get("text").asText());
    }
}
