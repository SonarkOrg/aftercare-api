package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Exceptions.Patients.PatientNotFoundException;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Mappers.PatientMapper;
import com.aftercare.aftercareapi.Models.Dto.FollowUpDTO;
import com.aftercare.aftercareapi.Models.Dto.PageResponse;
import com.aftercare.aftercareapi.Models.Dto.PatientRowDTO;
import com.aftercare.aftercareapi.Models.Address;
import com.aftercare.aftercareapi.Models.ClinicSettings;
import com.aftercare.aftercareapi.Models.Patient;
import com.aftercare.aftercareapi.Models.PatientDTO;
import com.aftercare.aftercareapi.Repositories.*;
import com.aftercare.aftercareapi.Repositories.AppointmentRepository;
import com.aftercare.aftercareapi.Repositories.FollowUpRepository;
import com.aftercare.aftercareapi.Repositories.PatientRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.ContactConsent;
import com.aftercare.aftercareapi.Enums.NotificationChannel;
import com.aftercare.aftercareapi.Enums.Permission;
import com.aftercare.aftercareapi.config.security.CurrentStaff;
import com.aftercare.aftercareapi.Enums.AuditResource;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Objects;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class PatientService {

    private static final Actor CONTACT_CHANGE_ACTOR = new Actor(com.aftercare.aftercareapi.Services.notifications.ContactPreferencesService.CONTACT_CHANGE_SUB, null);
    private static final Logger log = LoggerFactory.getLogger(PatientService.class);

    private final PatientRepository patientRepository;

    private final FollowUpRepository followUpRepository;
    private final AppointmentRepository appointmentRepository;
    private final AlertRepository alertRepository;
    private final FollowUpService followUpService;
    private final AllergyRepository allergyRepository;
    private final MedicationRepository medicationRepository;
    private final PatientProcedureRepository procedureRepository;
    private final DiagnosisRepository diagnosisRepository;
    private final CareNoteRepository noteRepository;
    private final PatientDocumentRepository documentRepository;
    private final EmergencyContactRepository contactRepository;
    private final CareTeamAssignmentRepository careTeamRepository;
    private final PatientMessageRepository messageRepository;
    private final PatientActivityRepository activityRepository;
    private final NotificationOutboxRepository outboxRepository;
    private final PatientDuplicateFlagRepository duplicateFlags;
    private final com.aftercare.aftercareapi.Repositories.CommunicationRegisterRepository communicationRegister;
    private final DuplicateGuard duplicateGuard;
    private final DeskLocks duplicateLocks;
    private final AuditService audit;
    private final ClinicSettingsRepository clinicSettings;
    private final Clock clock;
    private final com.aftercare.aftercareapi.Services.notifications.NotificationService notifications;
    /** PRIV-A-07: the patients an art. 7 restriction hides from the caller's lists. */
    private final RestrictionService restrictions;

    public PatientService(PatientRepository patientRepository, FollowUpRepository followUpRepository,
                          AppointmentRepository appointmentRepository, AlertRepository alertRepository,
                          FollowUpService followUpService, AllergyRepository allergyRepository,
                          MedicationRepository medicationRepository, PatientProcedureRepository procedureRepository,
                          DiagnosisRepository diagnosisRepository, CareNoteRepository noteRepository,
                          PatientDocumentRepository documentRepository, EmergencyContactRepository contactRepository,
                          CareTeamAssignmentRepository careTeamRepository, PatientMessageRepository messageRepository,
                          PatientActivityRepository activityRepository, NotificationOutboxRepository outboxRepository,
                          PatientDuplicateFlagRepository duplicateFlags, DuplicateGuard duplicateGuard,
                          AuditService audit, Clock clock, DeskLocks duplicateLocks, ClinicSettingsRepository clinicSettings,
                          @org.springframework.context.annotation.Lazy com.aftercare.aftercareapi.Services.notifications.NotificationService notifications,
                          com.aftercare.aftercareapi.Repositories.CommunicationRegisterRepository communicationRegister,
                          RestrictionService restrictions) {
        this.restrictions = restrictions;
        this.communicationRegister = communicationRegister;
        this.notifications = notifications;
        this.clinicSettings = clinicSettings;
        this.duplicateLocks = duplicateLocks;
        this.duplicateFlags = duplicateFlags;
        this.duplicateGuard = duplicateGuard;
        this.outboxRepository = outboxRepository;
        this.allergyRepository = allergyRepository;
        this.medicationRepository = medicationRepository;
        this.procedureRepository = procedureRepository;
        this.diagnosisRepository = diagnosisRepository;
        this.noteRepository = noteRepository;
        this.documentRepository = documentRepository;
        this.contactRepository = contactRepository;
        this.careTeamRepository = careTeamRepository;
        this.messageRepository = messageRepository;
        this.activityRepository = activityRepository;
        this.audit = audit;
        this.clock = clock;
        this.patientRepository = patientRepository;
        this.followUpRepository = followUpRepository;
        this.appointmentRepository = appointmentRepository;
        this.alertRepository = alertRepository;
        this.followUpService = followUpService;
    }

    /**
     * One page of patient rows (PRIV-A-03), by last name, first name, id. No contact values; clinical fields only for the page's ids.
     * {@code tokens} (already validated, from {@link NameKeys#queryTokens}) must ALL match as prefixes; empty = the whole directory.
     */
    @Transactional(readOnly = true)
    public PageResponse<PatientRowDTO> listRows(List<String> tokens, int page, int size) {
        org.springframework.data.domain.PageRequest pr = org.springframework.data.domain.PageRequest.of(page, size, ROW_ORDER);
        org.springframework.data.domain.Page<Patient> found = patientRepository.findAll(nameMatches(tokens), pr);
        return new PageResponse<>(rows(shown(found.getContent())), page, size, found.hasNext());
    }

    /** The patients with an ACTIVE follow-up, same order and paging as the directory (CLINICAL_READ is checked by the caller). */
    @Transactional(readOnly = true)
    public PageResponse<PatientRowDTO> listRowsWithActiveFollowUp(int page, int size) {
        org.springframework.data.domain.Slice<Patient> found = patientRepository.findWithActiveFollowUp(
                org.springframework.data.domain.PageRequest.of(page, size, ROW_ORDER_P));
        return new PageResponse<>(rows(shown(found.getContent())), page, size, found.hasNext());
    }

    /** A page without the patients hidden from this caller by an art. 7 restriction (a page may come back shorter). */
    private List<Patient> shown(List<Patient> page) {
        return restrictions.visible(page, Patient::getId, com.aftercare.aftercareapi.Enums.RestrictedSection.DEMOGRAPHICS);
    }

    private static final org.springframework.data.domain.Sort ROW_ORDER_P =
            org.springframework.data.domain.Sort.by("p.lastNameKey", "p.firstNameKey", "p.id");

    /** The rows of exactly these ids (unknown ids are absent), in id order; one page. {@code size} is not a limit here: ids are capped at 100 and the body echoes how many ids were asked. */
    @Transactional(readOnly = true)
    public PageResponse<PatientRowDTO> listRowsByIds(List<Long> ids) {
        List<Patient> found = patientRepository.findAllById(ids).stream().sorted(Comparator.comparing(Patient::getId)).toList();
        return new PageResponse<>(rows(shown(found)), 0, ids.size(), false);
    }

    /** Every token is a prefix of the first key, of the last key or of a part of the tokens column (keys are A-Z and digits only, no LIKE escaping). */
    private static org.springframework.data.jpa.domain.Specification<Patient> nameMatches(List<String> tokens) {
        return (root, query, cb) -> {
            List<jakarta.persistence.criteria.Predicate> all = new ArrayList<>();
            for (String t : tokens) {
                all.add(cb.or(cb.like(root.get("lastNameKey"), t + "%"), cb.like(root.get("firstNameKey"), t + "%"),
                        cb.like(root.get("nameTokens"), "% " + t + "%")));
            }
            return cb.and(all.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };
    }

    private static final org.springframework.data.domain.Sort ROW_ORDER =
            org.springframework.data.domain.Sort.by("lastNameKey", "firstNameKey", "id");

    /** Rows for these patients; the follow-up and alert queries run for their ids only and not at all without CLINICAL_READ. */
    private List<PatientRowDTO> rows(List<Patient> patients) {
        boolean clinical = CurrentStaff.has(Permission.CLINICAL_READ) && !patients.isEmpty();
        List<Long> ids = patients.stream().map(Patient::getId).toList();
        Map<Long, FollowUpDTO> active = clinical ? followUpService.activeByPatient(ids) : Map.of();
        Map<Long, Integer> counts = new HashMap<>();
        if (clinical) {
            for (Object[] row : alertRepository.countUnresolvedByPatientIn(ids)) {
                counts.put((Long) row[0], ((Number) row[1]).intValue());
            }
        }
        boolean withClinical = CurrentStaff.has(Permission.CLINICAL_READ);
        return patients.stream().map(p -> new PatientRowDTO(p.getId(), p.getFirstName(), p.getLastName(), p.getDateOfBirth(),
                p.getContactConsent(), present(p.getEmail()), present(p.getPhone()),
                withClinical ? active.get(p.getId()) : null, withClinical ? counts.getOrDefault(p.getId(), 0) : null)).toList();
    }

    private static boolean present(String s) {
        return s != null && !s.isBlank();
    }

    @Transactional(readOnly = true)
    public PatientDTO getPatientById(Long id) throws PatientNotFoundException {
        Collected collected = collected();
        return patientRepository.findById(id)
                .map(p -> toDto(p, collected))
                .orElseThrow(() -> new PatientNotFoundException());
    }

    /**
     * Registration form: only the two names are required. Blank strings are stored as null. When a date of birth is sent and
     * unless {@code confirmNew}, a possible duplicate answers 409 POSSIBLE_DUPLICATE before any write.
     */
    @Transactional
    public PatientDTO addPatient(PatientDTO patientDTO, boolean confirmNew, Actor actor) {
        normalize(patientDTO);
        Collected collected = collected();
        checkDemographics(patientDTO, collected);
        validateDateOfBirth(patientDTO.getDateOfBirth());
        // The guard needs a birth date to compare (every rule of the spec does, apart from "same phone and same first name",
        // which would fire on every form that repeats a first name and a family phone): without one nothing is checked.
        if (patientDTO.getDateOfBirth() != null) {
            duplicateLocks.lockIdentity(patientDTO.getDateOfBirth()); // serialise the check with the insert
        }
        List<?> duplicates = patientDTO.getDateOfBirth() == null ? List.of()
                : confirmNew
                ? duplicateGuard.possibleDuplicates(patientDTO.getFirstName(), patientDTO.getLastName(),
                        patientDTO.getDateOfBirth(), patientDTO.getPhone())
                : duplicateGuard.failOnPossibleDuplicate(patientDTO.getFirstName(), patientDTO.getLastName(),
                        patientDTO.getDateOfBirth(), patientDTO.getPhone());
        Patient entity = PatientMapper.INSTANCE.patientDTOToEntity(patientDTO);
        // a phone-only file (allowed since 1B) is reached by SMS, as quick create does
        entity.setPreferredChannel(entity.getPhone() != null && entity.getEmail() == null
                ? NotificationChannel.SMS : NotificationChannel.EMAIL);
        entity.setPreferredLanguage(null);
        entity.setContactConsent(ContactConsent.UNKNOWN);
        PatientKeys.apply(entity);
        Patient saved = patientRepository.save(entity);
        audit.recordChange(actor, AuditAction.PATIENT_CREATED, saved.getId(), AuditResource.PATIENT, saved.getId(), "source=form");
        if (!duplicates.isEmpty()) {
            audit.recordChange(actor, AuditAction.DUPLICATE_OVERRIDDEN, saved.getId(), AuditResource.PATIENT, saved.getId(),
                    "kind=NAME_DOB");
        }
        log.info("Created patient with ID {}", saved.getId());
        return toDto(saved, collected);
    }

    /** Trims every text field; blank becomes null; an address with no value at all becomes null. */
    static void normalize(PatientDTO d) {
        d.setFirstName(trimToNull(d.getFirstName()));
        d.setLastName(trimToNull(d.getLastName()));
        d.setEmail(trimToNull(d.getEmail()));
        d.setPhone(trimToNull(d.getPhone()));
        d.setGender(trimToNull(d.getGender()));
        Address a = d.getAddress();
        if (a != null) {
            a.setCity(trimToNull(a.getCity()));
            a.setState(trimToNull(a.getState()));
            a.setZip(trimToNull(a.getZip()));
            if (a.getCity() == null && a.getState() == null && a.getZip() == null) {
                d.setAddress(null);
            }
        }
    }

    private static String trimToNull(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    /** A name that looks like a health number is refused (the scan guard of the web is the first line, this is the backstop). */
    private static void checkDemographics(PatientDTO d, Collected collected) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (HealthNumbers.looksLikeHealthNumber(d.getFirstName())) errors.put("firstName", "looks like a health number");
        if (HealthNumbers.looksLikeHealthNumber(d.getLastName())) errors.put("lastName", "looks like a health number");
        // PRIV-A-17: gender and address are accepted only when the clinic has documented why it collects them (LRSSS art. 13).
        if (d.getGender() != null && !collected.gender()) errors.put("gender", NOT_COLLECTED);
        if (d.getAddress() != null && !collected.address()) errors.put("address", NOT_COLLECTED);
        if (!errors.isEmpty()) {
            throw ApiException.validation(errors);
        }
    }

    static final String NOT_COLLECTED = "is not collected by this clinic";

    /** Which optional demographic fields this clinic collects (clinic switches; both default off). */
    record Collected(boolean gender, boolean address) {
    }

    private Collected collected() {
        return clinicSettings.findById(ClinicSettings.ID)
                .map(c -> new Collected(c.isCollectGender(), c.isCollectAddress()))
                .orElse(new Collected(false, false));
    }

    /** Output mapping: a field the clinic does not collect is never returned, even when an old value is still stored. */
    private static PatientDTO toDto(Patient p, Collected collected) {
        PatientDTO d = PatientMapper.INSTANCE.patientToDTO(p);
        if (!collected.gender()) d.setGender(null);
        if (!collected.address()) d.setAddress(null);
        return d;
    }

    /** Full replace of the demographic fields (including the optional date of birth). Audits the changed field names. */
    @Transactional
    public PatientDTO update(Long id, PatientDTO dto, Actor actor) {
        Patient p = patientRepository.findById(id).orElseThrow(PatientNotFoundException::new);
        normalize(dto);
        Collected collected = collected();
        checkDemographics(dto, collected);
        validateDateOfBirth(dto.getDateOfBirth());
        List<String> changed = new ArrayList<>();
        if (!Objects.equals(p.getFirstName(), dto.getFirstName())) changed.add("firstName");
        if (!Objects.equals(p.getLastName(), dto.getLastName())) changed.add("lastName");
        if (!Objects.equals(p.getEmail(), dto.getEmail())) changed.add("email");
        if (!Objects.equals(p.getPhone(), dto.getPhone())) changed.add("phone");
        // A field the clinic does not collect is neither compared nor written: a value stored earlier stays as it is (no silent erase).
        if (collected.gender() && !Objects.equals(p.getGender(), dto.getGender())) changed.add("gender");
        if (collected.address() && !Objects.equals(p.getAddress(), dto.getAddress())) changed.add("address");
        if (!Objects.equals(p.getDateOfBirth(), dto.getDateOfBirth())) changed.add("dateOfBirth");
        boolean emailChanged = changed.contains("email");
        boolean phoneChanged = changed.contains("phone");
        // PRIV-A-45: what the OLD contact must be told, captured before the values are overwritten
        String oldEmail = p.getEmail();
        String oldPhone = p.getPhone();
        boolean consentWasGranted = p.getContactConsent() == ContactConsent.GRANTED;
        p.setFirstName(dto.getFirstName());
        p.setLastName(dto.getLastName());
        p.setEmail(dto.getEmail());
        p.setPhone(dto.getPhone());
        if (collected.gender()) p.setGender(dto.getGender());
        if (collected.address()) p.setAddress(dto.getAddress());
        p.setDateOfBirth(dto.getDateOfBirth());
        PatientKeys.apply(p);
        // keep the channel reachable when one of the two contacts is removed (a phone-only file is reached by SMS)
        if (p.getEmail() == null && p.getPhone() != null) {
            p.setPreferredChannel(NotificationChannel.SMS);
        } else if (p.getPhone() == null && p.getEmail() != null) {
            p.setPreferredChannel(NotificationChannel.EMAIL);
        }
        Instant stamp = Instant.now(clock);
        if (emailChanged) p.setEmailChangedAt(stamp);
        if (phoneChanged) p.setPhoneChangedAt(stamp);
        if (changed.contains("dateOfBirth")) p.setDobChangedAt(stamp);
        if ((emailChanged || phoneChanged) && p.getContactConsent() == ContactConsent.GRANTED) {
            // Consent was given for the old address/number: it must be re-collected, and queued messages must not go out.
            p.setContactConsent(ContactConsent.UNKNOWN);
            p.setContactConsentUpdatedAt(Instant.now(clock));
            p.setContactConsentUpdatedBySub(CONTACT_CHANGE_ACTOR.sub());
            p.setContactConsentUpdatedByName(CONTACT_CHANGE_ACTOR.name());
            audit.recordChange(CONTACT_CHANGE_ACTOR, AuditAction.CONTACT_PREFERENCES_UPDATED, id, AuditResource.PATIENT, id,
                    "contactConsent");
        }
        patientRepository.saveAndFlush(p);
        if (emailChanged || phoneChanged) {
            Instant now = Instant.now(clock);
            if (emailChanged) outboxRepository.cancelPending(id, NotificationChannel.EMAIL, now);
            if (phoneChanged) outboxRepository.cancelPending(id, NotificationChannel.SMS, now);
            // after the cancel above (it must not take the notice with it): the old e-mail / number learns of the change
            if (consentWasGranted) {
                if (emailChanged) notifications.enqueueContactChangeNotice(id, NotificationChannel.EMAIL, oldEmail, actor);
                if (phoneChanged) notifications.enqueueContactChangeNotice(id, NotificationChannel.SMS, oldPhone, actor);
            }
        }
        if (!changed.isEmpty()) {
            audit.recordChange(actor, AuditAction.PATIENT_UPDATED, id, AuditResource.PATIENT, id, String.join(",", changed));
        }
        log.info("Updated patient with ID {}", id);
        return toDto(p, collected);
    }

    private void validateDateOfBirth(LocalDate dob) {
        if (dob == null) {
            return;
        }
        if (!dob.isBefore(LocalDate.now(clock))) {
            throw ApiException.validation("dateOfBirth", "must be in the past");
        }
        if (dob.isBefore(LocalDate.of(1900, 1, 1))) {
            throw ApiException.validation("dateOfBirth", "must not be before 1900-01-01");
        }
    }

    @Transactional
    public void deletePatientById(Long id, Actor actor) throws PatientNotFoundException {
        if (!patientRepository.existsById(id)) {
            throw new PatientNotFoundException();
        }
        if (followUpRepository.existsByPatientId(id) || appointmentRepository.existsByPatientId(id)) {
            throw ApiException.conflict("PATIENT_HAS_RECORDS", "Patient has follow-ups or appointments and cannot be deleted");
        }
        if (allergyRepository.existsByPatientId(id) || medicationRepository.existsByPatientId(id)
                || procedureRepository.existsByPatientId(id) || diagnosisRepository.existsByPatientId(id)
                || noteRepository.existsByPatientId(id) || documentRepository.existsByPatientId(id)
                || contactRepository.existsByPatientId(id) || careTeamRepository.existsByPatientId(id)
                || messageRepository.existsByPatientId(id)) {
            throw ApiException.conflict("PATIENT_HAS_RECORDS", "Patient has records (notes, documents, messages, medical items, contacts or care team) and cannot be deleted");
        }
        outboxRepository.deleteByPatientId(id);
        duplicateFlags.deleteByPatient(id);
        // PRIV-A-25: the art. 265 register rows are part of the file (no FK, so purge explicitly until A-10 replaces this flow)
        communicationRegister.purgeByPatientId(id);
        restrictions.purgeForPatient(id); // PRIV-A-07: restrictions and overrides are part of the file (no FK)
        patientRepository.deleteById(id);
        patientRepository.flush();
        activityRepository.deleteByPatientId(id);
        audit.recordChange(actor, AuditAction.PATIENT_DELETED, id, AuditResource.PATIENT, id, null);
        log.info("Deleted patient with ID {}", id);
    }
}
