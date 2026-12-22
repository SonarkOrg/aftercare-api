package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Services.jobs.HealthNumberIndexBackfill;
import com.aftercare.aftercareapi.support.DeskTestData;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** The backfill of the phase 1B search columns: idempotent, counts only in its log, skips what it cannot decrypt. */
class HealthNumberIndexBackfillTests extends DeskTestData {

    @Autowired
    HealthNumberIndexBackfill backfill;
    @Autowired
    PhiCrypto crypto;

    private final java.util.List<String> logged = new java.util.ArrayList<>();

    private void run() {
        ch.qos.logback.classic.Logger logger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(HealthNumberIndexBackfill.class);
        ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent> appender = new ch.qos.logback.core.read.ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            backfill.run(null);
        } finally {
            logger.detachAppender(appender);
        }
        appender.list.forEach(e -> logged.add(e.getFormattedMessage()));
    }

    private Map<String, Object> row(long id) {
        return jdbc.queryForMap("select first_name_key, last_name_key, name_tokens, phone_rev, health_number_hash from patients where id = ?", id);
    }

    @Test
    void itFillsKeysTokensPhonesAndHashesIsIdempotentAndLogsCountsOnly() throws Exception {
        // other classes leave rows behind in the shared database: index them first and count the ones that can never be decrypted
        run();
        int others = Integer.parseInt(logged.get(0).replaceAll(".*undecryptable=", ""));
        logged.clear();
        LocalDate dob = LocalDate.of(1970, 4, 5);
        String last = "Backfill" + letters();
        long id = newPatientWith("Zzz-Test Back", last, dob.toString(), "514-555-0199");
        String nam = namFor(dob, false);
        clinicalNumber(id, nam);
        // an old row: no keys, no phone key, no index
        jdbc.update("update patients set first_name_key = null, last_name_key = null, name_tokens = null, phone_rev = null, health_number_hash = null where id = ?", id);
        // a row whose ciphertext cannot be decrypted (wrong patient id as AAD)
        long bad = newPatientWith("Zzz-Test Bad", "Bad" + letters(), null, null);
        jdbc.update("update patients set health_number_enc = ?, health_number_hash = null where id = ?",
                crypto.encrypt(namFor(dob, false), bad + 1000), bad);

        run();
        Map<String, Object> filled = row(id);
        assertEquals("ZZZTESTBACK", filled.get("first_name_key"));
        assertEquals(last.toUpperCase(), filled.get("last_name_key"));
        assertEquals(" " + last.toUpperCase() + " ZZZ TEST BACK ", filled.get("name_tokens"));
        assertEquals("9910555415", filled.get("phone_rev"));
        assertEquals(crypto.blindIndex(nam), filled.get("health_number_hash"));
        assertNull(row(bad).get("health_number_hash"));

        // idempotent: a second run changes nothing
        Map<String, Object> before = row(id);
        run();
        assertEquals(before, row(id));
        assertNull(row(bad).get("health_number_hash"));

        // counts only: no number, no name, no ids in the log
        assertFalse(logged.isEmpty());
        for (String line : logged) {
            assertTrue(line.startsWith("Search index backfill: keys="), line);
            assertFalse(line.contains(nam), line);
            assertFalse(line.toUpperCase().contains(last.toUpperCase()), line);
            assertFalse(line.contains("Zzz"), line);
            assertTrue(line.matches(".*keys=\\d+ phones=\\d+ indexed=\\d+ sharedIndexGroups=\\d+ undecryptable=\\d+"), line);
        }
        assertTrue(logged.get(0).matches(".*keys=1 phones=1 indexed=1 sharedIndexGroups=\\d+ undecryptable=" + (others + 1)), logged.get(0));
        assertTrue(logged.get(1).matches(".*keys=0 phones=0 indexed=0 sharedIndexGroups=\\d+ undecryptable=" + (others + 1)), logged.get(1));
    }

    @Test
    void aRunWhileAnotherInstanceHoldsTheLeaseDoesNothing() throws Exception {
        long id = newPatientWith("Zzz-Test Lease", "Lease" + letters(), null, "514-555-0123");
        jdbc.update("update patients set phone_rev = null where id = ?", id);
        jdbc.update("delete from job_locks where name = 'health-number-index'");
        jdbc.update("insert into job_locks (name, locked_until, locked_by, last_started_at) values ('health-number-index', ?, 'other', ?)",
                java.sql.Timestamp.from(java.time.Instant.now(clock).plusSeconds(600)), java.sql.Timestamp.from(java.time.Instant.now(clock)));
        run();
        assertNull(row(id).get("phone_rev"));
        assertTrue(logged.isEmpty());
        jdbc.update("delete from job_locks where name = 'health-number-index'");
        run();
        assertNotNull(row(id).get("phone_rev"));
    }
}
