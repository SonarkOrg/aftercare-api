package com.aftercare.aftercareapi.Services.jobs;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** PRIV-A-05: the schedule is pinned (02:40 clinic time, behind aftercare.jobs.enabled) and swallows a failing run. */
class StaffActivitySummaryScheduleTests {

    @Test
    void cronZoneAndSwitchArePinned() throws Exception {
        Scheduled s = StaffActivitySummaryJob.Schedule.class.getDeclaredMethod("run").getAnnotation(Scheduled.class);
        assertNotNull(s);
        assertEquals("0 40 2 * * *", s.cron());
        assertEquals("${aftercare.timezone:America/Toronto}", s.zone());
        ConditionalOnProperty c = StaffActivitySummaryJob.Schedule.class.getAnnotation(ConditionalOnProperty.class);
        assertEquals("aftercare.jobs.enabled", c.name()[0]);
    }

    @Test
    void aFailingRunIsSwallowed() {
        StaffActivitySummaryJob job = mock(StaffActivitySummaryJob.class);
        when(job.runOnce()).thenThrow(new IllegalStateException("boom"));
        assertDoesNotThrow(() -> new StaffActivitySummaryJob.Schedule(job).run());
        verify(job).runOnce();
    }
}
