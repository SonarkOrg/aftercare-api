package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Enums.Permission;
import com.aftercare.aftercareapi.Enums.SharedCardReason;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Exceptions.Patients.PatientNotFoundException;
import com.aftercare.aftercareapi.Models.Dto.CardDTO;
import com.aftercare.aftercareapi.Models.Dto.HealthCardRequest;
import com.aftercare.aftercareapi.Models.Dto.HealthCardResponse;
import com.aftercare.aftercareapi.Models.Patient;
import com.aftercare.aftercareapi.Repositories.AuditEventRepository;
import com.aftercare.aftercareapi.Repositories.PatientRepository;
import com.aftercare.aftercareapi.config.security.CurrentStaff;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The card on a patient file, as the front desk handles it (spec 11.3): attach a number, record the expiry, refresh the
 * "seen" stamp, undo a mistaken attach. Also the one place that writes the number columns (enc, mask, blind index, set
 * fields), used by quick create and the clinical number endpoint. Never logs or audits a number.
 */
@Service
public class HealthCardService {

    public static final String HEALTH_NUMBER_MISMATCH = "HEALTH_NUMBER_MISMATCH";
    public static final String SOURCE_DESK = "DESK";
    public static final String SOURCE_CLINICAL = "CLINICAL";
    private static final Duration UNDO_WINDOW = Duration.ofMinutes(10);
    static final String REPLACED_DETAIL = "source=desk; replaced=parent-card";
    /** DESK-01: the desk confirmed replacing a different number (no number, mask or hash in the detail). */
    static final String CONFIRMED_REPLACE_DETAIL = "replaced; source=desk; confirmed";
    private static final Logger log = LoggerFactory.getLogger(HealthCardService.class);

    private final PatientRepository patients;
    private final PhiCrypto crypto;
    private final AuditService audit;
    private final DuplicateGuard guard;
    private final DeskLocks locks;
    private final AuditEventRepository auditEvents;
    private final Clock clock;

    public HealthCardService(PatientRepository patients, PhiCrypto crypto, AuditService audit, DuplicateGuard guard,
                             DeskLocks locks, AuditEventRepository auditEvents, Clock clock) {
        this.patients = patients;
        this.crypto = crypto;
        this.audit = audit;
        this.guard = guard;
        this.locks = locks;
        this.auditEvents = auditEvents;
        this.clock = clock;
    }

    @Transactional
    public HealthCardResponse put(Long patientId, HealthCardRequest req, Actor actor) {
        String rawNumber = blankToNull(req == null ? null : req.healthNumber());
        String rawExpiry = blankToNull(req == null ? null : req.cardExpiry());
        boolean seenRequested = req != null && Boolean.TRUE.equals(req.seen());
        if (rawNumber == null && rawExpiry == null && !seenRequested) {
            throw ApiException.validation("healthNumber", "healthNumber, cardExpiry or seen is required");
        }
        Map<String, String> errors = new LinkedHashMap<>();
        String normalized = null;
        if (rawNumber != null) {
            normalized = HealthNumbers.normalize(rawNumber);
            if (!HealthNumbers.isValid(normalized)) {
                errors.put("healthNumber", "must be a valid RAMQ number (4 letters, 8 digits)");
            }
        }
        YearMonth expiry = null;
        if (rawExpiry != null) {
            try {
                expiry = HealthCards.parseExpiry(rawExpiry);
            } catch (ApiException e) {
                errors.put("cardExpiry", "must be YYYY-MM");
            }
        }
        if (!errors.isEmpty()) {
            throw ApiException.validation(errors);
        }
        Patient p = patients.findByIdForUpdate(patientId).orElseThrow(PatientNotFoundException::new);
        LocalDate today = LocalDate.now(clock);
        SharedCardReason reason = req.sharedCardReason();
        checkSharedReason(reason, p.getDateOfBirth(), today);

        Instant now = Instant.now(clock);
        List<String> warnings = new ArrayList<>();
        boolean numberAccepted = false;
        if (normalized != null) {
            numberAccepted = true;
            String hash = crypto.blindIndex(normalized);
            // serialise "is it on another file?" with the write, across desks and instances (the index is not unique)
            locks.lockNumber(hash);
            if (p.getHealthNumberEnc() != null) {
                if (sameNumber(p, normalized, hash)) {
                    // a confirmed comparison is a search of this file (the 409 mismatch is audited by the controller)
                    audit.recordChange(actor, AuditAction.PATIENT_SEARCHED, patientId, AuditResource.PATIENT, patientId,
                            "by=HEALTH_NUMBER; check=same");
                } else {
                    boolean infant = p.getHealthNumberSharedReason() == SharedCardReason.PARENT_CARD_CHILD_UNDER_1
                            && HealthNumbers.consistentWithBirthDate(normalized, p.getDateOfBirth())
                            && guard.holders(normalized, p.getId()).isEmpty();
                    boolean confirmed = !infant && Boolean.TRUE.equals(req.confirmReplace());
                    if (!infant && !confirmed) {
                        throw ApiException.conflict(HEALTH_NUMBER_MISMATCH, "A different health number is on file");
                    }
                    if (confirmed) {
                        // DESK-01: another file holding the number still blocks, and a shared reason is not honoured on a replace
                        List<Patient> holders = guard.holders(normalized, p.getId());
                        if (!holders.isEmpty()) {
                            throw guard.inUse(holders);
                        }
                    }
                    storeNumber(p, normalized, SOURCE_DESK, null, actor, now);
                    audit.recordChange(actor, AuditAction.HEALTH_NUMBER_SET, patientId, AuditResource.HEALTH_NUMBER, null,
                            confirmed ? CONFIRMED_REPLACE_DETAIL : REPLACED_DETAIL);
                }
            } else {
                List<Patient> holders = guard.holders(normalized, p.getId());
                if (!holders.isEmpty() && reason == null) {
                    throw guard.inUse(holders);
                }
                storeNumber(p, normalized, SOURCE_DESK, holders.isEmpty() ? null : reason, actor, now);
                audit.recordChange(actor, AuditAction.HEALTH_NUMBER_SET, patientId, AuditResource.HEALTH_NUMBER, null, "source=desk");
                if (!holders.isEmpty()) {
                    audit.recordChange(actor, AuditAction.DUPLICATE_OVERRIDDEN, patientId, AuditResource.PATIENT, patientId,
                            "kind=HEALTH_NUMBER; reason=" + reason.name());
                }
            }
            if (p.getDateOfBirth() != null && !HealthNumbers.consistentWithBirthDate(normalized, p.getDateOfBirth())) {
                warnings.add("CARD_BIRTH_DATE_MISMATCH");
            }
        }
        if (expiry != null && setExpiry(p, expiry, now)) {
            audit.recordChange(actor, AuditAction.HEALTH_CARD_UPDATED, patientId, AuditResource.HEALTH_NUMBER, null, "expiry");
        }
        if (seenRequested || numberAccepted) {
            p.setHealthCardSeenAt(now);
            p.setHealthCardSeenBySub(actor.sub());
        }
        patients.saveAndFlush(p);
        log.info("Health card updated patient={}", patientId);
        return new HealthCardResponse(cardOf(p, today), List.copyOf(warnings));
    }

    /** Desk undo: only a card this caller attached from the desk in the last 10 minutes. */
    @Transactional
    public HealthCardResponse undo(Long patientId, Actor actor) {
        Patient p = patients.findByIdForUpdate(patientId).orElseThrow(PatientNotFoundException::new);
        Instant now = Instant.now(clock);
        boolean allowed = p.getHealthNumberEnc() != null && SOURCE_DESK.equals(p.getHealthNumberSetSource())
                && actor.sub() != null && actor.sub().equals(p.getHealthNumberSetBySub())
                && p.getHealthNumberSetAt() != null && p.getHealthNumberSetAt().isAfter(now.minus(UNDO_WINDOW));
        if (!allowed) {
            throw ApiException.invalidState("Only a card you attached in the last 10 minutes can be removed");
        }
        // an infant-rule replacement removed the parent card that was on file: clearing now would lose it (review p1b)
        if (auditEvents.existsByPatientIdAndActionAndDetailAndOccurredAtGreaterThanEqual(patientId, AuditAction.HEALTH_NUMBER_SET,
                REPLACED_DETAIL, p.getHealthNumberSetAt())) {
            throw ApiException.invalidState("This card replaced the parent card; a clinician can correct the number");
        }
        // DESK-01: the number it replaced is gone by design, so clearing would leave the file without any number
        if (auditEvents.existsByPatientIdAndActionAndDetailAndOccurredAtGreaterThanEqual(patientId, AuditAction.HEALTH_NUMBER_SET,
                CONFIRMED_REPLACE_DETAIL, p.getHealthNumberSetAt())) {
            throw ApiException.invalidState("This card replaced the number on file; a clinician can correct the number");
        }
        clearNumber(p);
        p.setHealthCardSeenAt(null);
        p.setHealthCardSeenBySub(null);
        patients.saveAndFlush(p);
        audit.recordChange(actor, AuditAction.HEALTH_NUMBER_CLEARED, patientId, AuditResource.HEALTH_NUMBER, null, "source=desk-undo");
        log.info("Health card attach undone patient={}", patientId);
        return new HealthCardResponse(cardOf(p, LocalDate.now(clock)), List.of());
    }

    // ---- shared writers

    /** Writes enc (AAD = patient id), the blind index and the set fields. The row must exist. */
    void storeNumber(Patient p, String normalized, String source, SharedCardReason sharedReason, Actor actor, Instant now) {
        p.setHealthNumberEnc(crypto.encrypt(normalized, p.getId()));
        p.setHealthNumberHash(crypto.blindIndex(normalized));
        p.setHealthNumberSharedReason(sharedReason);
        p.setHealthNumberSetAt(now);
        p.setHealthNumberSetBySub(actor.sub());
        p.setHealthNumberSetSource(source);
    }

    /** Clears the number columns and the set fields (not the expiry, not the seen stamps). */
    static void clearNumber(Patient p) {
        p.setHealthNumberEnc(null);
        p.setHealthNumberHash(null);
        p.setHealthNumberSharedReason(null);
        p.setHealthNumberSetAt(null);
        p.setHealthNumberSetBySub(null);
        p.setHealthNumberSetSource(null);
    }

    /** Sets the expiry (source STAFF); true when the value changed. */
    boolean setExpiry(Patient p, YearMonth expiry, Instant now) {
        boolean changed = p.getHealthCardExpiryYear() == null || p.getHealthCardExpiryMonth() == null
                || p.getHealthCardExpiryYear() != expiry.getYear() || p.getHealthCardExpiryMonth() != expiry.getMonthValue();
        p.setHealthCardExpiryYear(expiry.getYear());
        p.setHealthCardExpiryMonth(expiry.getMonthValue());
        p.setHealthCardExpirySource("STAFF");
        p.setHealthCardExpirySetAt(now);
        return changed;
    }

    /**
     * Rules for {@code sharedCardReason} of a caller without CLINICAL_WRITE: OTHER is a 403, PARENT_CARD_CHILD_UNDER_1 only
     * for a child under one year (a 400 on the field otherwise). Callers with CLINICAL_WRITE may send either. Returns the
     * field message of the 400 case, or null when allowed (so quick create can collect it with other field errors).
     */
    static String sharedReasonProblem(SharedCardReason reason, LocalDate dob, LocalDate today) {
        if (reason == null || CurrentStaff.has(Permission.CLINICAL_WRITE)) {
            return null;
        }
        if (reason == SharedCardReason.OTHER) {
            throw ApiException.forbidden("FORBIDDEN", "You do not have permission for this action");
        }
        return dob != null && dob.isAfter(today.minusYears(1)) ? null : "allowed only for a child under one year";
    }

    private static void checkSharedReason(SharedCardReason reason, LocalDate dob, LocalDate today) {
        String problem = sharedReasonProblem(reason, dob, today);
        if (problem != null) {
            throw ApiException.validation("sharedCardReason", problem);
        }
    }

    private boolean sameNumber(Patient p, String normalized, String hash) {
        if (p.getHealthNumberHash() != null) {
            return p.getHealthNumberHash().equals(hash);
        }
        boolean same;
        try {
            same = normalized.equals(crypto.decrypt(p.getHealthNumberEnc(), p.getId()));
        } catch (IllegalStateException e) {
            same = false;
        }
        if (same) {
            p.setHealthNumberHash(hash); // the index of a row that predates the backfill
        }
        return same;
    }

    CardDTO cardOf(Patient p, LocalDate today) {
        return DeskPatients.toDto(p, today).card();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
