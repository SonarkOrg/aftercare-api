package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.AppointmentStatus;
import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Enums.DestructionReason;
import com.aftercare.aftercareapi.Enums.FollowUpStatus;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Exceptions.Patients.PatientNotFoundException;
import com.aftercare.aftercareapi.Models.Dto.DestroyRequest;
import com.aftercare.aftercareapi.Models.Dto.DestructionPreviewDTO;
import com.aftercare.aftercareapi.Models.Dto.DestructionRecordDTO;
import com.aftercare.aftercareapi.Models.Dto.DestructionResultDTO;
import com.aftercare.aftercareapi.Models.PatientDestruction;
import com.aftercare.aftercareapi.Repositories.PatientDestructionRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * PRIV-A-10: destroys a whole patient file in ONE transaction (LRSSS art. 111, r.2 art. 12-14) and keeps a proof of destruction with counts
 * only. Audit rows that name the patient stay until the audit period (a security record). Nothing here logs a name, note text or file name.
 */
@Service
public class PatientDestructionService {

    private static final Logger log = LoggerFactory.getLogger(PatientDestructionService.class);
    private static final List<String> MEDICAL = List.of("Allergy", "Medication", "PatientProcedure", "Diagnosis");

    private final PatientDestructionRepository destructions;
    private final DocumentStorage storage;
    private final AuditService audit;
    private final Clock clock;
    @PersistenceContext
    private EntityManager em;

    public PatientDestructionService(PatientDestructionRepository destructions, DocumentStorage storage, AuditService audit, Clock clock) {
        this.destructions = destructions;
        this.storage = storage;
        this.audit = audit;
        this.clock = clock;
    }

    /** Parses the body before any lookup (a bad body is a 400 whether or not the file exists). */
    public static DestructionReason parseReason(DestroyRequest req) {
        Map<String, String> errors = new LinkedHashMap<>();
        DestructionReason reason = null;
        String raw = req == null ? null : req.reason();
        if (raw == null || raw.isBlank()) {
            errors.put("reason", "must not be blank");
        } else {
            try {
                reason = DestructionReason.valueOf(raw.trim());
            } catch (IllegalArgumentException e) {
                errors.put("reason", "must be one of " + String.join(", ", java.util.Arrays.stream(DestructionReason.values()).map(Enum::name).toList()));
            }
        }
        if (req == null || req.confirmLastName() == null || req.confirmLastName().isBlank()) {
            errors.put("confirmLastName", "must not be blank");
        } else if (req.confirmLastName().length() > 255) {
            errors.put("confirmLastName", "must be at most 255 characters");
        }
        if (!errors.isEmpty()) {
            throw ApiException.validation(errors);
        }
        return reason;
    }

    @Transactional(readOnly = true)
    public DestructionPreviewDTO preview(Long id) {
        requireExists(id);
        Instant now = Instant.now(clock);
        long active = single("select count(f) from FollowUp f where f.patient.id = :id and f.status = :s", id, "s", FollowUpStatus.ACTIVE);
        long future = em.createQuery("select count(a) from Appointment a where a.patient.id = :id and a.scheduledAt > :now and a.status in :open", Long.class)
                .setParameter("id", id).setParameter("now", now).setParameter("open", openStatuses()).getSingleResult();
        return new DestructionPreviewDTO(id, counts(id), new DestructionPreviewDTO.OpenItems(active, future));
    }

    @Transactional
    public DestructionResultDTO destroy(Long id, DestructionReason reason, String confirmLastName, Actor actor) {
        // Native FOR UPDATE: Hibernate's PESSIMISTIC_WRITE is FOR NO KEY UPDATE on Postgres, which lets a child insert (FK) slip in.
        // A second destroy waits here, then finds no row; a pending child insert commits first and is deleted below.
        if (em.createNativeQuery("select id from patients where id = :id for update").setParameter("id", id).getResultList().isEmpty()) {
            throw new PatientNotFoundException();
        }
        com.aftercare.aftercareapi.Models.Patient p = em.find(com.aftercare.aftercareapi.Models.Patient.class, id);
        if (p == null) {
            throw new PatientNotFoundException();
        }
        // never echo the stored name: the message is fixed
        if (!sameName(confirmLastName, p.getLastName())) {
            throw ApiException.validation("confirmLastName", "does not match");
        }
        Instant now = Instant.now(clock);
        long active = single("select count(f) from FollowUp f where f.patient.id = :id and f.status = :s", id, "s", FollowUpStatus.ACTIVE);
        long future = em.createQuery("select count(a) from Appointment a where a.patient.id = :id and a.scheduledAt > :now and a.status in :open", Long.class)
                .setParameter("id", id).setParameter("now", now).setParameter("open", openStatuses()).getSingleResult();
        if (active > 0 || future > 0) {
            throw ApiException.conflict("PATIENT_HAS_OPEN_CARE", "Close the active follow-up and future appointments first");
        }
        Map<String, Long> counts = counts(id);

        // children first (FKs), the order also puts the messages before the documents
        update("delete from Alert x where x.patient.id = :id", id);
        update("delete from CheckIn x where x.followUp.id in (select f.id from FollowUp f where f.patient.id = :id)", id);
        update("delete from PatientAccessLink l where l.followUp.id in (select f.id from FollowUp f where f.patient.id = :id) "
                + "or l.appointment.id in (select a.id from Appointment a where a.patient.id = :id)", id);
        // the flags are an element collection: a bulk delete of the owner does not remove them
        em.createNativeQuery("delete from appointment_intake_flags where intake_id in (select i.id from appointment_intakes i "
                + "join appointments a on a.id = i.appointment_id where a.patient_id = :id)").setParameter("id", id).executeUpdate();
        update("delete from AppointmentIntake i where i.appointment.id in (select a.id from Appointment a where a.patient.id = :id)", id);
        update("delete from Appointment a where a.patient.id = :id", id);
        update("delete from FollowUp f where f.patient.id = :id", id);
        update("delete from CareNote n where n.patient.id = :id", id);
        for (String entity : MEDICAL) {
            update("delete from " + entity + " i where i.patient.id = :id", id);
        }
        update("delete from PatientMessage m where m.patient.id = :id", id);
        List<String> keys = em.createQuery("select d.storageKey from PatientDocument d where d.patient.id = :id", String.class)
                .setParameter("id", id).getResultList();
        update("delete from PatientDocument d where d.patient.id = :id", id);
        em.flush();
        for (String key : keys) {
            storage.delete(key); // a failure here rolls the whole destruction back
        }
        update("delete from EmergencyContact c where c.patient.id = :id", id);
        update("delete from CareTeamAssignment c where c.patient.id = :id", id);
        update("delete from NotificationOutbox n where n.patientId = :id", id);
        update("delete from PatientActivity a where a.patientId = :id", id);
        update("delete from PatientDuplicateFlag f where f.patientId = :id or f.otherPatientId = :id", id);
        update("delete from CommunicationRegisterEntry e where e.patientId = :id", id);
        update("delete from PatientRestrictionOverride o where o.patientId = :id", id);
        update("delete from PatientAccessRestriction r where r.patientId = :id", id);
        update("delete from Patient p where p.id = :id", id);
        em.flush();
        em.clear();

        PatientDestruction row = new PatientDestruction();
        row.setPatientId(id);
        row.setDestroyedAt(now);
        row.setDestroyedBySub(actor.sub());
        row.setDestroyedByName(actor.name());
        row.setReason(reason.name());
        row.setCounts(detail(counts));
        row = destructions.saveAndFlush(row);
        audit.recordChange(actor, AuditAction.PATIENT_FILE_DESTROYED, id, AuditResource.PATIENT, id, "reason=" + reason.name());
        log.info("Destroyed patient file {} ({}): {}", id, reason.name(), row.getCounts());
        return new DestructionResultDTO(row.getId(), now, counts);
    }

    @Transactional(readOnly = true)
    public List<DestructionRecordDTO> list() {
        return destructions.findAllByOrderByDestroyedAtDescIdDesc(PageRequest.of(0, 500)).stream()
                .map(d -> new DestructionRecordDTO(d.getId(), d.getPatientId(), d.getDestroyedAt(), d.getDestroyedByName(), d.getReason(), parseCounts(d.getCounts())))
                .toList();
    }

    /**
     * Tables without a foreign key to {@code patients} can receive a row from a request that was still open while the file was destroyed.
     * Deletes such late rows, only for files that have a proof of destruction and no longer exist. Returns how many.
     */
    @Transactional
    public int sweepLateRows() {
        int n = 0;
        for (String[] t : new String[][]{{"patient_restriction_overrides", "patient_id"}, {"patient_access_restrictions", "patient_id"},
                {"patient_activity", "patient_id"}, {"notification_outbox", "patient_id"}, {"communication_register", "patient_id"},
                {"patient_duplicate_flags", "patient_id"}, {"patient_duplicate_flags", "other_patient_id"}}) {
            n += em.createNativeQuery("delete from " + t[0] + " where " + t[1] + " in (select d.patient_id from patient_destructions d "
                    + "where not exists (select 1 from patients p where p.id = d.patient_id))").executeUpdate();
        }
        if (n > 0) {
            log.info("Destroyed-file sweep removed {} late rows", n);
        }
        return n;
    }

    // ---- helpers

    /** Accents, case and separators are ignored; a stored name without any letter key is compared as typed. */
    private static boolean sameName(String typed, String stored) {
        String key = NameKeys.of(stored);
        return key != null ? key.equals(NameKeys.of(typed)) : stored != null && stored.trim().equalsIgnoreCase(typed.trim());
    }

    private void requireExists(Long id) {
        if (em.find(com.aftercare.aftercareapi.Models.Patient.class, id) == null) {
            throw new PatientNotFoundException();
        }
    }

    private static List<AppointmentStatus> openStatuses() {
        return List.of(AppointmentStatus.SCHEDULED, AppointmentStatus.READY, AppointmentStatus.NEEDS_REVIEW);
    }

    private long single(String jpql, Long id, String extraName, Object extra) {
        return em.createQuery(jpql, Long.class).setParameter("id", id).setParameter(extraName, extra).getSingleResult();
    }

    private long one(String jpql, Long id) {
        return em.createQuery(jpql, Long.class).setParameter("id", id).getSingleResult();
    }

    private void update(String jpql, Long id) {
        em.createQuery(jpql).setParameter("id", id).executeUpdate();
    }

    private Map<String, Long> counts(Long id) {
        Map<String, Long> c = new LinkedHashMap<>();
        c.put("followUps", one("select count(f) from FollowUp f where f.patient.id = :id", id));
        c.put("checkIns", one("select count(x) from CheckIn x where x.followUp.id in (select f.id from FollowUp f where f.patient.id = :id)", id));
        c.put("alerts", one("select count(x) from Alert x where x.patient.id = :id", id));
        c.put("appointments", one("select count(a) from Appointment a where a.patient.id = :id", id));
        c.put("intakes", one("select count(i) from AppointmentIntake i where i.appointment.id in (select a.id from Appointment a where a.patient.id = :id)", id));
        c.put("notes", one("select count(n) from CareNote n where n.patient.id = :id", id));
        long medical = 0;
        for (String entity : MEDICAL) {
            medical += one("select count(i) from " + entity + " i where i.patient.id = :id", id);
        }
        c.put("medicalItems", medical);
        c.put("documents", one("select count(d) from PatientDocument d where d.patient.id = :id", id));
        c.put("messages", one("select count(m) from PatientMessage m where m.patient.id = :id", id));
        c.put("contacts", one("select count(x) from EmergencyContact x where x.patient.id = :id", id));
        c.put("careTeam", one("select count(x) from CareTeamAssignment x where x.patient.id = :id", id));
        c.put("notifications", one("select count(n) from NotificationOutbox n where n.patientId = :id", id));
        c.put("accessLinks", one("select count(l) from PatientAccessLink l where l.followUp.id in (select f.id from FollowUp f where f.patient.id = :id) "
                + "or l.appointment.id in (select a.id from Appointment a where a.patient.id = :id)", id));
        c.put("duplicateFlags", one("select count(f) from PatientDuplicateFlag f where f.patientId = :id or f.otherPatientId = :id", id));
        c.put("communications", one("select count(e) from CommunicationRegisterEntry e where e.patientId = :id", id));
        c.put("restrictions", one("select count(r) from PatientAccessRestriction r where r.patientId = :id", id)
                + one("select count(o) from PatientRestrictionOverride o where o.patientId = :id", id));
        return c;
    }

    /** Reads the stored {@code key=value,…} text back; the inverse of {@link #detail}. */
    static Map<String, Long> parseCounts(String stored) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String pair : stored.split(",")) {
            int eq = pair.indexOf('=');
            if (eq > 0) counts.put(pair.substring(0, eq), Long.valueOf(pair.substring(eq + 1)));
        }
        return counts;
    }

    public static String detail(Map<String, Long> counts) {
        StringBuilder sb = new StringBuilder();
        counts.forEach((k, v) -> sb.append(sb.length() == 0 ? "" : ",").append(k).append('=').append(v));
        return sb.toString();
    }
}
