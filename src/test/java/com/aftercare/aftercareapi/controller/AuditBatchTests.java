package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Services.Actor;
import com.aftercare.aftercareapi.Services.AuditService;
import com.aftercare.aftercareapi.support.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** recordListView (one row per patient per actor per list kind per day, one transaction) and the actor_role snapshot (§3.3). */
class AuditBatchTests extends IntegrationTest {

    @Autowired
    AuditService audit;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void authenticate(String sub, String... authorities) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(sub, "n/a",
                java.util.Arrays.stream(authorities).map(SimpleGrantedAuthority::new).toList()));
    }

    private long listViewRows(long patientId, String sub) {
        return jdbc.queryForObject("select count(*) from audit_events where patient_id = ? and actor_sub = ? and action = 'APPOINTMENT_LIST_VIEWED'",
                Long.class, patientId, sub);
    }

    @Test
    void theSameActorPatientsAndDayAreWrittenOnce() throws Exception {
        long p1 = newPatient();
        long p2 = newPatient();
        Actor actor = new Actor("test|batch-" + uniqueSuffix(), "Batch Tester");
        audit.recordListView(actor, List.of(p1, p2), "list=arrivals");
        audit.recordListView(actor, List.of(p1, p2), "list=arrivals");
        assertEquals(1, listViewRows(p1, actor.sub()));
        assertEquals(1, listViewRows(p2, actor.sub()));
        Map<String, Object> row = jdbc.queryForMap("select resource_type, resource_id, detail from audit_events where patient_id = ? and actor_sub = ?", p1, actor.sub());
        assertEquals("APPOINTMENT", row.get("resource_type"));
        assertNull(row.get("resource_id"));
        assertEquals("list=arrivals", row.get("detail"));
        // a new patient in the next call is written, the known ones are not
        long p3 = newPatient();
        audit.recordListView(actor, List.of(p1, p3), "list=arrivals");
        assertEquals(1, listViewRows(p1, actor.sub()));
        assertEquals(1, listViewRows(p3, actor.sub()));
        // another list kind is its own entry (the log says on which screen the patient appeared), once per day as well
        audit.recordListView(actor, List.of(p1), "list=schedule");
        audit.recordListView(actor, List.of(p1), "list=schedule");
        assertEquals(2, listViewRows(p1, actor.sub()));
        assertEquals(1L, jdbc.queryForObject("select count(*) from audit_events where patient_id = ? and actor_sub = ? and detail = 'list=schedule'",
                Long.class, p1, actor.sub()));
    }

    @Test
    void anotherActorAndTheNextDayAreLoggedAgain() throws Exception {
        long p = newPatient();
        Actor a = new Actor("test|batch-a-" + uniqueSuffix(), null);
        Actor b = new Actor("test|batch-b-" + uniqueSuffix(), null);
        audit.recordListView(a, List.of(p), "list=arrivals");
        audit.recordListView(b, List.of(p), "list=arrivals");
        assertEquals(1, listViewRows(p, a.sub()));
        assertEquals(1, listViewRows(p, b.sub()));
        clock.plus(Duration.ofDays(1));
        audit.recordListView(a, List.of(p), "list=arrivals");
        assertEquals(2, listViewRows(p, a.sub()));
    }

    @Test
    void theDatabaseAnswersWhenTheInMemorySetIsCold() throws Exception {
        // a row written by "another instance" (not through recordListView) still prevents a duplicate
        long p = newPatient();
        Actor actor = new Actor("test|batch-db-" + uniqueSuffix(), null);
        jdbc.update("insert into audit_events (occurred_at, actor_sub, action, resource_type, patient_id, detail) values (?, ?, 'APPOINTMENT_LIST_VIEWED', 'APPOINTMENT', ?, 'list=arrivals')",
                java.sql.Timestamp.from(clock.instant()), actor.sub(), p);
        audit.recordListView(actor, List.of(p), "list=arrivals");
        assertEquals(1, listViewRows(p, actor.sub()));
    }

    @Test
    void emptyAndNullIdsWriteNothing() {
        long before = jdbc.queryForObject("select count(*) from audit_events", Long.class);
        audit.recordListView(new Actor("test|batch-empty", null), List.of(), "list=arrivals");
        audit.recordListView(new Actor("test|batch-empty", null), null, "list=arrivals");
        assertEquals(before, jdbc.queryForObject("select count(*) from audit_events", Long.class));
    }

    @Test
    void actorRoleIsTheStaffRoleForTheAuthenticatedActor() throws Exception {
        long p = newPatient();
        authenticate(SUB_RECEPTION, "STAFF", "ROLE_RECEPTION", "PERM_APPOINTMENT_READ");
        audit.recordAccess(new Actor(SUB_RECEPTION, "Test Reception"), AuditAction.APPOINTMENT_VIEWED, p, AuditResource.APPOINTMENT, 1L, "intake");
        audit.recordListView(new Actor(SUB_RECEPTION, "Test Reception"), List.of(p), "list=arrivals");
        List<String> roles = jdbc.queryForList("select actor_role from audit_events where patient_id = ? and actor_sub = ?", String.class, p, SUB_RECEPTION);
        assertEquals(List.of("RECEPTION", "RECEPTION"), roles);
    }

    @Test
    void actorRoleIsNullForPatientAndSystemActors() throws Exception {
        long p = newPatient();
        authenticate(SUB_RECEPTION, "STAFF", "ROLE_RECEPTION");
        // a system row written inside a reception request: the actor is not the authenticated subject
        audit.recordAccess(new Actor("system:contact-change", null), AuditAction.CONTACT_PREFERENCES_UPDATED, p, AuditResource.PATIENT, p, "x");
        // a patient reached through a link, no staff authentication at all
        SecurityContextHolder.clearContext();
        audit.recordAccess(new Actor("patient:link:77", "Patient"), AuditAction.MESSAGE_SENT, p, AuditResource.MESSAGE, 1L, "x");
        assertNull(jdbc.queryForObject("select actor_role from audit_events where patient_id = ? and actor_sub = 'system:contact-change'", String.class, p));
        assertNull(jdbc.queryForObject("select actor_role from audit_events where patient_id = ? and actor_sub = 'patient:link:77'", String.class, p));
    }

    @Test
    void actorRoleIsNullWithoutExactlyOneRoleAuthority() throws Exception {
        long p = newPatient();
        authenticate("test|two-roles", "ROLE_ADMIN", "ROLE_NURSE");
        audit.recordAccess(new Actor("test|two-roles", null), AuditAction.APPOINTMENT_VIEWED, p, AuditResource.APPOINTMENT, 1L, null);
        authenticate("test|no-role", "STAFF");
        audit.recordAccess(new Actor("test|no-role", null), AuditAction.APPOINTMENT_VIEWED, p, AuditResource.APPOINTMENT, 1L, null);
        assertEquals(2, jdbc.queryForObject("select count(*) from audit_events where patient_id = ? and actor_role is null", Long.class, p));
    }

    @Test
    void theTodayAppointmentHelperPutsTheRowTodayWithTheRequestedStatus() throws Exception {
        long p = newPatient();
        long id = newTodayAppointment(com.aftercare.aftercareapi.Models.Patient.builder().id(p).build(),
                java.time.LocalTime.of(9, 30), com.aftercare.aftercareapi.Enums.AppointmentStatus.READY);
        assertEquals("READY", jdbc.queryForObject("select status from appointments where id = ?", String.class, id));
        java.time.Instant at = instant(jdbc.queryForObject("select scheduled_at from appointments where id = ?", Object.class, id));
        assertEquals(java.time.LocalDate.now(clock).atTime(9, 30), java.time.LocalDateTime.ofInstant(at, clock.getZone()));
    }

    @Test
    void theGeneralisedListViewWritesItsOwnActionAndResourceAndDeduplicatesPerKind() throws Exception {
        long p = newPatient();
        Actor actor = new Actor("test|batch-gen-" + uniqueSuffix(), "Batch Tester");
        audit.recordListView(actor, AuditAction.PATIENT_LIST_VIEWED, AuditResource.PATIENT, List.of(p), "list=patients");
        audit.recordListView(actor, AuditAction.PATIENT_LIST_VIEWED, AuditResource.PATIENT, List.of(p), "list=patients");
        audit.recordListView(actor, AuditAction.PATIENT_LIST_VIEWED, AuditResource.ALERT, List.of(p), "list=alerts");
        assertEquals(1L, jdbc.queryForObject("select count(*) from audit_events where actor_sub = ? and detail = 'list=patients'",
                Long.class, actor.sub()));
        Map<String, Object> row = jdbc.queryForMap("select action, resource_type, resource_id from audit_events where actor_sub = ? "
                + "and detail = 'list=patients'", actor.sub());
        assertEquals("PATIENT_LIST_VIEWED", row.get("action"));
        assertEquals("PATIENT", row.get("resource_type"));
        assertEquals(p, ((Number) row.get("resource_id")).longValue());
        assertNull(jdbc.queryForObject("select resource_id from audit_events where actor_sub = ? and detail = 'list=alerts'",
                Long.class, actor.sub()), "only a PATIENT row carries the patient as resource id");
        // the old 3-argument form still writes APPOINTMENT_LIST_VIEWED
        audit.recordListView(actor, List.of(p), "list=schedule");
        assertEquals(1L, jdbc.queryForObject("select count(*) from audit_events where actor_sub = ? and action = 'APPOINTMENT_LIST_VIEWED'",
                Long.class, actor.sub()));
    }

    @Test
    void recordDailyWritesOncePerActorActionPatientDetailAndDay() throws Exception {
        long p = newPatient();
        Actor actor = new Actor("test|batch-daily-" + uniqueSuffix(), null);
        audit.recordDaily(actor, AuditAction.MESSAGES_VIEWED, AuditResource.MESSAGE, p, "page=older");
        audit.recordDaily(actor, AuditAction.MESSAGES_VIEWED, AuditResource.MESSAGE, p, "page=older");
        audit.recordDaily(actor, AuditAction.AGGREGATE_VIEWED, AuditResource.REPORT, null, "aggregate=x");
        audit.recordDaily(actor, AuditAction.AGGREGATE_VIEWED, AuditResource.REPORT, null, "aggregate=x");
        assertEquals(2L, jdbc.queryForObject("select count(*) from audit_events where actor_sub = ?", Long.class, actor.sub()));
        clock.plus(Duration.ofDays(1));
        audit.recordDaily(actor, AuditAction.AGGREGATE_VIEWED, AuditResource.REPORT, null, "aggregate=x");
        assertEquals(3L, jdbc.queryForObject("select count(*) from audit_events where actor_sub = ?", Long.class, actor.sub()));
    }
}
