package com.aftercare.aftercareapi.Services;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.LocalDate;
import java.util.Locale;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Transaction-scoped locks that serialise the "is this number / this person already on a file?" check with the write that
 * follows (the blind index is deliberately not unique and there is no unique key on name + birth date). On PostgreSQL:
 * {@code pg_advisory_xact_lock(class, key)}, released at commit or rollback, so it holds across API instances. On any other
 * database (the H2 test database) a JVM lock released after completion. Keys are hash codes of a keyed blind index or of a
 * birth date, never a value: a collision only serialises two unrelated writes.
 *
 * <p>Lock order, to stay deadlock-free: identity keys (sorted), then the number key; callers take them in that order.
 */
@Component
public class DeskLocks {

    private static final int CLASS_IDENTITY = 0x4146_4401; // "AFD" 01
    private static final int CLASS_NUMBER = 0x4146_4402;

    private final JdbcTemplate jdbc;
    private final boolean postgres;
    private final ConcurrentHashMap<Long, ReentrantLock> jvm = new ConcurrentHashMap<>();

    public DeskLocks(JdbcTemplate jdbc, DataSource dataSource) {
        this.jdbc = jdbc;
        this.postgres = isPostgres(dataSource);
    }

    private static boolean isPostgres(DataSource ds) {
        try (Connection c = ds.getConnection()) {
            return c.getMetaData().getDatabaseProductName().toLowerCase(Locale.ROOT).contains("postgres");
        } catch (Exception e) {
            return false;
        }
    }

    /** Serialises duplicate checks for people born on {@code dob} (rule a; b and c share the date in practice). */
    public void lockIdentity(LocalDate dob) {
        if (dob == null) {
            return;
        }
        TreeSet<Integer> keys = new TreeSet<>();
        keys.add((int) dob.toEpochDay());
        // the day/month-swapped date of rule (b), so "03-04" and "04-03" queue behind each other
        if (dob.getDayOfMonth() <= 12 && dob.getMonthValue() <= 12 && dob.getDayOfMonth() != dob.getMonthValue()) {
            keys.add((int) LocalDate.of(dob.getYear(), dob.getDayOfMonth(), dob.getMonthValue()).toEpochDay());
        }
        for (int k : keys) {
            lock(CLASS_IDENTITY, k);
        }
    }

    /** Serialises the "number in use" check for this blind index. Call it after {@link #lockIdentity}. */
    public void lockNumber(String blindIndex) {
        if (blindIndex != null) {
            lock(CLASS_NUMBER, blindIndex.hashCode());
        }
    }

    private void lock(int cls, int key) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("DeskLocks needs a transaction");
        }
        if (postgres) {
            jdbc.query("select pg_advisory_xact_lock(?, ?)", rs -> null, cls, key);
            return;
        }
        long id = ((long) cls << 32) | (key & 0xffffffffL);
        ReentrantLock l = jvm.computeIfAbsent(id, x -> new ReentrantLock());
        if (l.isHeldByCurrentThread()) {
            return;
        }
        l.lock();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                l.unlock();
            }
        });
    }
}
