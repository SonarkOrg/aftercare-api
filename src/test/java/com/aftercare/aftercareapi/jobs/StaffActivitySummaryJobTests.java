package com.aftercare.aftercareapi.jobs;

import com.aftercare.aftercareapi.Services.jobs.JobLockService;
import com.aftercare.aftercareapi.Services.jobs.StaffActivitySummaryJob;
import com.aftercare.aftercareapi.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * PRIV-A-05 daily summary. The test clock is 2026-10-14T16:00Z (12:00 Toronto), so the previous business day is
 * 2026-10-13. The H2 database is shared: every assertion is scoped to the (unique) actors of the test. Fake data only.
 */
class StaffActivitySummaryJobTests extends IntegrationTest {

    @Autowired
    StaffActivitySummaryJob job;
    @Autowired
    JobLockService locks;

    private static final Instant YESTERDAY_NOON = Instant.parse("2026-10-13T16:00:00Z");

    private static final String[] READS = {"PATIENT_FILE_VIEWED", "PATIENT_DATA_VIEWED", "MESSAGES_VIEWED", "PATIENT_LIST_VIEWED", "APPOINTMENT_VIEWED"};

    /** {@code n} audit rows of one read action each (cycling through the five read actions) for distinct patient ids. */
    private void seedReads(String actorSub, String actorName, Instant at, int n, long firstPatientId) {
        List<Object[]> rows = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            rows.add(new Object[]{Timestamp.from(at), actorSub, actorName, READS[i % READS.length], firstPatientId + i});
        }
        jdbc.batchUpdate("insert into audit_events (occurred_at, actor_sub, actor_name, action, patient_id, resource_type) "
                + "values (?, ?, ?, ?, ?, 'PATIENT')", rows);
    }

    private void seedActions(String actorSub, Instant at, String action, int n) {
        List<Object[]> rows = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            rows.add(new Object[]{Timestamp.from(at), actorSub, action});
        }
        jdbc.batchUpdate("insert into audit_events (occurred_at, actor_sub, action, resource_type) values (?, ?, ?, 'ENDPOINT')", rows);
    }

    private List<Map<String, Object>> signals(String actorSub) {
        return jdbc.queryForList("select kind, observed, threshold, actor_name, signal_day from security_signals where actor_sub = ? order by kind", actorSub);
    }

    @Test
    void oneDistinctPatientsSignalForYesterdayAndNothingForLinksSystemOrLightActors() {
        String heavy = "test|zzz-heavy-" + uniq();
        String light = "test|zzz-light-" + uniq();
        String link = "patient:link:" + (900000 + (int) (Math.random() * 99999));
        String system = "system:retention";
        seedReads(heavy, "Zzz-Test Heavy", YESTERDAY_NOON, 120, 5_000_000L);
        seedReads(light, "Zzz-Test Light", YESTERDAY_NOON, 50, 6_000_000L);
        seedReads(link, null, YESTERDAY_NOON, 120, 7_000_000L);
        seedReads(system, null, YESTERDAY_NOON, 120, 8_000_000L);
        // a read today is not counted
        seedReads(light, "Zzz-Test Light", clock.instant(), 120, 9_000_000L);

        assertTrue(job.runOnce() >= 1);

        List<Map<String, Object>> rows = signals(heavy);
        assertEquals(1, rows.size());
        assertEquals("DISTINCT_PATIENTS", rows.get(0).get("KIND"));
        assertEquals(120L, ((Number) rows.get(0).get("OBSERVED")).longValue());
        assertEquals(80L, ((Number) rows.get(0).get("THRESHOLD")).longValue());
        assertEquals("Zzz-Test Heavy", rows.get(0).get("ACTOR_NAME"));
        assertEquals("2026-10-13", rows.get(0).get("SIGNAL_DAY").toString());
        assertTrue(signals(light).isEmpty());
        assertTrue(signals(link).isEmpty());
        assertTrue(signals(system).isEmpty());
    }

    @Test
    void secondRunWritesNothingNewAndDoesNotThrow() {
        String heavy = "test|zzz-heavy-" + uniq();
        seedReads(heavy, "Zzz-Test Heavy", YESTERDAY_NOON, 120, 5_100_000L);
        job.runOnce();
        assertEquals(1, signals(heavy).size());
        job.runOnce();
        assertEquals(1, signals(heavy).size());
    }

    @Test
    void theSameFileReadManyTimesCountsOnce() {
        String actor = "test|zzz-repeat-" + uniq();
        seedReads(actor, "Zzz-Test Repeat", YESTERDAY_NOON, 1, 5_200_000L);
        for (int i = 0; i < 100; i++) seedReads(actor, "Zzz-Test Repeat", YESTERDAY_NOON, 1, 5_200_000L);
        job.runOnce();
        assertTrue(signals(actor).isEmpty());
    }

    @Test
    void aLeaseHeldElsewhereMeansNoRun() {
        String heavy = "test|zzz-heavy-" + uniq();
        seedReads(heavy, "Zzz-Test Heavy", YESTERDAY_NOON, 120, 5_300_000L);
        assertTrue(locks.tryAcquire(StaffActivitySummaryJob.LOCK, Duration.ofMinutes(10)));
        try {
            assertEquals(0, job.runOnce());
            assertTrue(signals(heavy).isEmpty());
        } finally {
            locks.release(StaffActivitySummaryJob.LOCK);
        }
        assertTrue(job.runOnce() >= 1);
        assertEquals(1, signals(heavy).size());
    }

    /** Previous days with activity: 5 days of 50 distinct patients (median 50, so the threshold is max(80, 150) = 150). */
    private void seedHistory(String actor, long firstPatientId) {
        for (int d = 2; d <= 6; d++) {
            seedReads(actor, "Zzz-Test History", YESTERDAY_NOON.minus(Duration.ofDays(d - 1)), 50, firstPatientId + d * 1000L);
        }
    }

    @Test
    void aBusyHistoryRaisesTheThresholdToThreeTimesTheMedian() {
        String quiet = "test|zzz-hist-a-" + uniq();
        String loud = "test|zzz-hist-b-" + uniq();
        seedHistory(quiet, 10_000_000L);
        seedReads(quiet, "Zzz-Test History", YESTERDAY_NOON, 120, 11_000_000L);
        seedHistory(loud, 12_000_000L);
        seedReads(loud, "Zzz-Test History", YESTERDAY_NOON, 200, 13_000_000L);
        job.runOnce();
        assertTrue(signals(quiet).isEmpty(), "120 is not above max(80, 3 x 50)");
        List<Map<String, Object>> rows = signals(loud);
        assertEquals(1, rows.size());
        assertEquals(200L, ((Number) rows.get(0).get("OBSERVED")).longValue());
        assertEquals(150L, ((Number) rows.get(0).get("THRESHOLD")).longValue());
    }

    @Test
    void medianIsOverDaysWithActivityAndAverageOfTheTwoMiddleOnesWhenEven() {
        String actor = "test|zzz-hist-c-" + uniq();
        // 2 days with activity: 40 and 60 -> median 50 -> threshold 150 (a missing day is not a zero)
        seedReads(actor, "Zzz-Test History", YESTERDAY_NOON.minus(Duration.ofDays(1)), 40, 14_000_000L);
        seedReads(actor, "Zzz-Test History", YESTERDAY_NOON.minus(Duration.ofDays(3)), 60, 15_000_000L);
        seedReads(actor, "Zzz-Test History", YESTERDAY_NOON, 151, 16_000_000L);
        job.runOnce();
        assertEquals(150L, ((Number) signals(actor).get(0).get("THRESHOLD")).longValue());
    }

    @Test
    void moreThanTenRevealsGiveARevealsSignalExactlyTenDoNot() {
        String eleven = "test|zzz-rev-a-" + uniq();
        String ten = "test|zzz-rev-b-" + uniq();
        seedActions(eleven, YESTERDAY_NOON, "HEALTH_NUMBER_REVEALED", 11);
        seedActions(ten, YESTERDAY_NOON, "HEALTH_NUMBER_REVEALED", 10);
        job.runOnce();
        List<Map<String, Object>> rows = signals(eleven);
        assertEquals(1, rows.size());
        assertEquals("REVEALS", rows.get(0).get("KIND"));
        assertEquals(11L, ((Number) rows.get(0).get("OBSERVED")).longValue());
        assertEquals(10L, ((Number) rows.get(0).get("THRESHOLD")).longValue());
        assertTrue(signals(ten).isEmpty());
    }

    @Test
    void anyLimitRefusalGivesALimitReachedSignalWithoutThreshold() {
        String actor = "test|zzz-limit-" + uniq();
        seedActions(actor, YESTERDAY_NOON, "STAFF_LIMIT_REACHED", 2);
        job.runOnce();
        List<Map<String, Object>> rows = signals(actor);
        assertEquals(1, rows.size());
        assertEquals("LIMIT_REACHED", rows.get(0).get("KIND"));
        assertEquals(2L, ((Number) rows.get(0).get("OBSERVED")).longValue());
        assertNull(rows.get(0).get("THRESHOLD"));
    }
}
