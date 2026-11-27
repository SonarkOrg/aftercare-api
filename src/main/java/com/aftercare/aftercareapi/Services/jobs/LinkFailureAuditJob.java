package com.aftercare.aftercareapi.Services.jobs;

import com.aftercare.aftercareapi.Services.AuditService;
import com.aftercare.aftercareapi.Services.PhiCrypto;
import com.aftercare.aftercareapi.config.security.LinkFailureCounter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Hourly flush of the failed patient-link lookups into the audit log (PRIV-A-02): one {@code LINK_LOOKUP_FAILED} row per
 * client key with at least one failure, no patient, detail {@code ip=<16 hex of a keyed hash>; count=<n>}. The address
 * itself, the code and the path are never written. The counters are per instance; the lease only keeps two instances
 * from writing at the same moment, and counts of an instance that did not get the lease stay in memory for the next run.
 */
@Component
public class LinkFailureAuditJob {

    public static final String LOCK = "link-failures";
    static final String HASH_LABEL = "aftercare/audit-ip/v1";
    private static final Logger log = LoggerFactory.getLogger(LinkFailureAuditJob.class);

    private final JobLockService locks;
    private final LinkFailureCounter counter;
    private final AuditService audit;
    private final PhiCrypto crypto;

    public LinkFailureAuditJob(JobLockService locks, LinkFailureCounter counter, AuditService audit, PhiCrypto crypto) {
        this.locks = locks;
        this.counter = counter;
        this.audit = audit;
        this.crypto = crypto;
    }

    /** Writes the rows; returns how many. Public for the test and the scheduler. */
    public int flush() {
        if (!locks.tryAcquire(LOCK, Duration.ofMinutes(2))) {
            return 0;
        }
        Map<String, Integer> drained = counter.drain();
        try {
            if (drained.isEmpty()) {
                return 0;
            }
            Map<String, Integer> byHash = new LinkedHashMap<>();
            for (Map.Entry<String, Integer> e : drained.entrySet()) {
                String key = LinkFailureCounter.OVERFLOW.equals(e.getKey()) ? "overflow"
                        : crypto.keyedHash(HASH_LABEL, e.getKey()).substring(0, 16);
                byHash.merge(key, e.getValue(), Integer::sum);
            }
            audit.recordLinkLookupFailures(byHash);
            log.info("Link failure audit wrote {} rows", byHash.size());
            return byHash.size();
        } catch (RuntimeException e) {
            counter.restore(drained);
            throw e;
        } finally {
            locks.release(LOCK);
        }
    }

    @Component
    @ConditionalOnProperty(name = "aftercare.jobs.enabled", havingValue = "true", matchIfMissing = true)
    static class Schedule {
        private final LinkFailureAuditJob job;

        Schedule(LinkFailureAuditJob job) {
            this.job = job;
        }

        @Scheduled(cron = "0 7 * * * *", zone = "${aftercare.timezone:America/Toronto}")
        void run() {
            try {
                job.flush();
            } catch (RuntimeException e) {
                log.warn("Link failure audit flush failed: {}", e.getClass().getSimpleName());
            }
        }
    }
}
