package com.aftercare.aftercareapi.Services.export;

import com.aftercare.aftercareapi.Enums.Language;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Exceptions.Patients.PatientNotFoundException;
import com.aftercare.aftercareapi.Models.*;
import com.aftercare.aftercareapi.Repositories.*;
import com.aftercare.aftercareapi.Services.DocumentStorage;
import com.aftercare.aftercareapi.Services.PhiCrypto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * PRIV-A-11: reads everything one patient export contains inside ONE read-only transaction and returns plain values
 * ({@link ExportData}); nothing here writes, audits or touches the response. The document sizes are summed from the rows BEFORE
 * any bytes are loaded, so an oversized request is refused (409 EXPORT_TOO_LARGE) without reading them.
 */
@Service
public class PatientExportLoader {

    private final PatientRepository patients;
    private final EmergencyContactRepository contacts;
    private final AllergyRepository allergies;
    private final MedicationRepository medications;
    private final PatientProcedureRepository procedures;
    private final DiagnosisRepository diagnoses;
    private final FollowUpRepository followUps;
    private final CheckInRepository checkIns;
    private final AppointmentRepository appointments;
    private final AppointmentIntakeRepository intakes;
    private final AlertRepository alerts;
    private final CareNoteRepository notes;
    private final PatientDocumentRepository documents;
    private final PatientMessageRepository messages;
    private final CareTeamAssignmentRepository careTeam;
    private final ClinicSettingsRepository clinic;
    private final DocumentStorage storage;
    private final PhiCrypto crypto;
    private final Clock clock;
    private final long maxDocumentBytes;

    public PatientExportLoader(PatientRepository patients, EmergencyContactRepository contacts, AllergyRepository allergies,
                               MedicationRepository medications, PatientProcedureRepository procedures, DiagnosisRepository diagnoses,
                               FollowUpRepository followUps, CheckInRepository checkIns, AppointmentRepository appointments,
                               AppointmentIntakeRepository intakes, AlertRepository alerts, CareNoteRepository notes,
                               PatientDocumentRepository documents, PatientMessageRepository messages,
                               CareTeamAssignmentRepository careTeam, ClinicSettingsRepository clinic, DocumentStorage storage,
                               PhiCrypto crypto, Clock clock,
                               @Value("${aftercare.export.max-document-bytes:52428800}") long maxDocumentBytes) {
        this.patients = patients;
        this.contacts = contacts;
        this.allergies = allergies;
        this.medications = medications;
        this.procedures = procedures;
        this.diagnoses = diagnoses;
        this.followUps = followUps;
        this.checkIns = checkIns;
        this.appointments = appointments;
        this.intakes = intakes;
        this.alerts = alerts;
        this.notes = notes;
        this.documents = documents;
        this.messages = messages;
        this.careTeam = careTeam;
        this.clinic = clinic;
        this.storage = storage;
        this.crypto = crypto;
        this.clock = clock;
        this.maxDocumentBytes = maxDocumentBytes;
    }

    /**
     * @param includeHealthNumber decrypt the NAM into the snapshot (the caller already checked HEALTH_NUMBER_REVEAL); a file
     *                            without a number simply has none
     * @throws PatientNotFoundException 404; ApiException 409 EXPORT_TOO_LARGE
     */
    @Transactional(readOnly = true)
    public ExportData load(Long id, boolean includeDocuments, boolean includeHealthNumber) {
        Patient p = patients.findById(id).orElseThrow(PatientNotFoundException::new);
        ClinicSettings settings = clinic.findById(1L).orElse(null);
        Language language = p.getPreferredLanguage() != null ? p.getPreferredLanguage()
                : settings != null && settings.getDefaultLanguage() != null ? settings.getDefaultLanguage() : Language.FR;
        String clinicName = settings != null && settings.getName() != null && !settings.getName().isBlank()
                ? settings.getName() : "Aftercare clinic";

        List<PatientDocument> docRows = documents.findByPatientIdAndDeletedAtIsNullOrderByUploadedAtDescIdDesc(id);
        if (includeDocuments) {
            long total = 0;
            for (PatientDocument d : docRows) {
                total += d.getSizeBytes();
            }
            if (total > maxDocumentBytes) {
                throw ApiException.conflict("EXPORT_TOO_LARGE", "The documents to include are too large to export together",
                        Map.of("maxDocumentBytes", maxDocumentBytes, "documentBytes", total));
            }
        }

        String nam = null;
        if (includeHealthNumber && p.getHealthNumberEnc() != null) {
            nam = crypto.decrypt(p.getHealthNumberEnc(), id);
        }
        Address a = p.getAddress();
        ExportData.Pt pt = new ExportData.Pt(p.getId(), p.getFirstName(), p.getLastName(), p.getDateOfBirth(), p.getEmail(), p.getPhone(),
                p.getGender(), a == null ? null : a.getCity(), a == null ? null : a.getState(), a == null ? null : a.getZip(),
                p.getPreferredLanguage(), nam);

        List<ExportData.Contact> cs = new ArrayList<>();
        for (EmergencyContact c : contacts.findByPatientIdOrderByIdAsc(id)) {
            cs.add(new ExportData.Contact(c.getId(), c.getName(), c.getRelationship(), c.getPhone(), c.getPreferredLanguage()));
        }
        List<ExportData.Allergy> als = new ArrayList<>();
        for (Allergy x : allergies.findByPatientIdAndDeletedAtIsNull(id)) {
            als.add(new ExportData.Allergy(x.getId(), x.getSubstance(), x.getSeverity(), x.getReaction()));
        }
        List<ExportData.Medication> meds = new ArrayList<>();
        for (Medication x : medications.findByPatientIdAndDeletedAtIsNull(id)) {
            meds.add(new ExportData.Medication(x.getId(), x.getName(), x.getDose(), x.getFrequency(), x.getStartDate()));
        }
        List<ExportData.Procedure> procs = new ArrayList<>();
        for (PatientProcedure x : procedures.findActiveWithSurgeon(id)) {
            String surgeon = x.getSurgeonName() != null ? x.getSurgeonName() : x.getSurgeon() == null ? null : x.getSurgeon().getDisplayName();
            procs.add(new ExportData.Procedure(x.getId(), x.getName(), x.getPerformedOn(), surgeon));
        }
        List<ExportData.Diagnosis> dxs = new ArrayList<>();
        for (Diagnosis x : diagnoses.findByPatientIdAndDeletedAtIsNull(id)) {
            dxs.add(new ExportData.Diagnosis(x.getId(), x.getDescription(), x.getIcd10Code(), x.getDiagnosedOn()));
        }
        List<ExportData.FollowUp> fus = new ArrayList<>();
        for (FollowUp x : followUps.findByPatientIdOrderByCreatedAtDescIdDesc(id)) {
            fus.add(new ExportData.FollowUp(x.getId(), x.getSpecialty(), x.getDischargeDate(), x.getEndDate(), x.getStatus(), x.getClosedAt()));
        }
        List<ExportData.Response> responses = new ArrayList<>();
        for (CheckIn c : checkIns.findByFollowUpPatientIdOrderByCheckInDateDescIdDesc(id)) {
            responses.add(new ExportData.Response(c.getId(), ExportData.Response.Kind.CHECK_IN, c.getSubmittedAt(),
                    canonical(c.getQuestionnaireUrl(), c.getQuestionnaireVersion()), c.getResponseJson(),
                    c.getQuestionnaire() == null ? null : c.getQuestionnaire().getFhirJson()));
        }
        List<Appointment> apptRows = appointments.findByPatientId(id);
        List<ExportData.Appointment> aps = new ArrayList<>();
        for (Appointment x : apptRows) {
            aps.add(new ExportData.Appointment(x.getId(), x.getType(), x.getSpecialty(), x.getScheduledAt(), x.getDurationMinutes(),
                    x.getStatus(), x.getLocation(), x.getClinician()));
        }
        if (!apptRows.isEmpty()) {
            Collection<Long> ids = apptRows.stream().map(Appointment::getId).toList();
            for (AppointmentIntake i : intakes.findByAppointmentIdIn(ids)) {
                responses.add(new ExportData.Response(i.getId(), ExportData.Response.Kind.INTAKE, i.getSubmittedAt(),
                        canonical(i.getQuestionnaireUrl(), i.getQuestionnaireVersion()), i.getResponseJson(),
                        i.getQuestionnaire() == null ? null : i.getQuestionnaire().getFhirJson()));
            }
        }
        List<ExportData.Alert> als2 = new ArrayList<>();
        for (Alert x : alerts.findByPatientId(id)) {
            als2.add(new ExportData.Alert(x.getId(), x.getFollowUp().getId(), x.getSeverity(), x.getStatus(), x.getCreatedAt(),
                    x.getResolvedAt(), x.getMessageFr(), x.getMessageEn()));
        }
        List<ExportData.Note> ns = new ArrayList<>();
        for (CareNote x : notes.findByPatientIdAndDeletedAtIsNullOrderByNotedAtAscIdAsc(id)) {
            ns.add(new ExportData.Note(x.getId(), x.getBody(), x.getNotedAt()));
        }
        List<ExportData.Doc> ds = new ArrayList<>();
        for (PatientDocument x : docRows) {
            byte[] bytes = includeDocuments ? storage.load(x.getStorageKey()) : null;
            ds.add(new ExportData.Doc(x.getId(), x.getTitle(), x.getCategory(), x.getContentType(), x.getSizeBytes(), x.getSha256(),
                    x.getUploadedAt(), bytes));
        }
        List<ExportData.Message> ms = new ArrayList<>();
        for (PatientMessage x : messages.findByPatientIdOrderByIdAsc(id)) {
            ms.add(new ExportData.Message(x.getId(), x.getSender(), x.getBody(), x.getCreatedAt()));
        }
        List<ExportData.CareMember> team = new ArrayList<>();
        for (CareTeamAssignment x : careTeam.findByPatientIdWithStaff(id)) {
            team.add(new ExportData.CareMember(x.getId(), x.getStaff().getDisplayName(), x.getRole()));
        }
        return new ExportData(Instant.now(clock), clinicName, language, includeDocuments, pt, cs, als, meds, procs, dxs, fus, responses,
                als2, aps, ns, ds, ms, team);
    }

    private static String canonical(String url, String version) {
        return url == null ? null : version == null ? url : url + "|" + version;
    }
}
