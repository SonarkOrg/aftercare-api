package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Exceptions.Patients.PatientNotFoundException;
import com.aftercare.aftercareapi.Models.Dto.DuplicateFlagDTO;
import com.aftercare.aftercareapi.Models.Patient;
import com.aftercare.aftercareapi.Models.PatientDuplicateFlag;
import com.aftercare.aftercareapi.Models.PatientDuplicateFlag.Status;
import com.aftercare.aftercareapi.Repositories.PatientDuplicateFlagRepository;
import com.aftercare.aftercareapi.Repositories.PatientRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Known duplicates: a flag on a pair of files, never a merge (spec 11.3). The pair is stored with the smaller id first.
 * Both audit rows of a change are written in the transaction of the change. The list audit is written by the controller
 * after the read returned (own transaction, so the read transaction never holds a second connection).
 */
@Service
public class DuplicateFlagService {

    static final int LIST_MAX = 200;

    /** The result of {@link #flag}: the flag and whether this call created it (201) or found an OPEN one (200). */
    public record Flagged(DuplicateFlagDTO.Created flag, boolean created) {
    }

    private final PatientDuplicateFlagRepository flags;
    private final PatientRepository patients;
    private final AuditService audit;
    private final Clock clock;

    private final RestrictionService restrictions;

    public DuplicateFlagService(PatientDuplicateFlagRepository flags, PatientRepository patients, AuditService audit, Clock clock,
                                RestrictionService restrictions) {
        this.restrictions = restrictions;
        this.flags = flags;
        this.patients = patients;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public Flagged flag(Long patientId, Long otherPatientId, Actor actor) {
        if (otherPatientId == null) {
            throw ApiException.validation("otherPatientId", "must not be null");
        }
        if (otherPatientId.equals(patientId)) {
            throw ApiException.validation("otherPatientId", "must be another patient");
        }
        Long low = Math.min(patientId, otherPatientId);
        Long high = Math.max(patientId, otherPatientId);
        // row locks in id order: two concurrent flags of one pair serialise instead of creating two OPEN rows
        patients.findByIdForUpdate(low).orElseThrow(PatientNotFoundException::new);
        patients.findByIdForUpdate(high).orElseThrow(PatientNotFoundException::new);
        PatientDuplicateFlag existing = flags.findOpenPair(low, high).orElse(null);
        if (existing != null) {
            return new Flagged(created(existing), false);
        }
        PatientDuplicateFlag saved = flags.save(PatientDuplicateFlag.builder().patientId(low).otherPatientId(high)
                .status(Status.OPEN).flaggedAt(Instant.now(clock)).flaggedBySub(actor.sub()).flaggedByName(actor.name()).build());
        auditBoth(actor, AuditAction.DUPLICATE_FLAGGED, low, high, "other=flagged");
        return new Flagged(created(saved), true);
    }

    /** The other file of a flag that involves {@code patientId} (empty when no such flag), for the restriction guard. */
    @Transactional(readOnly = true)
    public java.util.Optional<Long> otherPatientOf(Long patientId, Long flagId) {
        return flags.findById(flagId)
                .filter(x -> patientId.equals(x.getPatientId()) || patientId.equals(x.getOtherPatientId()))
                .map(x -> patientId.equals(x.getPatientId()) ? x.getOtherPatientId() : x.getPatientId());
    }

    @Transactional
    public void clear(Long patientId, Long flagId, Actor actor) {
        PatientDuplicateFlag f = flags.findById(flagId)
                .filter(x -> patientId.equals(x.getPatientId()) || patientId.equals(x.getOtherPatientId()))
                .orElseThrow(() -> ApiException.notFound("Duplicate flag not found"));
        if (f.getStatus() != Status.OPEN) {
            throw ApiException.invalidState("The flag is already cleared");
        }
        f.setStatus(Status.CLEARED);
        f.setClearedAt(Instant.now(clock));
        f.setClearedBySub(actor.sub());
        f.setClearedByName(actor.name());
        flags.save(f);
        auditBoth(actor, AuditAction.DUPLICATE_FLAG_CLEARED, f.getPatientId(), f.getOtherPatientId(), "other=cleared");
    }

    /** Newest first, at most 200. A flag whose file is gone (no foreign key) is skipped. */
    @Transactional(readOnly = true)
    public List<DuplicateFlagDTO> list(Status status) {
        return toDtos(flags.findByStatusOrderByFlaggedAtDesc(status, PageRequest.of(0, LIST_MAX)));
    }

    /** The flags of ONE patient (the patient file), newest first; 404 for an unknown patient. */
    @Transactional(readOnly = true)
    public List<DuplicateFlagDTO> listOf(Long patientId, Status status) {
        if (!patients.existsById(patientId)) {
            throw new com.aftercare.aftercareapi.Exceptions.Patients.PatientNotFoundException();
        }
        return toDtos(flags.findOfPatient(patientId, status, PageRequest.of(0, LIST_MAX)));
    }

    private List<DuplicateFlagDTO> toDtos(List<PatientDuplicateFlag> rows) {
        Set<Long> ids = new LinkedHashSet<>();
        for (PatientDuplicateFlag f : rows) {
            ids.add(f.getPatientId());
            ids.add(f.getOtherPatientId());
        }
        Map<Long, Patient> byId = new HashMap<>();
        for (Patient p : patients.findAllById(ids)) {
            byId.put(p.getId(), p);
        }
        Set<Long> open = Set.copyOf(flags.findPatientIdsWithOpenFlag(ids));
        LocalDate today = LocalDate.now(clock);
        Set<Long> hidden = restrictions.hiddenPatientIds(ids, com.aftercare.aftercareapi.Enums.RestrictedSection.DEMOGRAPHICS);
        return rows.stream()
                .filter(f -> byId.containsKey(f.getPatientId()) && byId.containsKey(f.getOtherPatientId()))
                .filter(f -> !hidden.contains(f.getPatientId()) && !hidden.contains(f.getOtherPatientId()))
                .map(f -> new DuplicateFlagDTO(f.getId(),
                        DeskPatients.toDto(byId.get(f.getPatientId()), today, open.contains(f.getPatientId())),
                        DeskPatients.toDto(byId.get(f.getOtherPatientId()), today, open.contains(f.getOtherPatientId())),
                        f.getFlaggedAt(), f.getFlaggedByName()))
                .toList();
    }

    /** The patient ids on the pairs of a list, for the controller's list audit. */
    public static Set<Long> patientIds(List<DuplicateFlagDTO> list) {
        Set<Long> ids = new LinkedHashSet<>();
        for (DuplicateFlagDTO d : list) {
            ids.add(d.a().id());
            ids.add(d.b().id());
        }
        return ids;
    }

    private void auditBoth(Actor actor, AuditAction action, Long a, Long b, String detail) {
        audit.recordChange(actor, action, a, AuditResource.PATIENT, a, detail);
        audit.recordChange(actor, action, b, AuditResource.PATIENT, b, detail);
    }

    private static DuplicateFlagDTO.Created created(PatientDuplicateFlag f) {
        return new DuplicateFlagDTO.Created(f.getId(), f.getPatientId(), f.getOtherPatientId(), f.getFlaggedAt());
    }
}
