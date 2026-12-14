package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.*;
import com.aftercare.aftercareapi.Enums.AppointmentStatus;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Exceptions.Patients.PatientNotFoundException;
import com.aftercare.aftercareapi.Models.Appointment;
import com.aftercare.aftercareapi.Models.AppointmentIntake;
import com.aftercare.aftercareapi.Models.Dto.AppointmentDTO;
import com.aftercare.aftercareapi.Models.Dto.AppointmentDetailDTO;
import com.aftercare.aftercareapi.Models.Dto.AppointmentMetricsDTO;
import com.aftercare.aftercareapi.Models.Dto.AppointmentWithCodeDTO;
import com.aftercare.aftercareapi.Models.Dto.CardNoteDTO;
import com.aftercare.aftercareapi.Models.Dto.CreateAppointmentRequest;
import com.aftercare.aftercareapi.Models.Dto.IntakeDTO;
import com.aftercare.aftercareapi.Models.Dto.UpdateAppointmentRequest;
import com.aftercare.aftercareapi.Models.Dto.WalkInRequest;
import com.aftercare.aftercareapi.Models.Patient;
import com.aftercare.aftercareapi.Models.QuestionnaireDefinition;
import com.aftercare.aftercareapi.Models.ReadinessFlag;
import com.aftercare.aftercareapi.Questionnaires.ParsedQuestionnaire;
import com.aftercare.aftercareapi.Services.notifications.NotificationTriggers;
import com.aftercare.aftercareapi.config.security.CurrentStaff;
import com.aftercare.aftercareapi.Questionnaires.QuestionnaireRegistry;
import com.aftercare.aftercareapi.Questionnaires.ResponseBuilder;
import com.aftercare.aftercareapi.Questionnaires.ResponseValidator;
import com.aftercare.aftercareapi.Questionnaires.RuleEvaluator;
import com.aftercare.aftercareapi.Questionnaires.RuleHit;
import com.aftercare.aftercareapi.Questionnaires.RuleOutcome;
import com.aftercare.aftercareapi.Questionnaires.ValidatedResponse;
import com.aftercare.aftercareapi.Repositories.AppointmentIntakeRepository;
import com.aftercare.aftercareapi.Repositories.AppointmentRepository;
import com.aftercare.aftercareapi.Repositories.PatientRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class AppointmentService {

    private static final Logger log = LoggerFactory.getLogger(AppointmentService.class);
    private static final Set<AppointmentStatus> OPEN_STATUSES =
            EnumSet.of(AppointmentStatus.SCHEDULED, AppointmentStatus.READY, AppointmentStatus.NEEDS_REVIEW);
    private static final Duration MISSING_WINDOW = Duration.ofHours(48);

    private final AppointmentRepository appointmentRepository;
    private final AppointmentIntakeRepository intakeRepository;
    private final PatientRepository patientRepository;
    private final QuestionnaireRegistry registry;
    private final AccessLinkService accessLinkService;
    private final ActivityService activity;
    private final ActorResolver actors;
    private final ResponseValidator validator;
    private final RuleEvaluator evaluator;
    private final ObjectMapper mapper;
    private final NotificationTriggers triggers;
    private final AuditService audit;
    private final Clock clock;

    private final RestrictionService restrictions;

    public AppointmentService(AppointmentRepository appointmentRepository, AppointmentIntakeRepository intakeRepository,
                              PatientRepository patientRepository, QuestionnaireRegistry registry,
                              AccessLinkService accessLinkService, ActivityService activity, ActorResolver actors,
                              ResponseValidator validator, RuleEvaluator evaluator, ObjectMapper mapper,
                              NotificationTriggers triggers, AuditService audit, Clock clock, RestrictionService restrictions) {
        this.restrictions = restrictions;
        this.triggers = triggers;
        this.audit = audit;
        this.appointmentRepository = appointmentRepository;
        this.intakeRepository = intakeRepository;
        this.patientRepository = patientRepository;
        this.registry = registry;
        this.accessLinkService = accessLinkService;
        this.activity = activity;
        this.actors = actors;
        this.validator = validator;
        this.evaluator = evaluator;
        this.mapper = mapper;
        this.clock = clock;
    }

    /** Open means SCHEDULED, READY or NEEDS_REVIEW (the statuses an arrival can still be recorded or undone for). */
    public static boolean isOpen(AppointmentStatus status) {
        return OPEN_STATUSES.contains(status);
    }

    /**
     * Questionnaire link usable: open status and {@code now} is before the start of the day after the business date of
     * {@code scheduledAt} (a patient who arrives early or late can still answer on the day).
     */
    public static boolean linkUsable(Appointment a, Instant now, ZoneId zone) {
        if (!OPEN_STATUSES.contains(a.getStatus())) {
            return false;
        }
        LocalDate day = a.getScheduledAt().atZone(zone).toLocalDate();
        return now.isBefore(day.plusDays(1).atStartOfDay(zone).toInstant());
    }

    /** The message thread opened through an appointment link: open status and before the start time (the old rule). */
    public static boolean threadOpenViaLink(Appointment a, Instant now) {
        return OPEN_STATUSES.contains(a.getStatus()) && now.isBefore(a.getScheduledAt());
    }

    // ---- staff operations

    @Transactional
    public AppointmentWithCodeDTO create(CreateAppointmentRequest req, String actor) {
        rejectHealthNumberShaped("clinician", req.clinician());
        Patient patient = patientRepository.findById(req.patientId()).orElseThrow(PatientNotFoundException::new);
        Instant now = Instant.now(clock);
        Instant scheduled = toInstant(req.scheduledAt());
        if (!scheduled.isAfter(now)) {
            throw ApiException.validation("scheduledAt", "must be in the future");
        }
        QuestionnaireDefinition def = pick(req.type(), req.specialty());
        Appointment a = appointmentRepository.save(Appointment.builder()
                .patient(patient)
                .type(req.type())
                .specialty(req.specialty())
                .questionnaire(def)
                .scheduledAt(scheduled)
                .durationMinutes(req.durationMinutes())
                .location(blankToNull(req.location()))
                .clinician(blankToNull(req.clinician()))
                .status(AppointmentStatus.SCHEDULED)
                .createdAt(now)
                .createdBy(actor)
                .updatedAt(now)
                .build());
        String code = accessLinkService.issueForAppointment(a, actor);
        // PRIV-A-02: the create and the link it issues, in this transaction
        Actor who = new Actor(actor, actors.nameForSub(actor));
        audit.recordChange(who, AuditAction.APPOINTMENT_CREATED, patient.getId(), AuditResource.APPOINTMENT, a.getId(), null);
        audit.recordChange(who, AuditAction.ACCESS_LINK_ISSUED, patient.getId(), AuditResource.APPOINTMENT, a.getId(),
                "source=create");
        auditCodeShown(who, patient.getId(), a.getId(), code, "source=create");
        recordStaff(a, ActivityKind.APPOINTMENT_CREATED, now, actor,
                Texts.humanize(a.getType()) + " scheduled for " + DATE_TIME.format(toLocal(scheduled)),
                ActivityTexts.appointmentCreated(a.getType(), DATE_TIME.format(toLocal(scheduled))));
        triggers.appointmentCreated(patient.getId(), a.getId());
        log.info("Created appointment {} for patient {}", a.getId(), patient.getId());
        return new AppointmentWithCodeDTO(toDto(a, null, accessLinkService.issuedAtForAppointment(a.getId()), now), codeFor(code));
    }

    @Transactional(readOnly = true)
    public List<AppointmentDTO> list(LocalDate from, LocalDate to, Collection<AppointmentStatus> statuses) {
        LocalDate today = LocalDate.now(clock);
        LocalDate f = from == null ? today : from;
        LocalDate t = to == null ? f : to;
        if (t.isBefore(f)) {
            throw ApiException.validation("to", "must not be before from");
        }
        if (ChronoUnit.DAYS.between(f, t) + 1 > 31) {
            throw ApiException.validation("to", "range must not exceed 31 days");
        }
        List<Appointment> found = inRange(f, t).stream()
                .filter(a -> statuses == null || statuses.isEmpty() || statuses.contains(a.getStatus()))
                .sorted(Comparator.comparing(Appointment::getScheduledAt).thenComparing(Appointment::getId))
                .toList();
        return toDtos(found);
    }

    @Transactional(readOnly = true)
    public AppointmentMetricsDTO metrics(LocalDate from, LocalDate to) {
        LocalDate today = LocalDate.now(clock);
        LocalDate f = from == null ? today : from;
        LocalDate t = to == null ? f : to;
        if (t.isBefore(f)) {
            throw ApiException.validation("to", "must not be before from");
        }
        if (ChronoUnit.DAYS.between(f, t) + 1 > 366) {
            throw ApiException.validation("to", "range must not exceed 366 days");
        }
        List<Appointment> all = inRange(f, t);
        Instant now = Instant.now(clock);
        Map<Long, AppointmentIntake> intakes = intakesByAppointment(all);
        Map<AppointmentStatus, Long> counts = all.stream()
                .collect(Collectors.groupingBy(Appointment::getStatus, Collectors.counting()));
        int total = all.size();
        int cancelled = counts.getOrDefault(AppointmentStatus.CANCELLED, 0L).intValue();
        int completedQ = (int) all.stream()
                .filter(a -> a.getStatus() != AppointmentStatus.CANCELLED && intakes.containsKey(a.getId())).count();
        int missing = (int) all.stream()
                .filter(a -> questionnaireMissing(a, intakes.containsKey(a.getId()), now)).count();
        int arrived = (int) all.stream().filter(a -> a.getArrivedAt() != null
                && (OPEN_STATUSES.contains(a.getStatus()) || a.getStatus() == AppointmentStatus.COMPLETED)).count();
        int walkIns = (int) all.stream().filter(Appointment::isWalkIn).count();
        int denominator = total - cancelled;
        Double rate = denominator == 0 ? null : (double) completedQ / denominator;
        return new AppointmentMetricsDTO(f, t, total,
                counts.getOrDefault(AppointmentStatus.SCHEDULED, 0L).intValue(),
                counts.getOrDefault(AppointmentStatus.READY, 0L).intValue(),
                counts.getOrDefault(AppointmentStatus.NEEDS_REVIEW, 0L).intValue(),
                cancelled,
                counts.getOrDefault(AppointmentStatus.COMPLETED, 0L).intValue(),
                counts.getOrDefault(AppointmentStatus.NO_SHOW, 0L).intValue(),
                completedQ, missing, rate, arrived, walkIns);
    }

    @Transactional(readOnly = true)
    public AppointmentDetailDTO detail(Long id) {
        Appointment a = find(id);
        AppointmentIntake intake = intakeRepository.findByAppointmentId(id).orElse(null);
        Instant now = Instant.now(clock);
        AppointmentDTO dto = toDto(a, intake, accessLinkService.issuedAtForAppointment(id), now);
        // Reception sees that an intake exists and how many flags it has, never the answers or flag texts.
        boolean redacted = !CurrentStaff.has(Permission.CLINICAL_READ);
        return AppointmentDetailDTO.from(dto, a.getArrivedByName(), intake == null || redacted ? null : toIntakeDto(intake), redacted);
    }

    @Transactional(readOnly = true)
    public List<AppointmentDTO> listForPatient(Long patientId) {
        if (!patientRepository.existsById(patientId)) {
            throw new PatientNotFoundException();
        }
        List<Appointment> list = appointmentRepository.findByPatientId(patientId).stream()
                .sorted(Comparator.comparing(Appointment::getScheduledAt).thenComparing(Appointment::getId).reversed())
                .toList();
        return toDtos(list);
    }

    @Transactional
    public AppointmentDTO update(Long id, UpdateAppointmentRequest req, String actor) {
        rejectHealthNumberShaped("clinician", req.clinician());
        Appointment a = find(id);
        if (!OPEN_STATUSES.contains(a.getStatus())) {
            throw ApiException.invalidState("Appointment can no longer be changed");
        }
        boolean hasIntake = intakeRepository.existsByAppointmentId(id);
        boolean typeChanged = req.type() != a.getType();
        boolean specialtyChanged = req.specialty() != a.getSpecialty();
        if (typeChanged && hasIntake) {
            throw ApiException.invalidState("Type cannot change after the questionnaire was submitted");
        }
        Instant now = Instant.now(clock);
        Instant scheduled = toInstant(req.scheduledAt());
        if (!scheduled.equals(a.getScheduledAt()) && !scheduled.isAfter(now)) {
            throw ApiException.validation("scheduledAt", "must be in the future");
        }
        boolean moved = !scheduled.equals(a.getScheduledAt());
        if (moved && a.getArrivedAt() != null
                && !toLocal(scheduled).toLocalDate().equals(toLocal(a.getScheduledAt()).toLocalDate())) {
            // the arrival belongs to its business day: it must not show the patient « Sur place » on another day
            throw ApiException.invalidState("Undo the arrival before moving the appointment to another day");
        }
        if ((typeChanged || specialtyChanged) && !hasIntake) {
            a.setQuestionnaire(pick(req.type(), req.specialty()));
        }
        // field NAMES only, never values
        java.util.List<String> changedFields = new java.util.ArrayList<>();
        if (typeChanged) changedFields.add("type");
        if (specialtyChanged) changedFields.add("specialty");
        if (moved) changedFields.add("scheduledAt");
        if (!java.util.Objects.equals(req.durationMinutes(), a.getDurationMinutes())) changedFields.add("durationMinutes");
        if (!java.util.Objects.equals(blankToNull(req.location()), a.getLocation())) changedFields.add("location");
        if (!java.util.Objects.equals(blankToNull(req.clinician()), a.getClinician())) changedFields.add("clinician");
        a.setType(req.type());
        a.setSpecialty(req.specialty());
        a.setScheduledAt(scheduled);
        a.setDurationMinutes(req.durationMinutes());
        a.setLocation(blankToNull(req.location()));
        a.setClinician(blankToNull(req.clinician()));
        a.setUpdatedAt(now);
        appointmentRepository.saveAndFlush(a);
        audit.recordChange(new Actor(actor, actors.nameForSub(actor)), AuditAction.APPOINTMENT_UPDATED, a.getPatient().getId(),
                AuditResource.APPOINTMENT, a.getId(), changedFields.isEmpty() ? null : "fields=" + String.join(",", changedFields));
        if (moved) {
            recordStaff(a, ActivityKind.APPOINTMENT_RESCHEDULED, now, actor,
                    Texts.humanize(a.getType()) + " moved to " + DATE_TIME.format(toLocal(scheduled)),
                    ActivityTexts.appointmentRescheduled(a.getType(), DATE_TIME.format(toLocal(scheduled))));
        }
        return single(a, now);
    }

    @Transactional
    public void delete(Long id, String actor) {
        Appointment a = find(id);
        if (a.getStatus() != AppointmentStatus.SCHEDULED || intakeRepository.existsByAppointmentId(id)) {
            throw ApiException.invalidState("Appointment cannot be deleted");
        }
        if (a.getArrivedAt() != null) {
            // the patient is at the clinic: deleting would drop them from the arrivals list with no trace but the log
            throw ApiException.invalidState("Undo the arrival before deleting the appointment");
        }
        audit.recordChange(new Actor(actor, actors.nameForSub(actor)), AuditAction.APPOINTMENT_DELETED, a.getPatient().getId(),
                AuditResource.APPOINTMENT, a.getId(), null);
        removeAppointment(a, actor);
    }

    private void removeAppointment(Appointment a, String actor) {
        recordStaff(a, ActivityKind.APPOINTMENT_DELETED, Instant.now(clock), actor,
                Texts.humanize(a.getType()) + " on " + DATE.format(toLocal(a.getScheduledAt())) + " deleted",
                ActivityTexts.appointmentDeleted(a.getType(), DATE.format(toLocal(a.getScheduledAt()))));
        accessLinkService.deleteForAppointment(a.getId());
        appointmentRepository.delete(a);
        appointmentRepository.flush();
        log.info("Deleted appointment {}", a.getId());
    }

    // ---- desk: walk-in, walk-in undo, card note (spec 11.3)

    /**
     * A patient standing at the desk without an appointment: the appointment starts now, is already arrived and, when a
     * questionnaire is active for the pair, gets an access link. Without one it is created with no questionnaire and no
     * link. It never goes through {@link #create} (no "future" rule, no 409) and never triggers the automated notifications.
     * Returns the appointment id; the caller builds the arrivals row.
     */
    @Transactional
    public Long createWalkIn(WalkInRequest req, Actor actor) {
        rejectHealthNumberShaped("clinician", req.clinician());
        Patient patient = patientRepository.findById(req.patientId()).orElseThrow(PatientNotFoundException::new);
        Instant now = Instant.now(clock);
        String actorName = actors.nameForSub(actor.sub());
        QuestionnaireDefinition def = registry.forAppointment(req.type(), req.specialty()).orElse(null);
        Appointment a = appointmentRepository.saveAndFlush(Appointment.builder()
                .patient(patient)
                .type(req.type())
                .specialty(req.specialty())
                .questionnaire(def)
                .scheduledAt(now.truncatedTo(ChronoUnit.MINUTES))
                .durationMinutes(req.durationMinutes() == null ? 30 : req.durationMinutes())
                .clinician(blankToNull(req.clinician()))
                .status(AppointmentStatus.SCHEDULED)
                .walkIn(true)
                .arrivedAt(now)
                .arrivalSource(ArrivalSource.DESK)
                .arrivedBySub(actor.sub())
                .arrivedByName(actorName)
                .createdAt(now)
                .createdBy(actor.sub())
                .updatedAt(now)
                .build());
        if (def != null) {
            accessLinkService.issueForAppointment(a, actor.sub());
            audit.recordChange(actor, AuditAction.ACCESS_LINK_ISSUED, patient.getId(), AuditResource.APPOINTMENT, a.getId(),
                    "source=walk-in");
        }
        activity.record(patient.getId(), ActivityKind.APPOINTMENT_CREATED, now, ActorType.STAFF, actor.sub(), actorName,
                a.getId(), null, "Walk-in · " + Texts.humanize(a.getType()),
                "Sans rendez-vous · " + ActivityTexts.type(a.getType()));
        activity.record(patient.getId(), ActivityKind.APPOINTMENT_ARRIVED, now, ActorType.STAFF, actor.sub(), actorName,
                a.getId(), null, "Arrived at reception", ActivityTexts.appointmentArrived());
        audit.recordChange(actor, AuditAction.APPOINTMENT_ARRIVED, patient.getId(), AuditResource.APPOINTMENT, a.getId(),
                "source=DESK; walk-in");
        log.info("Walk-in appointment {} created for patient {}", a.getId(), patient.getId());
        return a.getId();
    }

    /** Undo of a mistaken walk-in: removed when nothing was submitted, otherwise cancelled. Returns REMOVED or CANCELLED. */
    @Transactional
    public String undoWalkIn(Long id, Actor actor) {
        Appointment a = appointmentRepository.findByIdForUpdate(id).orElseThrow(() -> ApiException.notFound("Appointment not found"));
        Instant now = Instant.now(clock);
        if (!a.isWalkIn() || !OPEN_STATUSES.contains(a.getStatus()) || !isToday(a, now)) {
            throw ApiException.invalidState("Not a walk-in of today");
        }
        boolean removable = a.getStatus() == AppointmentStatus.SCHEDULED && !intakeRepository.existsByAppointmentId(id);
        audit.recordChange(actor, AuditAction.APPOINTMENT_ARRIVAL_UNDONE, a.getPatient().getId(), AuditResource.APPOINTMENT, id,
                removable ? "walk-in; removed" : "walk-in; cancelled");
        if (removable) {
            removeAppointment(a, actor.sub());
            return "REMOVED";
        }
        AppointmentStatus old = a.getStatus();
        a.setStatus(AppointmentStatus.CANCELLED);
        a.setUpdatedAt(now);
        appointmentRepository.saveAndFlush(a);
        recordStatusChange(a, old, now, actor.sub());
        return "CANCELLED";
    }

    /** The billing marker: only on an arrived, open appointment of today; {@code note} null clears it. */
    @Transactional
    public void setCardNote(Long id, CardNote note, Actor actor) {
        Appointment a = appointmentRepository.findByIdForUpdate(id).orElseThrow(() -> ApiException.notFound("Appointment not found"));
        Instant now = Instant.now(clock);
        if (!OPEN_STATUSES.contains(a.getStatus()) || !isToday(a, now) || a.getArrivedAt() == null) {
            throw ApiException.invalidState("A card note can only be set on an arrived appointment of today");
        }
        if (note == null) {
            a.setCardNote(null);
            a.setCardNoteAt(null);
            a.setCardNoteByName(null);
        } else {
            a.setCardNote(note);
            a.setCardNoteAt(now);
            a.setCardNoteByName(actors.nameForSub(actor.sub()));
        }
        a.setUpdatedAt(now);
        appointmentRepository.saveAndFlush(a);
        audit.recordChange(actor, AuditAction.APPOINTMENT_CARD_NOTED, a.getPatient().getId(), AuditResource.APPOINTMENT, id,
                note == null ? "note=cleared" : "note=" + note.name());
    }

    /** POST send-link needs a questionnaire: a walk-in created without one has no link to send. */
    @Transactional(readOnly = true)
    public void requireQuestionnaire(Long id) {
        requireQuestionnaire(find(id));
    }

    private static void requireQuestionnaire(Appointment a) {
        if (a.getQuestionnaire() == null) {
            throw ApiException.invalidState("No questionnaire for this appointment");
        }
    }

    private boolean isToday(Appointment a, Instant now) {
        return a.getScheduledAt().atZone(clock.getZone()).toLocalDate().equals(now.atZone(clock.getZone()).toLocalDate());
    }

    /** A-44: the plaintext link code only leaves the server for callers who may read clinical data; the others send the link. */
    private static String codeFor(String code) {
        return CurrentStaff.has(Permission.CLINICAL_READ) ? code : null;
    }

    /** PRIV-A-44: writes ACCESS_LINK_CODE_SHOWN (resource id = link id) in this transaction when the response will carry the code. */
    private void auditCodeShown(Actor who, Long patientId, Long appointmentId, String code, String detail) {
        if (codeFor(code) != null) {
            accessLinkService.currentLinkId(false, appointmentId).ifPresent(linkId ->
                    audit.recordChange(who, AuditAction.ACCESS_LINK_CODE_SHOWN, patientId, AuditResource.ACCESS_LINK, linkId, detail));
        }
    }

    /** The clinician name is free text: a health number pasted into it must not be stored (spec 3.1.12). */
    private static void rejectHealthNumberShaped(String field, String value) {
        if (HealthNumbers.looksLikeHealthNumber(value)) {
            throw ApiException.validation(field, "looks like a health number");
        }
    }

    @Transactional
    public AppointmentWithCodeDTO regenerateCode(Long id, Actor actor) {
        Appointment a = appointmentRepository.findByIdForUpdate(id).orElseThrow(() -> ApiException.notFound("Appointment not found"));
        Instant now = Instant.now(clock);
        requireQuestionnaire(a);
        if (a.getStatus() != AppointmentStatus.SCHEDULED || !linkUsable(a, now, clock.getZone())) {
            throw ApiException.invalidState("Access link cannot be regenerated");
        }
        String code = accessLinkService.issueForAppointment(a, actor.sub());
        audit.recordChange(actor, AuditAction.ACCESS_LINK_ISSUED, a.getPatient().getId(), AuditResource.APPOINTMENT, a.getId(),
                "source=regenerate");
        auditCodeShown(actor, a.getPatient().getId(), a.getId(), code, "source=regenerate");
        log.info("Regenerated access link for appointment {}", id);
        return new AppointmentWithCodeDTO(single(a, now), codeFor(code));
    }

    /** PRIV-A-44: the web reports that a staff member copied the plaintext code (one audit row per copy). */
    @Transactional
    public void recordCodeCopied(Long id, Actor actor) {
        Appointment a = appointmentRepository.findById(id).orElseThrow(() -> ApiException.notFound("Appointment not found"));
        Long linkId = accessLinkService.currentLinkId(false, a.getId()).orElseThrow(() -> ApiException.notFound("Appointment has no active link"));
        audit.recordChange(actor, AuditAction.ACCESS_LINK_CODE_COPIED, a.getPatient().getId(), AuditResource.ACCESS_LINK, linkId, null);
    }

    @Transactional
    public AppointmentDTO review(Long id, String actor) {
        Appointment a = find(id);
        if (a.getStatus() != AppointmentStatus.NEEDS_REVIEW) {
            throw ApiException.invalidState("Appointment does not need review");
        }
        Instant now = Instant.now(clock);
        a.setStatus(AppointmentStatus.READY);
        a.setReviewedAt(now);
        a.setReviewedBy(actor);
        a.setUpdatedAt(now);
        appointmentRepository.saveAndFlush(a);
        recordStatusChange(a, AppointmentStatus.NEEDS_REVIEW, now, actor);
        return single(a, now);
    }

    @Transactional
    public AppointmentDTO changeStatus(Long id, AppointmentStatus target, String actor) {
        if (target != AppointmentStatus.CANCELLED && target != AppointmentStatus.COMPLETED
                && target != AppointmentStatus.NO_SHOW) {
            throw ApiException.validation("status", "must be CANCELLED, COMPLETED or NO_SHOW");
        }
        Appointment a = find(id);
        if (!OPEN_STATUSES.contains(a.getStatus())) {
            throw ApiException.invalidState("Appointment status can no longer be changed");
        }
        Instant now = Instant.now(clock);
        AppointmentStatus old = a.getStatus();
        a.setStatus(target);
        a.setUpdatedAt(now);
        appointmentRepository.saveAndFlush(a);
        audit.recordChange(new Actor(actor, actors.nameForSub(actor)), AuditAction.APPOINTMENT_STATUS_CHANGED,
                a.getPatient().getId(), AuditResource.APPOINTMENT, a.getId(), "to=" + target.name());
        recordStatusChange(a, old, now, actor);
        return single(a, now);
    }

    // ---- patient intake

    /** Patient submission for a usable appointment link (spec 4.3). */
    @Transactional
    public AppointmentIntake submitIntake(Appointment a, JsonNode body) {
        if (intakeRepository.existsByAppointmentId(a.getId())) {
            throw ApiException.conflict("ALREADY_SUBMITTED", "Already submitted");
        }
        ParsedQuestionnaire q = registry.parsed(a.getQuestionnaire());
        ValidatedResponse validated = validator.validate(q, body);
        return recordIntake(a, q, validated, Instant.now(clock), true);
    }

    /** Seed helper: runs the real validate/evaluate/store pipeline without the link-usability checks. */
    @Transactional
    public AppointmentIntake recordIntakeForSeed(Appointment a, Instant at, Map<String, Object> answers) {
        ParsedQuestionnaire q = registry.parsed(a.getQuestionnaire());
        JsonNode body = ResponseBuilder.build(q, answers, mapper);
        return recordIntake(a, q, validator.validate(q, body), at, false);
    }

    public boolean hasIntake(Long appointmentId) {
        return intakeRepository.existsByAppointmentId(appointmentId);
    }

    private AppointmentIntake recordIntake(Appointment a, ParsedQuestionnaire q, ValidatedResponse validated,
                                           Instant at, boolean enforceStatus) {
        List<RuleHit> hits = evaluator.evaluate(q.rules(), validated).stream()
                .filter(h -> h.outcomeType() == RuleOutcome.NEEDS_REVIEW).toList();
        String json;
        try {
            json = mapper.writeValueAsString(validated.toFhir(q, at, mapper));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize response", e);
        }
        List<ReadinessFlag> flags = new ArrayList<>();
        for (RuleHit h : hits) {
            flags.add(new ReadinessFlag(h.linkId(), h.messageEn(), h.messageFr()));
        }
        AppointmentIntake intake = AppointmentIntake.builder()
                .appointment(a)
                .submittedAt(at)
                .questionnaire(a.getQuestionnaire())
                .questionnaireUrl(q.url())
                .questionnaireVersion(q.version())
                .responseJson(json)
                .flags(flags)
                .build();
        try {
            intake = intakeRepository.saveAndFlush(intake);
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("ALREADY_SUBMITTED", "Already submitted");
        }
        if (enforceStatus && a.getStatus() != AppointmentStatus.SCHEDULED) {
            throw ApiException.invalidState("Appointment can no longer accept a questionnaire");
        }
        a.setStatus(flags.isEmpty() ? AppointmentStatus.READY : AppointmentStatus.NEEDS_REVIEW);
        a.setUpdatedAt(at);
        appointmentRepository.saveAndFlush(a);
        activity.record(a.getPatient().getId(), ActivityKind.APPOINTMENT_INTAKE_SUBMITTED, at, ActorType.PATIENT, null, null,
                a.getId(), null, "Pre-appointment questionnaire submitted (" + flags.size() + (flags.size() == 1 ? " flag)" : " flags)"),
                ActivityTexts.intakeSubmitted(flags.size()));
        log.info("Intake {} recorded for appointment {}: {} flag(s)", intake.getId(), a.getId(), flags.size());
        return intake;
    }

    // ---- helpers

    private static final java.time.format.DateTimeFormatter DATE_TIME = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final java.time.format.DateTimeFormatter DATE = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private void recordStaff(Appointment a, ActivityKind kind, Instant at, String actor, String summary, String summaryFr) {
        activity.record(a.getPatient().getId(), kind, at, ActorType.STAFF, actor, actors.nameForSub(actor), a.getId(), null, summary, summaryFr);
    }

    private void recordStatusChange(Appointment a, AppointmentStatus old, Instant at, String actor) {
        recordStaff(a, ActivityKind.APPOINTMENT_STATUS_CHANGED, at, actor,
                Texts.humanize(a.getType()) + " on " + DATE.format(toLocal(a.getScheduledAt())) + ": "
                        + Texts.humanize(old) + " → " + Texts.humanize(a.getStatus()),
                ActivityTexts.appointmentStatusChanged(a.getType(), DATE.format(toLocal(a.getScheduledAt())), old, a.getStatus()));
    }

    public static boolean questionnaireMissing(Appointment a, boolean hasIntake, Instant now) {
        return a.getQuestionnaire() != null && a.getStatus() == AppointmentStatus.SCHEDULED && !hasIntake
                && !now.isBefore(a.getScheduledAt().minus(MISSING_WINDOW));
    }

    private Instant toInstant(LocalDateTime ldt) {
        ZonedDateTime z = ZonedDateTime.of(ldt, clock.getZone());
        if (!z.toLocalDateTime().equals(ldt)) {
            throw ApiException.validation("scheduledAt", "does not exist in the America/Toronto time zone (daylight saving gap)");
        }
        return z.toInstant();
    }

    private LocalDateTime toLocal(Instant i) {
        return LocalDateTime.ofInstant(i, clock.getZone());
    }

    private QuestionnaireDefinition pick(com.aftercare.aftercareapi.Enums.AppointmentType type,
                                         com.aftercare.aftercareapi.Enums.Specialty specialty) {
        return registry.forAppointment(type, specialty)
                .orElseThrow(() -> ApiException.conflict("NO_ACTIVE_QUESTIONNAIRE", "No active questionnaire for this appointment type"));
    }

    private List<Appointment> inRange(LocalDate from, LocalDate to) {
        Instant start = from.atStartOfDay(clock.getZone()).toInstant();
        Instant end = to.plusDays(1).atStartOfDay(clock.getZone()).toInstant();
        // PRIV-A-07: an appointment of a patient hidden from this caller is neither listed nor counted
        return restrictions.visible(appointmentRepository.findByScheduledAtGreaterThanEqualAndScheduledAtLessThan(start, end),
                a -> a.getPatient().getId(), com.aftercare.aftercareapi.Enums.RestrictedSection.APPOINTMENTS);
    }

    private Map<Long, AppointmentIntake> intakesByAppointment(List<Appointment> list) {
        if (list.isEmpty()) {
            return new HashMap<>();
        }
        return intakeRepository.findByAppointmentIdIn(list.stream().map(Appointment::getId).toList()).stream()
                .collect(Collectors.toMap(i -> i.getAppointment().getId(), Function.identity()));
    }

    private List<AppointmentDTO> toDtos(List<Appointment> list) {
        Instant now = Instant.now(clock);
        Map<Long, AppointmentIntake> intakes = intakesByAppointment(list);
        Map<Long, Instant> issued = accessLinkService.issuedAtForAppointments(list.stream().map(Appointment::getId).toList());
        return list.stream().map(a -> toDto(a, intakes.get(a.getId()), issued.get(a.getId()), now)).toList();
    }

    private AppointmentDTO single(Appointment a, Instant now) {
        return toDto(a, intakeRepository.findByAppointmentId(a.getId()).orElse(null),
                accessLinkService.issuedAtForAppointment(a.getId()), now);
    }

    private AppointmentDTO toDto(Appointment a, AppointmentIntake intake, Instant issuedAt, Instant now) {
        Patient p = a.getPatient();
        QuestionnaireDefinition q = a.getQuestionnaire(); // null for a walk-in created without a questionnaire
        CardNoteDTO cardNote = a.getCardNote() == null ? null
                : new CardNoteDTO(a.getCardNote(), a.getCardNoteAt(), a.getCardNoteByName());
        // The specialty is surgery information: withheld from callers without CLINICAL_READ (as the patient list does for
        // activeFollowUp). Reception still schedules by type; the field is present and null.
        Specialty specialty = CurrentStaff.has(Permission.CLINICAL_READ) ? a.getSpecialty() : null;
        return new AppointmentDTO(a.getId(), p.getId(), p.getFirstName(), p.getLastName(), a.getType(), specialty,
                q == null ? null : q.getId(), q == null ? null : q.getUrl(), q == null ? null : q.getVersion(), toLocal(a.getScheduledAt()), a.getDurationMinutes(),
                a.getLocation(), a.getClinician(), a.getStatus(),
                questionnaireMissing(a, intake != null, now),
                intake == null ? null : intake.getSubmittedAt(),
                intake == null ? 0 : intake.getFlags().size(),
                issuedAt, a.getReviewedAt(), a.getReviewedBy(), a.getCreatedAt(), a.getCreatedBy(), a.getUpdatedAt(),
                a.getArrivedAt(), a.getArrivalSource(), a.isWalkIn(), cardNote);
    }

    private IntakeDTO toIntakeDto(AppointmentIntake i) {
        ParsedQuestionnaire q = registry.parsed(i.getQuestionnaire());
        List<IntakeDTO.Flag> flags = i.getFlags().stream()
                .map(f -> new IntakeDTO.Flag(f.getLinkId(), q.labelEn(f.getLinkId()), q.labelFr(f.getLinkId()), f.getMessageEn(), f.getMessageFr()))
                .toList();
        try {
            return new IntakeDTO(i.getSubmittedAt(), i.getQuestionnaire().getId(), i.getQuestionnaireUrl(),
                    i.getQuestionnaireVersion(), mapper.readTree(i.getResponseJson()), flags);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored response is not valid JSON", e);
        }
    }

    private Appointment find(Long id) {
        return appointmentRepository.findById(id).orElseThrow(() -> ApiException.notFound("Appointment not found"));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
