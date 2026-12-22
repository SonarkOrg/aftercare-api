package com.aftercare.aftercareapi.Services.export;

import com.aftercare.aftercareapi.Enums.AlertSeverity;
import com.aftercare.aftercareapi.Enums.AlertStatus;
import com.aftercare.aftercareapi.Enums.AllergySeverity;
import com.aftercare.aftercareapi.Enums.AppointmentStatus;
import com.aftercare.aftercareapi.Enums.AppointmentType;
import com.aftercare.aftercareapi.Enums.DocumentCategory;
import com.aftercare.aftercareapi.Enums.FollowUpStatus;
import com.aftercare.aftercareapi.Enums.Language;
import com.aftercare.aftercareapi.Enums.MessageSender;
import com.aftercare.aftercareapi.Enums.Specialty;
import com.aftercare.aftercareapi.Enums.StaffRole;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * PRIV-A-11: everything one patient export contains, as plain values read inside ONE read-only transaction. The FHIR mapper and
 * the PDF renderer are pure functions of this snapshot (no entity, no session), so they can run after the transaction ends and
 * are tested without a database. Deliberately absent: audit rows, outbox rows, link codes and their hashes, the blind index,
 * duplicate flags, timeline copies, the health-number mask, staff names of message authors and note authors.
 */
public record ExportData(Instant generatedAt, String clinicName, Language language, boolean includeDocuments, Pt patient,
                         List<Contact> contacts, List<Allergy> allergies, List<Medication> medications, List<Procedure> procedures,
                         List<Diagnosis> diagnoses, List<FollowUp> followUps, List<Response> responses, List<Alert> alerts,
                         List<Appointment> appointments, List<Note> notes, List<Doc> documents, List<Message> messages,
                         List<CareMember> careTeam) {

    /** {@code healthNumber} is non-null only when the caller asked for it and holds HEALTH_NUMBER_REVEAL. */
    public record Pt(long id, String firstName, String lastName, LocalDate dateOfBirth, String email, String phone, String gender,
                     String city, String state, String zip, Language preferredLanguage, String healthNumber) {
        @Override
        public String toString() {
            return "Pt[" + id + "]";
        }
    }

    public record Contact(long id, String name, String relationship, String phone, Language language) {
    }

    public record Allergy(long id, String substance, AllergySeverity severity, String reaction) {
    }

    public record Medication(long id, String name, String dose, String frequency, LocalDate startDate) {
    }

    public record Procedure(long id, String name, LocalDate performedOn, String surgeonName) {
    }

    public record Diagnosis(long id, String description, String icd10Code, LocalDate diagnosedOn) {
    }

    public record FollowUp(long id, Specialty specialty, LocalDate dischargeDate, LocalDate endDate, FollowUpStatus status,
                           Instant closedAt) {
    }

    /** A stored FHIR QuestionnaireResponse: a daily check-in ({@code kind = CHECK_IN}) or a pre-appointment intake.
     *  {@code definitionJson} is the Questionnaire (fhirJson) of the exact definition version that was answered, used only for
     *  question texts, units and choice labels; null when unknown (the linkId is then printed). */
    public record Response(long id, Kind kind, Instant submittedAt, String questionnaire, String responseJson,
                           String definitionJson) {
        public enum Kind { CHECK_IN, INTAKE }
    }

    public record Alert(long id, long followUpId, AlertSeverity severity, AlertStatus status, Instant createdAt, Instant resolvedAt,
                        String messageFr, String messageEn) {
    }

    public record Appointment(long id, AppointmentType type, Specialty specialty, Instant scheduledAt, int durationMinutes,
                              AppointmentStatus status, String location, String clinician) {
    }

    public record Note(long id, String body, Instant notedAt) {
    }

    /** {@code bytes} is null unless documents are included. */
    public record Doc(long id, String title, DocumentCategory category, String contentType, long sizeBytes, String sha256,
                      Instant uploadedAt, byte[] bytes) {
    }

    public record Message(long id, MessageSender sender, String body, Instant sentAt) {
    }

    public record CareMember(long id, String name, StaffRole role) {
    }
}
