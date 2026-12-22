package com.aftercare.aftercareapi.Services.export;

import com.aftercare.aftercareapi.Enums.AlertStatus;
import com.aftercare.aftercareapi.Enums.AllergySeverity;
import com.aftercare.aftercareapi.Enums.FollowUpStatus;
import com.aftercare.aftercareapi.Enums.Language;
import com.aftercare.aftercareapi.Enums.MessageSender;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;

/**
 * PRIV-A-11: maps an {@link ExportData} snapshot to a FHIR R4 {@code Bundle} (type {@code collection}). Pure and deterministic
 * (the same snapshot gives the same JSON); built with Jackson nodes, no FHIR library. Resource ids and {@code fullUrl}s are
 * name-based UUIDs of "type/row id", so every {@code reference} is a {@code urn:uuid:} that resolves inside the Bundle.
 * <p>
 * The patient's health number is written only when the snapshot carries one (the caller already checked the permission and
 * wrote both audit rows). The identifier uses the Canadian URI Registry naming system of Quebec
 * ({@link #QC_HEALTH_NUMBER_SYSTEM}, status "draft" in that registry) with the v2-0203 type code JHN and the assigner « RAMQ ».
 */
public final class FhirExportMapper {

    /** Canadian URI Registry (Infoway), NamingSystem "ca-qc-patient-healthcare-id", opened 2026-12-22 on simplifier.net. */
    public static final String QC_HEALTH_NUMBER_SYSTEM = "https://fhir.infoway-inforoute.ca/NamingSystem/ca-qc-patient-healthcare-id";
    private static final String V2_0203 = "http://terminology.hl7.org/CodeSystem/v2-0203";
    private static final ObjectMapper OM = new ObjectMapper();

    private FhirExportMapper() {
    }

    public static ObjectNode toBundle(ExportData d) {
        Ctx c = new Ctx(d);
        ObjectNode bundle = OM.createObjectNode();
        bundle.put("resourceType", "Bundle");
        bundle.put("type", "collection");
        bundle.put("timestamp", instant(d.generatedAt()));
        c.entries = bundle.putArray("entry");

        ExportData.Pt p = d.patient();
        ObjectNode patient = c.add("Patient", p.id());
        c.patientRef = ref("Patient", p.id());
        patient(patient, d, p);
        d.contacts().forEach(x -> contact(patient, x));

        d.allergies().forEach(a -> allergy(c.add("AllergyIntolerance", a.id()), c, a));
        d.medications().forEach(m -> medication(c.add("MedicationStatement", m.id()), c, m));
        d.procedures().forEach(x -> procedure(c.add("Procedure", x.id()), c, x));
        d.diagnoses().forEach(x -> condition(c.add("Condition", x.id()), c, x));
        d.followUps().forEach(f -> episode(c.add("EpisodeOfCare", f.id()), c, f));
        d.responses().forEach(r -> response(c.add("QuestionnaireResponse", (r.kind() == ExportData.Response.Kind.CHECK_IN ? "ci/" : "in/") + r.id()), c, r));
        d.alerts().forEach(a -> flag(c.add("Flag", a.id()), c, a));
        d.appointments().forEach(a -> appointment(c.add("Appointment", a.id()), c, a));
        d.notes().forEach(n -> note(c.add("DocumentReference", "note/" + n.id()), c, n));
        d.documents().forEach(x -> document(c.add("DocumentReference", "doc/" + x.id()), c, x));
        d.messages().forEach(m -> message(c.add("Communication", m.id()), c, m));
        if (!d.careTeam().isEmpty()) {
            ObjectNode team = c.add("CareTeam", p.id());
            team.put("status", "active");
            team.set("subject", c.patientRef.deepCopy());
            ArrayNode parts = team.putArray("participant");
            for (ExportData.CareMember m : d.careTeam()) {
                ObjectNode part = parts.addObject();
                part.putArray("role").add(coded(m.role().name(), ExportLabels.label(m.role(), c.french())));
                part.putObject("member").put("display", m.name());
            }
        }
        return bundle;
    }

    // ---- shared

    private static final class Ctx {
        final ExportData data;
        ArrayNode entries;
        ObjectNode patientRef;

        Ctx(ExportData data) {
            this.data = data;
        }

        ObjectNode add(String type, long id) {
            return add(type, Long.toString(id));
        }

        ObjectNode add(String type, String key) {
            String uuid = uuid(type, key);
            ObjectNode e = entries.addObject();
            e.put("fullUrl", "urn:uuid:" + uuid);
            ObjectNode r = e.putObject("resource");
            r.put("resourceType", type);
            r.put("id", uuid);
            return r;
        }

        boolean french() {
            return data.language() != Language.EN;
        }
    }

    private static String uuid(String type, String key) {
        return UUID.nameUUIDFromBytes(("aftercare-export/" + type + "/" + key).getBytes(StandardCharsets.UTF_8)).toString();
    }

    private static ObjectNode ref(String type, long id) {
        return OM.createObjectNode().put("reference", "urn:uuid:" + uuid(type, Long.toString(id)));
    }

    private static String instant(Instant i) {
        return i.truncatedTo(ChronoUnit.SECONDS).toString();
    }

    private static String date(LocalDate d) {
        return d.toString();
    }

    /** A code kept as a code with its readable label beside it (coding.display and text). */
    private static ObjectNode coded(String code, String label) {
        ObjectNode o = OM.createObjectNode();
        o.putArray("coding").addObject().put("code", code).put("display", label);
        o.put("text", label);
        return o;
    }

    private static ObjectNode text(String t) {
        return OM.createObjectNode().put("text", t);
    }

    // ---- Patient

    private static void patient(ObjectNode r, ExportData d, ExportData.Pt p) {
        if (p.healthNumber() != null) {
            ObjectNode id = r.putArray("identifier").addObject();
            id.put("use", "official");
            ObjectNode coding = id.putObject("type").putArray("coding").addObject();
            coding.put("system", V2_0203).put("code", "JHN").put("display", "Jurisdictional health number");
            id.put("system", QC_HEALTH_NUMBER_SYSTEM);
            id.put("value", p.healthNumber());
            id.putObject("assigner").put("display", "RAMQ");
        }
        ObjectNode name = r.putArray("name").addObject();
        name.put("use", "official");
        name.put("family", p.lastName());
        name.putArray("given").add(p.firstName());
        ArrayNode telecom = null;
        if (p.email() != null && !p.email().isBlank()) {
            telecom = r.putArray("telecom");
            telecom.addObject().put("system", "email").put("value", p.email());
        }
        if (p.phone() != null && !p.phone().isBlank()) {
            if (telecom == null) {
                telecom = r.putArray("telecom");
            }
            telecom.addObject().put("system", "phone").put("value", p.phone());
        }
        String gender = gender(p.gender());
        if (gender != null) {
            r.put("gender", gender);
        }
        if (p.dateOfBirth() != null) {
            r.put("birthDate", date(p.dateOfBirth()));
        }
        if (p.city() != null || p.state() != null || p.zip() != null) {
            ObjectNode a = r.putArray("address").addObject();
            if (p.city() != null) a.put("city", p.city());
            if (p.state() != null) a.put("state", p.state());
            if (p.zip() != null) a.put("postalCode", p.zip());
            a.put("country", "CA");
        }
        Language lang = p.preferredLanguage() != null ? p.preferredLanguage() : d.language();
        ObjectNode comm = r.putArray("communication").addObject();
        comm.putObject("language").putArray("coding").addObject().put("system", "urn:ietf:bcp:47")
                .put("code", lang == Language.EN ? "en-CA" : "fr-CA");
        comm.put("preferred", true);
    }

    /** Only values that clearly mean male, female or other; everything else is left out. NEVER derived from the health number. */
    static String gender(String raw) {
        if (raw == null) {
            return null;
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "m", "male", "homme", "masculin", "man" -> "male";
            case "f", "female", "femme", "féminin", "feminin", "woman" -> "female";
            case "x", "other", "autre", "non-binary", "non binaire", "non-binaire" -> "other";
            default -> null;
        };
    }

    private static void contact(ObjectNode patient, ExportData.Contact c) {
        ArrayNode list = patient.has("contact") ? (ArrayNode) patient.get("contact") : patient.putArray("contact");
        ObjectNode o = list.addObject();
        o.putArray("relationship").addObject().put("text", c.relationship());
        o.putObject("name").put("text", c.name());
        o.putArray("telecom").addObject().put("system", "phone").put("value", c.phone());
    }

    // ---- clinical lists

    private static void allergy(ObjectNode r, Ctx c, ExportData.Allergy a) {
        r.putObject("clinicalStatus").putArray("coding").addObject()
                .put("system", "http://terminology.hl7.org/CodeSystem/allergyintolerance-clinical").put("code", "active");
        if (a.severity() == AllergySeverity.SEVERE) {
            r.put("criticality", "high");
        } else if (a.severity() == AllergySeverity.MILD) {
            r.put("criticality", "low");
        }
        r.set("code", text(a.substance()));
        r.set("patient", c.patientRef.deepCopy());
        String sev = switch (a.severity()) {
            case SEVERE -> "severe";
            case MODERATE -> "moderate";
            case MILD -> "mild";
            case UNKNOWN -> null;
        };
        if (a.reaction() != null || sev != null) {
            ObjectNode reaction = r.putArray("reaction").addObject();
            reaction.putArray("manifestation").add(text(a.reaction() != null ? a.reaction() : c.french() ? "Non précisée" : "Not recorded"));
            if (sev != null) {
                reaction.put("severity", sev);
            }
        }
    }

    private static void medication(ObjectNode r, Ctx c, ExportData.Medication m) {
        r.put("status", "active");
        r.set("medicationCodeableConcept", text(m.name()));
        r.set("subject", c.patientRef.deepCopy());
        if (m.startDate() != null) {
            r.putObject("effectivePeriod").put("start", date(m.startDate()));
        }
        String dosage = ((m.dose() == null ? "" : m.dose()) + " " + (m.frequency() == null ? "" : m.frequency())).trim();
        if (!dosage.isEmpty()) {
            r.putArray("dosage").addObject().put("text", dosage);
        }
    }

    private static void procedure(ObjectNode r, Ctx c, ExportData.Procedure p) {
        r.put("status", "completed");
        r.set("code", text(p.name()));
        r.set("subject", c.patientRef.deepCopy());
        r.put("performedDateTime", date(p.performedOn()));
        if (p.surgeonName() != null && !p.surgeonName().isBlank()) {
            r.putArray("performer").addObject().putObject("actor").put("display", p.surgeonName());
        }
    }

    private static void condition(ObjectNode r, Ctx c, ExportData.Diagnosis x) {
        r.putObject("clinicalStatus").putArray("coding").addObject()
                .put("system", "http://terminology.hl7.org/CodeSystem/condition-clinical").put("code", "active");
        ObjectNode code = r.putObject("code");
        if (x.icd10Code() != null && !x.icd10Code().isBlank()) {
            code.putArray("coding").addObject().put("system", "http://hl7.org/fhir/sid/icd-10").put("code", x.icd10Code());
        }
        code.put("text", x.description());
        r.set("subject", c.patientRef.deepCopy());
        if (x.diagnosedOn() != null) {
            r.put("recordedDate", date(x.diagnosedOn()));
        }
    }

    // ---- care episodes

    private static void episode(ObjectNode r, Ctx c, ExportData.FollowUp f) {
        r.put("status", f.status() == FollowUpStatus.ACTIVE ? "active" : "finished");
        r.putArray("type").add(coded(f.specialty().name(), ExportLabels.label(f.specialty(), c.french())));
        r.set("patient", c.patientRef.deepCopy());
        ObjectNode period = r.putObject("period");
        period.put("start", date(f.dischargeDate()));
        if (f.status() == FollowUpStatus.CLOSED) {
            period.put("end", f.closedAt() != null ? instant(f.closedAt()) : date(f.endDate()));
        }
    }

    private static void response(ObjectNode r, Ctx c, ExportData.Response x) {
        JsonNode stored;
        try {
            stored = OM.readTree(x.responseJson());
        } catch (Exception e) {
            throw new IllegalStateException("A stored questionnaire response is not valid JSON (id " + x.id() + ")", e);
        }
        String id = r.get("id").asText();
        if (stored instanceof ObjectNode so) {
            r.removeAll();
            r.setAll(so);
        }
        r.put("resourceType", "QuestionnaireResponse");
        r.put("id", id);
        if (!r.has("questionnaire")) {
            r.put("questionnaire", x.questionnaire());
        }
        if (!r.has("status")) {
            r.put("status", "completed");
        }
        r.set("subject", c.patientRef.deepCopy());
        r.put("authored", instant(x.submittedAt()));
        addQuestionText(r.path("item"), QuestionnaireText.of(x.definitionJson()), c.french());
    }

    /** The question text of the answered definition version beside each linkId (linkId and answers are never touched). */
    private static void addQuestionText(JsonNode items, QuestionnaireText q, boolean french) {
        for (JsonNode item : items) {
            if (item instanceof ObjectNode o) {
                String text = q.text(o.path("linkId").asText(), french);
                if (text != null && !o.has("text")) {
                    o.put("text", text);
                }
                addQuestionText(o.path("item"), q, french);
            }
        }
    }

    private static void flag(ObjectNode r, Ctx c, ExportData.Alert a) {
        r.put("status", a.status() == AlertStatus.RESOLVED ? "inactive" : "active");
        ObjectNode flagCode = coded(a.severity().name(), ExportLabels.label(a.severity(), c.french()));
        flagCode.put("text", ExportLabels.colon(ExportLabels.label(a.severity(), c.french()), c.french()) + (c.french() ? a.messageFr() : a.messageEn()));
        r.set("code", flagCode);
        r.set("subject", c.patientRef.deepCopy());
        ObjectNode period = r.putObject("period");
        period.put("start", instant(a.createdAt()));
        if (a.resolvedAt() != null) {
            period.put("end", instant(a.resolvedAt()));
        }
    }

    private static void appointment(ObjectNode r, Ctx c, ExportData.Appointment a) {
        r.put("status", switch (a.status()) {
            case CANCELLED -> "cancelled";
            case COMPLETED -> "fulfilled";
            case NO_SHOW -> "noshow";
            case SCHEDULED, READY, NEEDS_REVIEW -> "booked";
        });
        r.set("appointmentType", coded(a.type().name(), ExportLabels.label(a.type(), c.french())));
        r.putArray("specialty").add(coded(a.specialty().name(), ExportLabels.label(a.specialty(), c.french())));
        r.put("start", instant(a.scheduledAt()));
        r.put("end", instant(a.scheduledAt().plus(a.durationMinutes(), ChronoUnit.MINUTES)));
        r.put("minutesDuration", a.durationMinutes());
        if (a.location() != null && !a.location().isBlank()) {
            r.put("comment", "Location: " + a.location());
        }
        ArrayNode parts = r.putArray("participant");
        ObjectNode pat = parts.addObject();
        pat.set("actor", c.patientRef.deepCopy());
        pat.put("status", "accepted");
        if (a.clinician() != null && !a.clinician().isBlank()) {
            ObjectNode cl = parts.addObject();
            cl.putObject("actor").put("display", a.clinician());
            cl.put("status", "accepted");
        }
    }

    // ---- notes, documents, messages

    private static void note(ObjectNode r, Ctx c, ExportData.Note n) {
        r.put("status", "current");
        r.putArray("category").add(text("clinical-note"));
        r.set("subject", c.patientRef.deepCopy());
        r.put("date", instant(n.notedAt()));
        ObjectNode att = r.putArray("content").addObject().putObject("attachment");
        att.put("contentType", "text/plain");
        att.put("data", Base64.getEncoder().encodeToString(n.body().getBytes(StandardCharsets.UTF_8)));
        att.put("creation", instant(n.notedAt()));
    }

    private static void document(ObjectNode r, Ctx c, ExportData.Doc x) {
        r.put("status", "current");
        r.putArray("category").add(coded(x.category().name(), ExportLabels.label(x.category(), c.french())));
        r.set("subject", c.patientRef.deepCopy());
        r.put("date", instant(x.uploadedAt()));
        // FHIR's attachment.hash is SHA-1; the stored digest is SHA-256, so it travels in the description instead
        r.put("description", "sha256=" + x.sha256());
        ObjectNode att = r.putArray("content").addObject().putObject("attachment");
        att.put("contentType", x.contentType());
        att.put("title", x.title());
        att.put("size", x.sizeBytes());
        att.put("creation", instant(x.uploadedAt()));
        if (x.bytes() != null) {
            att.put("data", Base64.getEncoder().encodeToString(x.bytes()));
        }
    }

    private static void message(ObjectNode r, Ctx c, ExportData.Message m) {
        r.put("status", "completed");
        r.put("sent", instant(m.sentAt()));
        r.set("subject", c.patientRef.deepCopy());
        String team = c.french() ? "Équipe de soins" : "Care team";
        if (m.sender() == MessageSender.PATIENT) {
            r.set("sender", c.patientRef.deepCopy());
            r.putArray("recipient").addObject().put("display", team);
        } else {
            r.putObject("sender").put("display", team); // the staff member's own name is never exported (same rule as the patient link)
            r.putArray("recipient").add(c.patientRef.deepCopy());
        }
        r.putArray("payload").addObject().put("contentString", m.body());
    }
}
