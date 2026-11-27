package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.ActivityKind;
import com.aftercare.aftercareapi.Enums.ActorType;
import com.aftercare.aftercareapi.Enums.ArrivalSource;
import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Models.Appointment;
import com.aftercare.aftercareapi.Models.AppointmentIntake;
import com.aftercare.aftercareapi.Models.Dto.ArrivalInfoDTO;
import com.aftercare.aftercareapi.Models.Dto.ArrivalRowDTO;
import com.aftercare.aftercareapi.Models.Dto.ArrivalsDTO;
import com.aftercare.aftercareapi.Models.Dto.DeskPatientDTO;
import com.aftercare.aftercareapi.Models.Dto.DeskStateDTO;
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

    public ArrivalService(AppointmentRepository appointments, AppointmentIntakeRepository intakes, ActivityService activity,
                          ActorResolver actors, AuditService audit, Clock clock) {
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
        List<Appointment> found = appointments.findByScheduledAtGreaterThanEqualAndScheduledAtLessThan(start, end).stream()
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
        List<ArrivalRowDTO> rows = found.stream().map(a -> row(a, have.contains(a.getId()), rowToday, now)).toList();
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
                new ArrivalsDTO.Counts(expected, toCheck, arrived, walkIns, closed), rows);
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

    private ArrivalRowDTO rowOf(Appointment a, Instant now) {
        return row(a, intakes.existsByAppointmentId(a.getId()), now.atZone(clock.getZone()).toLocalDate(), now);
    }

    private ArrivalRowDTO row(Appointment a, boolean hasIntake, LocalDate today, Instant now) {
        DeskPatientDTO patient = DeskPatients.toDto(a.getPatient(), today);
        DeskStateDTO desk = DeskStateCalculator.compute(a, hasIntake, patient);
        ArrivalInfoDTO arrival = a.getArrivedAt() == null ? null
                : new ArrivalInfoDTO(a.getArrivedAt(), a.getArrivalSource(), a.getArrivedByName());
        return new ArrivalRowDTO(a.getId(), LocalDateTime.ofInstant(a.getScheduledAt(), clock.getZone()),
                a.getDurationMinutes(), a.getType(), a.getClinician(), a.getLocation(), a.getStatus(), a.isWalkIn(), patient,
                hasIntake ? "RECEIVED" : "MISSING", AppointmentService.linkUsable(a, now, clock.getZone()), arrival, desk,
                null, null);
    }
}
