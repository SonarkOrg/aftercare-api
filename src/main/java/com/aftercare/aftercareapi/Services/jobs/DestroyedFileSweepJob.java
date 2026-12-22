package com.aftercare.aftercareapi.Services.jobs;

import com.aftercare.aftercareapi.Services.PatientDestructionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * PRIV-A-10: hourly removal of rows written for a patient file while it was being destroyed. Independent of the retention switches: an
 * administrator already confirmed the destruction of these files.
 */
@Component
@ConditionalOnProperty(name = "aftercare.jobs.enabled", havingValue = "true", matchIfMissing = true)
class DestroyedFileSweepJob {

    private static final String LOCK = "destroyed-file-sweep";
    private static final Logger log = LoggerFactory.getLogger(DestroyedFileSweepJob.class);

    private final JobLockService locks;
    private final PatientDestructionService destructions;

    DestroyedFileSweepJob(JobLockService locks, PatientDestructionService destructions) {
        this.locks = locks;
        this.destructions = destructions;
    }

    @Scheduled(cron = "0 23 * * * *", zone = "${aftercare.timezone:America/Toronto}")
    void run() {
        if (!locks.tryAcquire(LOCK, Duration.ofMinutes(2))) {
            return;
        }
        try {
            destructions.sweepLateRows();
        } catch (RuntimeException e) {
            log.warn("Destroyed-file sweep failed: {}", e.getClass().getSimpleName());
        } finally {
            locks.release(LOCK);
        }
    }
}
