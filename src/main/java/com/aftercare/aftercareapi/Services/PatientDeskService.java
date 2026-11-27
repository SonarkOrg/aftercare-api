package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Enums.ContactConsent;
import com.aftercare.aftercareapi.Enums.NotificationChannel;
import com.aftercare.aftercareapi.Enums.Permission;
import com.aftercare.aftercareapi.Enums.SharedCardReason;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Models.Dto.QuickPatientRequest;
import com.aftercare.aftercareapi.Models.Dto.QuickPatientResponse;
import com.aftercare.aftercareapi.Models.Patient;
import com.aftercare.aftercareapi.Repositories.PatientRepository;
import com.aftercare.aftercareapi.Services.notifications.Recipients;
import com.aftercare.aftercareapi.config.security.CurrentStaff;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Quick patient creation at the desk (spec 11.3): three fields are enough, an optional card, an optional copy of the
 * contact details of a sibling's file. One transaction: a failure after the insert rolls the patient back. Never logs or
 * audits a number, a name or a contact value.
 */
@Service
public class PatientDeskService {

    private static final Logger log = LoggerFactory.getLogger(PatientDeskService.class);

    private final PatientRepository patients;
    private final DuplicateGuard guard;
    private final HealthCardService cards;
    private final AuditService audit;
    private final DeskLocks locks;
    private final PhiCrypto crypto;
    private final Clock clock;

    public PatientDeskService(PatientRepository patients, DuplicateGuard guard, HealthCardService cards, AuditService audit,
                              DeskLocks locks, PhiCrypto crypto, Clock clock) {
        this.patients = patients;
        this.guard = guard;
        this.cards = cards;
        this.audit = audit;
        this.locks = locks;
        this.crypto = crypto;
        this.clock = clock;
    }

    @Transactional
    public QuickPatientResponse quick(QuickPatientRequest req, Actor actor) {
        if (req == null) {
            throw ApiException.validation(Map.of("firstName", "must not be blank", "lastName", "must not be blank",
                    "dateOfBirth", "is required"));
        }
        String rawNumber = blankToNull(req.healthNumber());
        if (rawNumber != null && !CurrentStaff.has(Permission.HEALTH_CARD_CAPTURE)) {
            throw ApiException.forbidden("FORBIDDEN", "You do not have permission for this action");
        }
        LocalDate today = LocalDate.now(clock);
        Fields f = new Fields();
        String first = f.required("firstName", req.firstName(), 255);
        String last = f.required("lastName", req.lastName(), 255);
        if (first != null && HealthNumbers.looksLikeHealthNumber(first)) f.error("firstName", "looks like a health number");
        if (last != null && HealthNumbers.looksLikeHealthNumber(last)) f.error("lastName", "looks like a health number");
        String phone = f.phone("phone", req.phone(), false);
        String email = blankToNull(req.email());
        if (email != null && (email.length() > 255 || Recipients.email(email).isEmpty())) {
            f.error("email", "must be a well-formed email address");
            email = null;
        }
        LocalDate dob = req.dateOfBirth();
        if (dob == null) {
            f.error("dateOfBirth", "is required");
        } else if (!dob.isBefore(today)) {
            f.error("dateOfBirth", "must be in the past");
        } else if (dob.isBefore(LocalDate.of(1900, 1, 1))) {
            f.error("dateOfBirth", "must not be before 1900-01-01");
        }
        String nam = null;
        if (rawNumber != null) {
            nam = HealthNumbers.normalize(rawNumber);
            if (!HealthNumbers.isValid(nam)) {
                f.error("healthNumber", "must be a valid RAMQ number (4 letters, 8 digits)");
                nam = null;
            }
        }
        YearMonth expiry = null;
        String rawExpiry = blankToNull(req.cardExpiry());
        if (rawExpiry != null) {
            try {
                expiry = HealthCards.parseExpiry(rawExpiry);
            } catch (ApiException e) {
                f.error("cardExpiry", "must be YYYY-MM");
            }
        }
        ContactConsent consent = parseConsent(req.contactConsent(), f);
        Patient source = null;
        if (req.copyContactFrom() != null) {
            source = patients.findById(req.copyContactFrom()).orElse(null);
            if (source == null) {
                f.error("copyContactFrom", "not found");
            }
        }
        String reasonProblem = HealthCardService.sharedReasonProblem(req.sharedCardReason(), dob, today);
        if (reasonProblem != null) {
            f.error("sharedCardReason", reasonProblem);
        }
        f.check();

        // contact: explicit request values win over the copied ones
        boolean copied = source != null;
        String useEmail = email != null ? email : copied ? source.getEmail() : null;
        String usePhone = phone != null ? phone : copied ? source.getPhone() : null;
        var useLanguage = req.preferredLanguage() != null ? req.preferredLanguage() : copied ? source.getPreferredLanguage() : null;
        // The copied consent was given for the source file's contact details: it follows only when every contact value
        // used comes from that file. An e-mail or phone typed here is a new contact nobody consented to (A-45 pattern),
        // so the answer is then the one given here, or UNKNOWN.
        boolean contactOverridden = email != null || phone != null;
        ContactConsent useConsent = consent != null ? consent
                : copied && !contactOverridden ? source.getContactConsent() : ContactConsent.UNKNOWN;

        // guards, before any write, serialised with the write (no unique key on a person or on the blind index)
        locks.lockIdentity(dob);
        if (nam != null) {
            locks.lockNumber(crypto.blindIndex(nam));
        }
        boolean confirmNew = Boolean.TRUE.equals(req.confirmNew());
        boolean overridesDuplicate;
        if (confirmNew) {
            overridesDuplicate = !guard.possibleDuplicates(first, last, dob, usePhone).isEmpty();
        } else {
            guard.failOnPossibleDuplicate(first, last, dob, usePhone);
            overridesDuplicate = false;
        }
        SharedCardReason reason = req.sharedCardReason();
        boolean sharedOverride = false;
        if (nam != null) {
            List<Patient> holders = guard.holders(nam, null);
            if (!holders.isEmpty()) {
                if (reason == null) {
                    throw guard.inUse(holders);
                }
                sharedOverride = true;
            }
        }

        // write
        Instant now = Instant.now(clock);
        Patient p = new Patient();
        p.setFirstName(first);
        p.setLastName(last);
        p.setDateOfBirth(dob);
        p.setEmail(useEmail);
        p.setPhone(usePhone);
        p.setPreferredLanguage(useLanguage);
        p.setPreferredChannel(usePhone != null && useEmail == null ? NotificationChannel.SMS : NotificationChannel.EMAIL);
        p.setContactConsent(useConsent);
        if (useConsent != ContactConsent.UNKNOWN) {
            p.setContactConsentUpdatedAt(now);
            p.setContactConsentUpdatedBySub(actor.sub());
            p.setContactConsentUpdatedByName(actor.name());
        }
        PatientKeys.apply(p);
        p = patients.saveAndFlush(p);
        Long id = p.getId();
        audit.recordChange(actor, AuditAction.PATIENT_CREATED, id, AuditResource.PATIENT, id,
                copied ? "source=desk; copiedContact" : "source=desk");
        if (copied) {
            // the source file's contact details were read and copied: its own access log shows it (never the new id or a value)
            Long sourceId = source.getId();
            audit.recordChange(actor, AuditAction.PATIENT_FILE_VIEWED, sourceId, AuditResource.PATIENT, sourceId,
                    "part=contact; copiedToNewFile");
        }
        if (nam != null) {
            cards.storeNumber(p, nam, HealthCardService.SOURCE_DESK, sharedOverride ? reason : null, actor, now);
            p.setHealthCardSeenAt(now);
            p.setHealthCardSeenBySub(actor.sub());
            audit.recordChange(actor, AuditAction.HEALTH_NUMBER_SET, id, AuditResource.HEALTH_NUMBER, null, "source=desk");
        }
        if (expiry != null) {
            cards.setExpiry(p, expiry, now);
            audit.recordChange(actor, AuditAction.HEALTH_CARD_UPDATED, id, AuditResource.HEALTH_NUMBER, null, "expiry");
        }
        if (useConsent != ContactConsent.UNKNOWN) {
            audit.recordChange(actor, AuditAction.CONTACT_PREFERENCES_UPDATED, id, AuditResource.PATIENT, id,
                    "contactConsent; via=desk");
        }
        if (overridesDuplicate) {
            audit.recordChange(actor, AuditAction.DUPLICATE_OVERRIDDEN, id, AuditResource.PATIENT, id, "kind=NAME_DOB");
        }
        if (sharedOverride) {
            audit.recordChange(actor, AuditAction.DUPLICATE_OVERRIDDEN, id, AuditResource.PATIENT, id,
                    "kind=HEALTH_NUMBER; reason=" + reason.name());
        }
        p = patients.saveAndFlush(p);

        List<String> warnings = new ArrayList<>();
        if (nam != null && !HealthNumbers.consistentWithBirthDate(nam, dob)) {
            warnings.add("CARD_BIRTH_DATE_MISMATCH");
        }
        log.info("Quick patient created id={}", id);
        return new QuickPatientResponse(DeskPatients.toDto(p, today, false), List.copyOf(warnings));
    }

    private static ContactConsent parseConsent(String raw, Fields f) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        if (ContactConsent.GRANTED.name().equals(raw)) return ContactConsent.GRANTED;
        if (ContactConsent.WITHDRAWN.name().equals(raw)) return ContactConsent.WITHDRAWN;
        f.error("contactConsent", "must be GRANTED or WITHDRAWN");
        return null;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
