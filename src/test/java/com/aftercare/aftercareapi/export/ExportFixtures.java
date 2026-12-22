package com.aftercare.aftercareapi.export;

import com.aftercare.aftercareapi.Enums.*;
import com.aftercare.aftercareapi.Services.export.ExportData;
import com.aftercare.aftercareapi.Services.export.ExportData.*;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Fake "Zzz-Test" data for the export unit tests: one of every kind. */
final class ExportFixtures {

    static final String NAM = "ZZZT90011512";
    static final String STAFF_NAME = "Zzz-Test Infirmière Secrète";
    static final Instant NOW = Instant.parse("2026-12-22T15:00:00Z");

    static final String CHECKIN_JSON = """
            {"resourceType":"QuestionnaireResponse","questionnaire":"https://aftercare.example/fhir/Questionnaire/followup-visceral-surgery|2",
             "status":"completed","item":[{"linkId":"PAIN","answer":[{"valueInteger":4}]},
             {"linkId":"TEMPERATURE","answer":[{"valueDecimal":37.2}]},{"linkId":"WOUND_REDNESS","answer":[{"valueBoolean":false}]}]}""";
    static final String INTAKE_JSON = """
            {"resourceType":"QuestionnaireResponse","questionnaire":"https://aftercare.example/fhir/Questionnaire/pre-consult|1",
             "status":"completed","item":[{"linkId":"REASON_FOR_VISIT","answer":[{"valueString":"Douleur à l'épaule"}]}]}""";

    /** The Questionnaire of a shipped definition file (what the loader stores in fhirJson). */
    static String definition(String file) {
        try (java.io.InputStream in = ExportFixtures.class.getResourceAsStream("/questionnaires/" + file)) {
            return new com.fasterxml.jackson.databind.ObjectMapper().readTree(in).get("questionnaire").toString();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static ExportData in(ExportData d, Language lang) {
        return new ExportData(d.generatedAt(), d.clinicName(), lang, d.includeDocuments(), d.patient(), d.contacts(), d.allergies(),
                d.medications(), d.procedures(), d.diagnoses(), d.followUps(), d.responses(), d.alerts(), d.appointments(),
                d.notes(), d.documents(), d.messages(), d.careTeam());
    }

    static ExportData withResponses(ExportData d, List<Response> responses) {
        return new ExportData(d.generatedAt(), d.clinicName(), d.language(), d.includeDocuments(), d.patient(), d.contacts(),
                d.allergies(), d.medications(), d.procedures(), d.diagnoses(), d.followUps(), responses, d.alerts(), d.appointments(),
                d.notes(), d.documents(), d.messages(), d.careTeam());
    }

    /** An orthopedic check-in with a choice answer, a decimal with a unit and a boolean. */
    static Response orthoCheckIn() {
        return new Response(3, Response.Kind.CHECK_IN, Instant.parse("2026-12-13T14:00:00Z"),
                "https://aftercare.example/fhir/Questionnaire/followup-orthopedic-surgery|1",
                """
                {"resourceType":"QuestionnaireResponse","status":"completed","item":[{"linkId":"PAIN","answer":[{"valueInteger":8}]},
                 {"linkId":"TEMPERATURE","answer":[{"valueDecimal":38.4}]},{"linkId":"WOUND_REDNESS","answer":[{"valueBoolean":true}]},
                 {"linkId":"MOBILITY","answer":[{"valueCoding":{"system":"https://aftercare.example/fhir/CodeSystem/mobility","code":"unaided"}}]}]}""",
                definition("followup-orthopedic-surgery.v1.json"));
    }

    private ExportFixtures() {
    }

    static ExportData full(boolean includeDocuments, boolean withNam) {
        Pt pt = new Pt(7, "Zzz-Test", "Éloïse-Œuvre", LocalDate.of(1990, 1, 15), "zzz-test@example.invalid", "514-555-0100", "F",
                "Montréal", "QC", "H2X 1Y4", Language.FR, withNam ? NAM : null);
        byte[] bytes = includeDocuments ? "%PDF-1.4 zzz".getBytes(StandardCharsets.ISO_8859_1) : null;
        return new ExportData(NOW, "Clinique Zzz-Test", Language.FR, includeDocuments, pt,
                List.of(new Contact(1, "Zzz-Test Luc", "Conjoint", "514-555-0144", Language.FR)),
                List.of(new Allergy(1, "Zzz-Test pénicilline", AllergySeverity.SEVERE, "Urticaire"),
                        new Allergy(2, "Zzz-Test latex", AllergySeverity.MODERATE, null)),
                List.of(new Medication(1, "Zzz-Test acétaminophène", "500 mg", "aux 6 h", LocalDate.of(2026, 10, 1))),
                List.of(new Procedure(1, "Zzz-Test cholécystectomie", LocalDate.of(2026, 10, 10), "Zzz-Test Dr Chirurgien")),
                List.of(new Diagnosis(1, "Zzz-Test lithiase", "K80.2", LocalDate.of(2026, 9, 1))),
                List.of(new FollowUp(1, Specialty.VISCERAL_SURGERY, LocalDate.of(2026, 10, 11), LocalDate.of(2026, 10, 18),
                        FollowUpStatus.CLOSED, Instant.parse("2026-10-18T12:00:00Z"))),
                List.of(new Response(1, Response.Kind.CHECK_IN, Instant.parse("2026-10-12T13:00:00Z"),
                                "https://aftercare.example/fhir/Questionnaire/followup-visceral-surgery|2", CHECKIN_JSON,
                                definition("followup-visceral-surgery.v2.json")),
                        new Response(2, Response.Kind.INTAKE, Instant.parse("2026-10-20T13:00:00Z"),
                                "https://aftercare.example/fhir/Questionnaire/pre-consult|1", INTAKE_JSON,
                                definition("pre-consult.v1.json"))),
                List.of(new Alert(1, 1, AlertSeverity.HIGH, AlertStatus.RESOLVED, Instant.parse("2026-10-12T13:01:00Z"),
                        Instant.parse("2026-10-13T13:01:00Z"), "Zzz-Test douleur élevée", "Zzz-Test high pain")),
                List.of(new Appointment(1, AppointmentType.POST_OP_FOLLOWUP, Specialty.VISCERAL_SURGERY,
                        Instant.parse("2026-10-25T14:00:00Z"), 30, AppointmentStatus.COMPLETED, "Salle 2", "Zzz-Test Dr Chirurgien")),
                List.of(new Note(1, "Note Zzz-Test : « œdème léger », patiente stable.", Instant.parse("2026-10-12T15:00:00Z"))),
                List.of(new Doc(1, "Zzz-Test sommaire", DocumentCategory.DISCHARGE_SUMMARY, "application/pdf", 12,
                        "ab".repeat(32), Instant.parse("2026-10-11T12:00:00Z"), bytes)),
                List.of(new Message(1, MessageSender.PATIENT, "Bonjour Zzz-Test", Instant.parse("2026-10-13T10:00:00Z")),
                        new Message(2, MessageSender.STAFF, "Réponse de la clinique", Instant.parse("2026-10-13T11:00:00Z"))),
                List.of(new CareMember(1, STAFF_NAME, StaffRole.NURSE)));
    }
}
