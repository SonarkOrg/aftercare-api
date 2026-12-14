package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.ActivityKind;
import com.aftercare.aftercareapi.Enums.ActorType;
import com.aftercare.aftercareapi.Enums.ArrivalSource;
import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Models.Appointment;
import com.aftercare.aftercareapi.Models.AppointmentIntake;
import com.aftercare.aftercareapi.Enums.AppointmentType;
import com.aftercare.aftercareapi.Enums.QuestionnairePurpose;
import com.aftercare.aftercareapi.Enums.QuestionnaireStatus;
import com.aftercare.aftercareapi.Enums.Specialty;
import com.aftercare.aftercareapi.Models.Dto.ArrivalInfoDTO;
import com.aftercare.aftercareapi.Models.Dto.ArrivalRowDTO;
import com.aftercare.aftercareapi.Models.Dto.ArrivalsDTO;
import com.aftercare.aftercareapi.Models.Dto.DeskPatientDTO;
import com.aftercare.aftercareapi.Models.Dto.CardNoteDTO;
import com.aftercare.aftercareapi.Models.Dto.DeskStateDTO;
import com.aftercare.aftercareapi.Models.Dto.WalkInOptionDTO;
import com.aftercare.aftercareapi.Models.Patient;
import com.aftercare.aftercareapi.Models.QuestionnaireDefinition;
import com.aftercare.aftercareapi.Repositories.PatientDuplicateFlagRepository;
import com.aftercare.aftercareapi.Repositories.QuestionnaireDefinitionRepository;
import com.aftercare.aftercareapi.Repositories.AppointmentIntakeRepository;
import com.aftercare.aftercareapi.Repositories.AppointmentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Reception arrivals (spec section 5.2-5.4). An arrival is a timestamp on the appointment, never a status. The list is a
 * reception view: no specialty, no intake answers, no flag texts, no health number. Audit of the list view is written by
 * the controller after the read returned; the writes here audit in their own transaction.
 */
@Service
public class ArrivalService {

    private static final Logger log = LoggerFactory.getLogger(ArrivalService.class);

    private final AppointmentRepository appointments;
    private final AppointmentIntakeRepository intakes;
    private final ActivityService activity;
    private final ActorResolver actors;
    private final AuditService audit;
    private final Clock clock;
    private final PatientDuplicateFlagRepository flags;
    private final QuestionnaireDefinitionRepository questionnaires;

    private final RestrictionService restrictions;

    public ArrivalService(AppointmentRepository appointments, AppointmentIntakeRepository intakes, ActivityService activity,
                          ActorResolver actors, AuditService audit, Clock clock, PatientDuplicateFlagRepository flags,
                          QuestionnaireDefinitionRepository questionnaires, RestrictionService restrictions) {
        this.restrictions = restrictions;
        this.flags = flags;
        this.questionnaires = questionnaires;
        this.appointments = appointments;
        this.intakes = intakes;
        this.activity = activity;
        this.actors = actors;
        this.audit = audit;
        this.clock = clock;
    }

    /** One business day (default: today). Two queries: the day's appointments (patient fetched) and their intakes. */
    @Transactional(readOnly = true)
    public ArrivalsDTO list(LocalDate date) {
        LocalDate today = LocalDate.now(clock);
        LocalDate day = date == null ? today : date;
        Instant start = day.atStartOfDay(clock.getZone()).toInstant();
        Instant end = day.plusDays(1).atStartOfDay(clock.getZone()).toInstant();
        // PRIV-A-07: rows of patients hidden from this caller are dropped before anything is counted or related
        List<Appointment> found = restrictions.visible(appointments.findByScheduledAtGreaterThanEqualAndScheduledAtLessThan(start, end),
                        a -> a.getPatient().getId(), com.aftercare.aftercareapi.Enums.RestrictedSection.APPOINTMENTS).stream()
                .sorted(Comparator.comparing(Appointment::getScheduledAt).thenComparing(Appointment::getId))
                .toList();
        Set<Long> withIntake = new HashSet<>();
        if (!found.isEmpty()) {
            withIntake = intakes.findByAppointmentIdIn(found.stream().map(Appointment::getId).toList()).stream()
                    .map(AppointmentIntake::getAppointment).map(Appointment::getId).collect(Collectors.toSet());
        }
        Instant now = Instant.now(clock);
        LocalDate rowToday = today;
        Set<Long> have = withIntake;
        Set<Long> flagged = flaggedPatients(found);
        List<ArrivalRowDTO> rows = found.stream()
                .map(a -> row(a, have.contains(a.getId()), rowToday, now, flagged, relatedTo(a, found)))
                .toList();
        int expected = 0;
        int toCheck = 0;
        int arrived = 0;
        int walkIns = 0;
        int closed = 0;
        for (ArrivalRowDTO r : rows) {
            switch (r.desk().state()) {
                case DeskStateCalculator.GO -> expected++;
                case DeskStateCalculator.CHECK -> {
                    expected++;
                    toCheck++;
                }
                case DeskStateCalculator.ARRIVED -> arrived++;
                default -> closed++;
            }
            if (r.walkIn()) {
                walkIns++;
            }
        }
        return new ArrivalsDTO(day, day.equals(today), LocalDateTime.now(clock),
                new ArrivalsDTO.Counts(expected, toCheck, arrived, walkIns, closed), rows, walkInOptions());
    }

    @Transactional
    public ArrivalRowDTO arrive(Long id, Actor actor) {
        Appointment a = appointments.findByIdForUpdate(id).orElseThrow(() -> ApiException.notFound("Appointment not found"));
        Instant now = Instant.now(clock);
        requireOpenAndToday(a, now);
        if (a.getArrivedAt() == null) {
            a.setArrivedAt(now);
            a.setArrivalSource(ArrivalSource.DESK);
            a.setArrivedBySub(actor.sub());
            a.setArrivedByName(actors.nameForSub(actor.sub()));
            a.setUpdatedAt(now);
            appointments.saveAndFlush(a);
            audit.recordChange(actor, AuditAction.APPOINTMENT_ARRIVED, a.getPatient().getId(), AuditResource.APPOINTMENT,
                    a.getId(), "source=DESK");
            activity.record(a.getPatient().getId(), ActivityKind.APPOINTMENT_ARRIVED, now, ActorType.STAFF, actor.sub(),
                    actors.nameForSub(actor.sub()), a.getId(), null, "Arrived at reception", ActivityTexts.appointmentArrived());
            log.info("Arrival recorded for appointment {}", a.getId());
        }
        return rowOf(a, now);
    }

    @Transactional
    public ArrivalRowDTO undo(Long id, Actor actor) {
        Appointment a = appointments.findByIdForUpdate(id).orElseThrow(() -> ApiException.notFound("Appointment not found"));
        Instant now = Instant.now(clock);
        requireOpenAndToday(a, now);
        if (a.isWalkIn()) {
            throw ApiException.invalidState("Walk-in arrival cannot be undone; undo the walk-in");
        }
        if (a.getArrivedAt() != null) {
            a.setArrivedAt(null);
            a.setArrivalSource(null);
            a.setArrivedBySub(null);
            a.setArrivedByName(null);
            a.setUpdatedAt(now);
            appointments.saveAndFlush(a);
            audit.recordChange(actor, AuditAction.APPOINTMENT_ARRIVAL_UNDONE, a.getPatient().getId(), AuditResource.APPOINTMENT,
                    a.getId(), "source=DESK");
            activity.record(a.getPatient().getId(), ActivityKind.APPOINTMENT_ARRIVAL_UNDONE, now, ActorType.STAFF, actor.sub(),
                    actors.nameForSub(actor.sub()), a.getId(), null, "Arrival undone", ActivityTexts.appointmentArrivalUndone());
            log.info("Arrival undone for appointment {}", a.getId());
        }
        return rowOf(a, now);
    }

    private void requireOpenAndToday(Appointment a, Instant now) {
        if (!AppointmentService.isOpen(a.getStatus())) {
            throw ApiException.invalidState("Appointment is closed");
        }
        LocalDate business = a.getScheduledAt().atZone(clock.getZone()).toLocalDate();
        if (!business.equals(now.atZone(clock.getZone()).toLocalDate())) {
            throw ApiException.invalidState("Arrival can only be recorded on the appointment day");
        }
    }

    /** The row of one appointment as the desk sees it now (used after a walk-in or a card note, in its own read transaction). */
    @Transactional(readOnly = true)
    public ArrivalRowDTO rowFor(Long id) {
        Appointment a = appointments.findById(id).orElseThrow(() -> ApiException.notFound("Appointment not found"));
        return rowOf(a, Instant.now(clock));
    }

    private ArrivalRowDTO rowOf(Appointment a, Instant now) {
        Instant start = a.getScheduledAt().atZone(clock.getZone()).toLocalDate().atStartOfDay(clock.getZone()).toInstant();
        Instant end = a.getScheduledAt().atZone(clock.getZone()).toLocalDate().plusDays(1).atStartOfDay(clock.getZone()).toInstant();
        List<Appointment> day = appointments.findByScheduledAtGreaterThanEqualAndScheduledAtLessThan(start, end);
        return row(a, intakes.existsByAppointmentId(a.getId()), now.atZone(clock.getZone()).toLocalDate(), now,
                flaggedPatients(List.of(a)), relatedTo(a, day));
    }

    private Set<Long> flaggedPatients(List<Appointment> list) {
        List<Long> ids = list.stream().map(a -> a.getPatient().getId()).distinct().toList();
        return new HashSet<>(flags.findPatientIdsWithOpenFlag(ids));
    }

    /**
     * Family arrivals (spec 11.2): for an open appointment, the other open, not arrived appointments of the same day whose
     * patient shares the phone, the e-mail (case-insensitive) or the last name with a start within 60 minutes; at most 4, by
     * time. Computed from rows already loaded; no contact value leaves the server.
     */
    static List<Long> relatedTo(Appointment r, List<Appointment> day) {
        if (!AppointmentService.isOpen(r.getStatus())) {
            return List.of();
        }
        Patient rp = r.getPatient();
        List<Long> out = new ArrayList<>();
        day.stream()
                .sorted(Comparator.comparing(Appointment::getScheduledAt).thenComparing(Appointment::getId))
                .forEach(o -> {
                    if (out.size() >= 4 || o.getId().equals(r.getId()) || o.getArrivedAt() != null
                            || !AppointmentService.isOpen(o.getStatus()) || o.getPatient().getId().equals(rp.getId())) {
                        return;
                    }
                    Patient op = o.getPatient();
                    boolean samePhone = rp.getPhoneRev() != null && rp.getPhoneRev().equals(op.getPhoneRev());
                    boolean sameEmail = rp.getEmail() != null && !rp.getEmail().isBlank() && op.getEmail() != null
                            && rp.getEmail().trim().equalsIgnoreCase(op.getEmail().trim());
                    boolean sameFamilyName = rp.getLastNameKey() != null && rp.getLastNameKey().equals(op.getLastNameKey())
                            && Math.abs(java.time.Duration.between(r.getScheduledAt(), o.getScheduledAt()).toMinutes()) <= 60;
                    if (samePhone || sameEmail || sameFamilyName) {
                        out.add(o.getId());
                    }
                });
        return List.copyOf(out);
    }

    /** The (type, specialty) pairs for which {@code forAppointment} would find an active pre-appointment questionnaire. */
    private List<WalkInOptionDTO> walkInOptions() {
        // one projection query per poll (was findAll() of every definition plus one lazy collection load each)
        Set<AppointmentType> anySpecialty = new java.util.HashSet<>();
        Set<String> exact = new java.util.HashSet<>();
        for (Object[] row : questionnaires.typeSpecialtyPairs(QuestionnaireStatus.ACTIVE, QuestionnairePurpose.PRE_APPOINTMENT)) {
            AppointmentType type = (AppointmentType) row[0];
            Specialty specialty = (Specialty) row[1];
            if (specialty == null) {
                anySpecialty.add(type);
            } else {
                exact.add(type.name() + "|" + specialty.name());
            }
        }
        List<WalkInOptionDTO> out = new ArrayList<>();
        for (AppointmentType type : AppointmentType.values()) {
            for (Specialty specialty : Specialty.values()) {
                if (anySpecialty.contains(type) || exact.contains(type.name() + "|" + specialty.name())) {
                    out.add(new WalkInOptionDTO(type, specialty));
                }
            }
        }
        return out;
    }

    private ArrivalRowDTO row(Appointment a, boolean hasIntake, LocalDate today, Instant now, Set<Long> flagged,
                              List<Long> related) {
        DeskPatientDTO patient = DeskPatients.toDto(a.getPatient(), today, flagged.contains(a.getPatient().getId()));
        DeskStateDTO desk = DeskStateCalculator.compute(a, hasIntake, patient);
        ArrivalInfoDTO arrival = a.getArrivedAt() == null ? null
                : new ArrivalInfoDTO(a.getArrivedAt(), a.getArrivalSource(), a.getArrivedByName());
        CardNoteDTO cardNote = a.getCardNote() == null ? null
                : new CardNoteDTO(a.getCardNote(), a.getCardNoteAt(), a.getCardNoteByName());
        String questionnaire = a.getQuestionnaire() == null ? "NONE" : (hasIntake ? "RECEIVED" : "MISSING");
        return new ArrivalRowDTO(a.getId(), LocalDateTime.ofInstant(a.getScheduledAt(), clock.getZone()),
                a.getDurationMinutes(), a.getType(), a.getClinician(), a.getLocation(), a.getStatus(), a.isWalkIn(), patient,
                questionnaire, a.getQuestionnaire() != null && AppointmentService.linkUsable(a, now, clock.getZone()), arrival, desk,
                null, null, cardNote, related);
    }
}
