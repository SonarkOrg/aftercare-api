package com.aftercare.aftercareapi.Services.jobs;

import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.SecuritySignalKind;
import com.aftercare.aftercareapi.Models.SecuritySignal;
import com.aftercare.aftercareapi.Repositories.AuditEventRepository;
import com.aftercare.aftercareapi.Repositories.SecuritySignalRepository;
import com.aftercare.aftercareapi.config.SecuritySignalProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Daily summary of staff activity (PRIV-A-05), read from {@code audit_events} only: for the previous business day, one
 * {@code security_signals} row per staff actor and kind whose daily value passes its threshold. Idempotent per day (unique key on
 * day, kind and actor), so a repeated or concurrent run writes nothing new. Never holds a patient id or free text.
 */
@Component
public class StaffActivitySummaryJob {

    public static final String LOCK = "staff-activity-summary";
    static final List<AuditAction> READ_ACTIONS = List.of(AuditAction.PATIENT_FILE_VIEWED, AuditAction.PATIENT_DATA_VIEWED,
            AuditAction.MESSAGES_VIEWED, AuditAction.PATIENT_LIST_VIEWED, AuditAction.APPOINTMENT_VIEWED);
    private static final int HISTORY_DAYS = 30;
    private static final Logger log = LoggerFactory.getLogger(StaffActivitySummaryJob.class);

    private final JobLockService locks;
    private final AuditEventRepository audit;
    private final SecuritySignalRepository signals;
    private final SecuritySignalProperties props;
    private final Clock clock;

    public StaffActivitySummaryJob(JobLockService locks, AuditEventRepository audit, SecuritySignalRepository signals,
                                   SecuritySignalProperties props, Clock clock) {
        this.locks = locks;
        this.audit = audit;
        this.signals = signals;
        this.props = props;
        this.clock = clock;
    }

    /** Returns the number of signals written (0 when the lease is held elsewhere). */
    public int runOnce() {
        if (!locks.tryAcquire(LOCK, Duration.ofMinutes(10))) {
            return 0;
        }
        try {
            LocalDate day = LocalDate.now(clock).minusDays(1);
            int written = 0;
            List<Object[]> today = audit.distinctPatientsByActor(start(day), start(day.plusDays(1)), READ_ACTIONS);
            Map<String, List<Long>> history = today.isEmpty() ? Map.of() : history(day);
            for (Object[] r : today) {
                String actor = (String) r[0];
                long observed = ((Number) r[2]).longValue();
                long threshold = Math.max(props.distinctPatientsPerDay(), 3 * median(history.getOrDefault(actor, List.of())));
                if (observed > threshold && write(day, SecuritySignalKind.DISTINCT_PATIENTS, actor, (String) r[1], observed, threshold)) {
                    written++;
                }
            }
            for (Object[] r : audit.countByActor(start(day), start(day.plusDays(1)), AuditAction.HEALTH_NUMBER_REVEALED)) {
                long observed = ((Number) r[2]).longValue();
                if (observed > props.revealsPerDay()
                        && write(day, SecuritySignalKind.REVEALS, (String) r[0], (String) r[1], observed, (long) props.revealsPerDay())) {
                    written++;
                }
            }
            for (Object[] r : audit.countByActor(start(day), start(day.plusDays(1)), AuditAction.STAFF_LIMIT_REACHED)) {
                if (write(day, SecuritySignalKind.LIMIT_REACHED, (String) r[0], (String) r[1], ((Number) r[2]).longValue(), null)) {
                    written++;
                }
            }
            log.info("Staff activity summary wrote {} signals", written);
            return written;
        } finally {
            locks.release(LOCK);
        }
    }

    /**
     * Per actor, the distinct-patient counts of each of the 30 days before {@code day} on which the actor read anything
     * (days without activity are NOT zeros: a clinic that is closed on weekends must not lower the median).
     */
    private Map<String, List<Long>> history(LocalDate day) {
        Map<String, List<Long>> out = new HashMap<>();
        for (int i = 1; i <= HISTORY_DAYS; i++) {
            LocalDate d = day.minusDays(i);
            for (Object[] r : audit.distinctPatientsByActor(start(d), start(d.plusDays(1)), READ_ACTIONS)) {
                out.computeIfAbsent((String) r[0], k -> new ArrayList<>()).add(((Number) r[2]).longValue());
            }
        }
        return out;
    }

    /** Median of the values (the two middle ones averaged, rounded down); 0 when there are none. */
    static long median(List<Long> values) {
        if (values.isEmpty()) {
            return 0;
        }
        List<Long> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        int n = sorted.size();
        return n % 2 == 1 ? sorted.get(n / 2) : (sorted.get(n / 2 - 1) + sorted.get(n / 2)) / 2;
    }

    private Instant start(LocalDate d) {
        return d.atStartOfDay(clock.getZone()).toInstant();
    }

    private boolean write(LocalDate day, SecuritySignalKind kind, String actorSub, String actorName, long observed, Long threshold) {
        if (signals.existsBySignalDayAndKindAndActorSub(day, kind, actorSub)) {
            return false;
        }
        try {
            signals.save(new SecuritySignal(day, kind, actorSub, actorName, observed, threshold, Instant.now(clock)));
            return true;
        } catch (DataIntegrityViolationException raced) {
            return false; // another instance wrote it first (unique key)
        }
    }

    @Component
    @ConditionalOnProperty(name = "aftercare.jobs.enabled", havingValue = "true", matchIfMissing = true)
    static class Schedule {
        private final StaffActivitySummaryJob job;

        Schedule(StaffActivitySummaryJob job) {
            this.job = job;
        }

        @Scheduled(cron = "0 40 2 * * *", zone = "${aftercare.timezone:America/Toronto}")
        void run() {
            try {
                job.runOnce();
            } catch (RuntimeException e) {
                log.warn("Staff activity summary failed: {}", e.getClass().getSimpleName());
            }
        }
    }
}
