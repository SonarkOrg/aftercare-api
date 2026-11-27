package com.aftercare.aftercareapi.Services.jobs;

import com.aftercare.aftercareapi.Models.Patient;
import com.aftercare.aftercareapi.Repositories.PatientRepository;
import com.aftercare.aftercareapi.Services.HealthNumbers;
import com.aftercare.aftercareapi.Services.NameKeys;
import com.aftercare.aftercareapi.Services.PhiCrypto;
import com.aftercare.aftercareapi.Services.PhoneKeys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.List;
import java.util.function.Function;

/**
 * Fills the phase 1B search columns of rows that predate them: name keys and tokens, the reversed phone, and the keyed blind
 * index of the encrypted health number. Runs in every profile after the seeder; idempotent; pages of 200, one transaction
 * per page; a row that cannot be decrypted is counted and skipped; never fails startup. Logs counts only (never a number, a
 * name or an id list). Rebuild the index with {@code UPDATE patients SET health_number_hash = NULL} and a restart.
 */
@Component
@Order(3)
public class HealthNumberIndexBackfill implements ApplicationRunner {

    static final String LOCK = "health-number-index";
    private static final int PAGE = 200;
    private static final Logger log = LoggerFactory.getLogger(HealthNumberIndexBackfill.class);

    private final PatientRepository patients;
    private final PhiCrypto crypto;
    private final JobLockService locks;
    private final TransactionTemplate tx;

    public HealthNumberIndexBackfill(PatientRepository patients, PhiCrypto crypto, JobLockService locks,
                                     PlatformTransactionManager txManager) {
        this.patients = patients;
        this.crypto = crypto;
        this.locks = locks;
        this.tx = new TransactionTemplate(txManager);
    }

    @Override
    public void run(ApplicationArguments args) {
        boolean held = false;
        try {
            held = locks.tryAcquire(LOCK, Duration.ofMinutes(10));
            if (!held) {
                return;
            }
            int keys = pages(after -> patients.findWithoutNameKeys(after, PageRequest.of(0, PAGE)), p -> {
                p.setFirstNameKey(NameKeys.of(p.getFirstName()));
                p.setLastNameKey(NameKeys.of(p.getLastName()));
                p.setNameTokens(NameKeys.tokensColumn(p.getFirstName(), p.getLastName()));
                return p.getNameTokens() != null;
            });
            int phones = pages(after -> patients.findWithoutPhoneKey(after, PageRequest.of(0, PAGE)), p -> {
                p.setPhoneRev(PhoneKeys.rev(p.getPhone()));
                return p.getPhoneRev() != null;
            });
            int[] undecryptable = {0};
            int indexed = pages(after -> patients.findWithoutHealthNumberHash(after, PageRequest.of(0, PAGE)), p -> {
                try {
                    String plain = crypto.decrypt(p.getHealthNumberEnc(), p.getId());
                    if (!HealthNumbers.isValid(plain)) {
                        undecryptable[0]++;
                        return false;
                    }
                    p.setHealthNumberHash(crypto.blindIndex(plain));
                    return true;
                } catch (RuntimeException e) {
                    undecryptable[0]++;
                    return false;
                }
            });
            int shared = tx.execute(s -> patients.sharedHashValues().size());
            log.info("Search index backfill: keys={} phones={} indexed={} sharedIndexGroups={} undecryptable={}", keys, phones,
                    indexed, shared, undecryptable[0]);
        } catch (RuntimeException e) {
            log.error("Search index backfill failed ({})", e.getClass().getSimpleName());
        } finally {
            if (held) {
                try {
                    locks.release(LOCK);
                } catch (RuntimeException e) {
                    log.warn("Search index backfill lease not released ({})", e.getClass().getSimpleName());
                }
            }
        }
    }

    /** Applies {@code fill} to every row of every page (keyset by id); counts the rows for which it returned true. */
    private int pages(java.util.function.LongFunction<List<Patient>> next, Function<Patient, Boolean> fill) {
        int done = 0;
        long after = 0;
        while (true) {
            final long from = after;
            int[] counted = {0};
            long[] last = {from};
            boolean any = Boolean.TRUE.equals(tx.execute(s -> {
                List<Patient> page = next.apply(from);
                for (Patient p : page) {
                    last[0] = p.getId();
                    if (Boolean.TRUE.equals(fill.apply(p))) {
                        counted[0]++;
                    }
                }
                patients.saveAll(page);
                return !page.isEmpty();
            }));
            if (!any) {
                return done;
            }
            done += counted[0];
            after = last[0];
        }
    }
}
