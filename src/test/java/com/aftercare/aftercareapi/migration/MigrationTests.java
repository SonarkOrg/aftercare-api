package com.aftercare.aftercareapi.migration;

import com.aftercare.aftercareapi.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The schema is built by Flyway on H2 and validated by Hibernate; these checks cover the V2+ constraints. */
class MigrationTests extends IntegrationTest {

    @Autowired
    Flyway flyway;

    @Test
    void v1ToV16AreAppliedSuccessfully() {
        List<MigrationInfo> applied = List.of(flyway.info().applied());
        assertEquals(List.of("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12", "13", "14", "15", "16"), applied.stream().map(m -> m.getVersion().getVersion()).toList());
        for (MigrationInfo m : applied) {
            assertTrue(m.getState().isApplied() && !m.getState().isFailed(), m.getVersion() + " " + m.getState());
        }
        assertEquals(0, flyway.info().pending().length);
        assertEquals("baseline", applied.get(0).getDescription());
    }

    @Test
    void v16AcceptsEveryAuditActionIncludingTheExportAndStillRejectsOthers() {
        Timestamp now = Timestamp.from(Instant.parse("2026-10-14T16:00:00Z"));
        for (com.aftercare.aftercareapi.Enums.AuditAction action : com.aftercare.aftercareapi.Enums.AuditAction.values()) {
            jdbc.update("insert into audit_events (occurred_at, actor_sub, action, resource_type) values (?, 'zzz-v16-check', ?, 'PATIENT')", now, action.name());
        }
        assertEquals(1, jdbc.queryForObject("select count(*) from audit_events where actor_sub = 'zzz-v16-check' and action = 'PATIENT_EXPORTED'", Integer.class));
        var bad = assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("insert into audit_events (occurred_at, actor_sub, action, resource_type) values (?, 'zzz-v16-check', 'BOGUS', 'PATIENT')", now));
        assertTrue(bad.getMessage().toLowerCase().contains("audit_events_action_check"), bad.getMessage());
        jdbc.update("delete from audit_events where actor_sub = 'zzz-v16-check'");
    }

    @Test
    void v15RetentionCompletenessHolds() {
        Timestamp now = Timestamp.from(Instant.parse("2026-10-14T16:00:00Z"));
        // every AuditAction (incl. the two destruction actions) is accepted by the re-created CHECK
        for (com.aftercare.aftercareapi.Enums.AuditAction action : com.aftercare.aftercareapi.Enums.AuditAction.values()) {
            jdbc.update("insert into audit_events (occurred_at, actor_sub, action, resource_type) values (?, 'zzz-v15-check', ?, 'PATIENT')", now, action.name());
        }
        for (String action : List.of("PATIENT_FILE_DESTROYED", "PATIENT_DESTRUCTION_PREVIEWED")) {
            assertEquals(1, jdbc.queryForObject("select count(*) from audit_events where actor_sub = 'zzz-v15-check' and action = ?", Integer.class, action), action);
        }
        var bad = assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("insert into audit_events (occurred_at, actor_sub, action, resource_type) values (?, 'zzz-v15-check', 'BOGUS', 'PATIENT')", now));
        assertTrue(bad.getMessage().toLowerCase().contains("audit_events_action_check"), bad.getMessage());
        jdbc.update("delete from audit_events where actor_sub = 'zzz-v15-check'");

        // the destruction proof: every reason of the ticket fits (the longest is 26 characters), anything else is refused
        String sql = "insert into patient_destructions (patient_id, destroyed_at, destroyed_by_sub, reason, counts) values (999015, ?, 'zzz-v15-actor', ?, 'followUps=0')";
        for (String reason : List.of("RETENTION_EXPIRED", "PATIENT_REQUEST", "CREATED_IN_ERROR", "DUPLICATE_MERGED_ELSEWHERE")) {
            jdbc.update(sql, now, reason);
        }
        var r = assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql, now, "OTHER"));
        assertTrue(r.getMessage().toLowerCase().contains("patient_destructions_reason_check"), r.getMessage());
        jdbc.update("delete from patient_destructions where destroyed_by_sub = 'zzz-v15-actor'");

        // the new periods default to NULL (keep) and the new run counters to 0
        assertEquals(0, jdbc.queryForObject("select count(*) from clinic_settings where retention_deleted_note_months is not null "
                + "or retention_deleted_medical_item_months is not null or retention_closed_appointment_months is not null "
                + "or retention_communication_register_months is not null", Integer.class));
        jdbc.update("insert into retention_runs (mode, run_trigger, status, started_at, actor_sub) values ('DRY_RUN', 'MANUAL', 'SUCCEEDED', ?, 'zzz-v15-actor')", now);
        var run = jdbc.queryForMap("select notes, medical_items, appointments, intakes, communications from retention_runs where actor_sub = 'zzz-v15-actor'");
        assertEquals(List.of(0L, 0L, 0L, 0L, 0L), run.values().stream().map(v -> ((Number) v).longValue()).toList());
        jdbc.update("delete from retention_runs where actor_sub = 'zzz-v15-actor'");
    }

    @Test
    void v14AccessRestrictionsHold() {
        Timestamp now = Timestamp.from(Instant.parse("2026-10-14T16:00:00Z"));
        String sql = "insert into patient_access_restrictions (patient_id, target_kind, target_staff_id, target_role, sections, notice_received_on, "
                + "consequences_explained, recorded_at, recorded_by_sub) values (999002, ?, ?, ?, 'ALL', date '2026-10-01', true, ?, 'zzz-v14-actor')";
        jdbc.update(sql, "STAFF", 1L, null, now);
        for (String role : List.of("PHYSICIAN", "NURSE", "RECEPTION")) {
            jdbc.update(sql, "ROLE", null, role, now);
        }
        // the shape CHECK: ADMIN is not a role target, a STAFF row needs a staff id and no role, a ROLE row the opposite
        var admin = assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql, "ROLE", null, "ADMIN", now));
        assertTrue(admin.getMessage().toLowerCase().contains("par_target_shape_check"), admin.getMessage());
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql, "STAFF", null, null, now));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql, "STAFF", 1L, "NURSE", now));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql, "ROLE", 1L, "NURSE", now));
        var kind = assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql, "BOGUS", 1L, null, now));
        assertTrue(kind.getMessage().toLowerCase().contains("par_target_kind_check"), kind.getMessage());
        jdbc.update("delete from patient_access_restrictions where recorded_by_sub = 'zzz-v14-actor'");

        String o = "insert into patient_restriction_overrides (patient_id, staff_id, restriction_id, reason, started_at, expires_at) values (999002, 1, 1, ?, ?, ?)";
        jdbc.update(o, "LIFE_OR_INTEGRITY_AT_RISK", now, now);
        var reason = assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(o, "BORED", now, now));
        assertTrue(reason.getMessage().toLowerCase().contains("pro_reason_check"), reason.getMessage());
        jdbc.update("delete from patient_restriction_overrides where patient_id = 999002");

        // every AuditAction and AuditResource is still accepted, and the new signal kind too
        for (com.aftercare.aftercareapi.Enums.AuditAction action : com.aftercare.aftercareapi.Enums.AuditAction.values()) {
            jdbc.update("insert into audit_events (occurred_at, actor_sub, action, resource_type) values (?, 'zzz-v14-check', ?, 'ENDPOINT')", now, action.name());
        }
        for (com.aftercare.aftercareapi.Enums.AuditResource resource : com.aftercare.aftercareapi.Enums.AuditResource.values()) {
            jdbc.update("insert into audit_events (occurred_at, actor_sub, action, resource_type) values (?, 'zzz-v14-check', 'PATIENT_DATA_VIEWED', ?)", now, resource.name());
        }
        jdbc.update("delete from audit_events where actor_sub = 'zzz-v14-check'");
        for (com.aftercare.aftercareapi.Enums.SecuritySignalKind k : com.aftercare.aftercareapi.Enums.SecuritySignalKind.values()) {
            jdbc.update("insert into security_signals (signal_day, kind, actor_sub, observed, created_at) values (date '2020-01-03', ?, 'zzz-v14-actor', 1, ?)", k.name(), now);
        }
        jdbc.update("delete from security_signals where actor_sub = 'zzz-v14-actor'");
    }

    @Test
    void v13CommunicationRegisterHolds() {
        Timestamp now = Timestamp.from(Instant.parse("2026-10-14T16:00:00Z"));
        String sql = "insert into communication_register (patient_id, communicated_on, nature, recipient_kind, recipient_name, purpose, "
                + "justification, source, recorded_at, recorded_by_sub) values (999001, date '2026-10-01', ?, ?, 'Zzz-Test Destinataire', 'zzz purpose', 'zzz basis', ?, ?, 'zzz-v13-actor')";
        for (String nature : List.of("WHOLE_FILE", "FILE_EXTRACT", "DOCUMENT", "QUESTIONNAIRE_ANSWERS", "MESSAGES", "APPOINTMENT_INFO", "CONTACT_DETAILS", "OTHER")) {
            jdbc.update(sql, nature, "OTHER", "MANUAL", now);
        }
        for (String kind : List.of("HEALTH_PROFESSIONAL", "ORGANISME", "INSURER", "LAWYER", "COURT_OR_POLICE", "DELEGATE", "SUBCONTRACTOR", "OTHER")) {
            jdbc.update(sql, "OTHER", kind, "MANUAL", now);
        }
        for (String source : List.of("MANUAL", "EXPORT", "DELEGATION", "SYSTEM")) {
            jdbc.update(sql, "OTHER", "OTHER", source, now);
        }
        var n = assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql, "BOGUS", "OTHER", "MANUAL", now));
        assertTrue(n.getMessage().toLowerCase().contains("communication_register_nature_check"), n.getMessage());
        var r = assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql, "OTHER", "BOGUS", "MANUAL", now));
        assertTrue(r.getMessage().toLowerCase().contains("communication_register_recipient_check"), r.getMessage());
        var s = assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql, "OTHER", "OTHER", "BOGUS", now));
        assertTrue(s.getMessage().toLowerCase().contains("communication_register_source_check"), s.getMessage());
        jdbc.update("delete from communication_register where recorded_by_sub = 'zzz-v13-actor'");

        // the audit CHECKs know the new action and resource, and every enum value is still accepted
        for (com.aftercare.aftercareapi.Enums.AuditAction action : com.aftercare.aftercareapi.Enums.AuditAction.values()) {
            jdbc.update("insert into audit_events (occurred_at, actor_sub, action, resource_type) values (?, 'zzz-v13-check', ?, 'ENDPOINT')", now, action.name());
        }
        for (com.aftercare.aftercareapi.Enums.AuditResource resource : com.aftercare.aftercareapi.Enums.AuditResource.values()) {
            jdbc.update("insert into audit_events (occurred_at, actor_sub, action, resource_type) values (?, 'zzz-v13-check', 'PATIENT_DATA_VIEWED', ?)", now, resource.name());
        }
        jdbc.update("insert into audit_events (occurred_at, actor_sub, action, resource_type) values (?, 'zzz-v13-check', 'COMMUNICATION_RECORDED', 'COMMUNICATION')", now);
        jdbc.update("delete from audit_events where actor_sub = 'zzz-v13-check'");
    }

    @Test
    void v12AuditActionsAndSecuritySignalsHold() {
        Timestamp now = Timestamp.from(Instant.parse("2026-10-14T16:00:00Z"));
        // every AuditAction value must be accepted by the CHECK (it is re-created from the enum list by hand)
        for (com.aftercare.aftercareapi.Enums.AuditAction action : com.aftercare.aftercareapi.Enums.AuditAction.values()) {
            jdbc.update("insert into audit_events (occurred_at, actor_sub, action, resource_type) values (?, 'zzz-v12-check', ?, 'ENDPOINT')",
                    now, action.name());
        }
        var bad = assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("insert into audit_events (occurred_at, actor_sub, action, resource_type) values (?, 'zzz-v12-check', 'BOGUS', 'ENDPOINT')", now));
        assertTrue(bad.getMessage().toLowerCase().contains("audit_events_action_check"), bad.getMessage());
        jdbc.update("delete from audit_events where actor_sub = 'zzz-v12-check'");

        String sql = "insert into security_signals (signal_day, kind, actor_sub, actor_name, observed, threshold, created_at) "
                + "values (date '2020-01-02', ?, 'zzz-v12-actor', 'Zzz-Test', 120, 80, ?)";
        jdbc.update(sql, "DISTINCT_PATIENTS", now);
        var dup = assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql, "DISTINCT_PATIENTS", now));
        assertTrue(dup.getMessage().toLowerCase().contains("uk_security_signals"), dup.getMessage());
        var kind = assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql, "BOGUS", now));
        assertTrue(kind.getMessage().toLowerCase().contains("security_signals_kind_check"), kind.getMessage());
        jdbc.update("delete from security_signals where actor_sub = 'zzz-v12-actor'");
    }

    @Test
    void v11ConsentRegrantColumnsAndChecksHold() throws Exception {
        long p = newPatient();
        Timestamp now = Timestamp.from(Instant.parse("2026-10-14T16:00:00Z"));
        String sql = "insert into notification_outbox (patient_id, channel, template_key, language, status, automated, attempts, "
                + "next_attempt_at, created_at, created_by_sub, updated_at, recipient_enc) values (?, 'EMAIL', ?, 'FR', 'PENDING', false, 0, ?, ?, 'm', ?, 'x')";
        jdbc.update(sql, p, "CONTACT_CHANGED_NOTICE", now, now, now);
        var ex = assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql, p, "BOGUS", now, now, now));
        assertTrue(ex.getMessage().toLowerCase().contains("notification_outbox_template_key_check"), ex.getMessage());
        jdbc.update("insert into notification_outbox (patient_id, channel, template_key, language, status, automated, attempts, next_attempt_at, created_at, created_by_sub, updated_at) "
                + "values (?, 'EMAIL', 'FOLLOW_UP_LINK', 'FR', 'PENDING', false, 0, ?, ?, 'm', ?)", p, now, now, now);
        for (String action : List.of("CONTACT_CONSENT_REGRANTED", "CONTACT_CHANGE_NOTICE_QUEUED", "ACCESS_LINK_CODE_COPIED")) {
            jdbc.update("insert into audit_events (occurred_at, actor_sub, action, resource_type) values (?, 'm', ?, 'PATIENT')", now, action);
        }
        assertEquals("SECOND_PERSON", jdbc.queryForObject("select consent_regrant_policy from clinic_settings limit 1", String.class));
        var ex2 = assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("update clinic_settings set consent_regrant_policy = 'BOGUS'"));
        assertTrue(ex2.getMessage().toLowerCase().contains("clinic_settings_consent_regrant_policy_check"), ex2.getMessage());
        // these JDBC rows have no @Version value: never leave a PENDING one for another test's dispatcher run
        jdbc.update("delete from notification_outbox where patient_id = ?", p);
    }

    private long followUpWithAlerts() throws Exception {
        long p = newPatient();
        JsonNode f = newFollowUp(p, "VISCERAL_SURGERY", "2026-10-13", null);
        mockMvc.perform(post("/api/public/q/" + f.get("accessCode").asText()).contentType(MediaType.APPLICATION_JSON)
                .content(checkInBody(8, 38.4, true))).andExpect(status().isCreated());
        return jdbc.queryForObject("select follow_up_id from alerts where patient_id = ? limit 1", Long.class, p);
    }

    private void insertAlert(long patientFollowUp, String type, Long checkInId, String linkId, String answer, String missed) {
        long patientId = jdbc.queryForObject("select patient_id from follow_ups where id = ?", Long.class, patientFollowUp);
        jdbc.update("insert into alerts (patient_id, follow_up_id, check_in_id, alert_type, missed_date, link_id, answer_value, severity, "
                        + "message_en, message_fr, status, created_at, version) values (?, ?, ?, ?, " + (missed == null ? "null" : "date '" + missed + "'")
                        + ", ?, ?, 'MEDIUM', 'm', 'm', 'OPEN', ?, 0)",
                patientId, patientFollowUp, checkInId, type, linkId, answer, Timestamp.from(Instant.parse("2026-10-14T16:00:00Z")));
    }

    @Test
    void anInvalidAlertTypeIsRejected() throws Exception {
        long fu = followUpWithAlerts();
        Long checkIn = jdbc.queryForObject("select check_in_id from alerts where follow_up_id = ? limit 1", Long.class, fu);
        var ex = assertThrows(DataIntegrityViolationException.class,
                () -> insertAlert(fu, "BOGUS", checkIn, "PAIN", "9", null));
        assertTrue(ex.getMessage().toLowerCase().contains("alerts_alert_type_check"), ex.getMessage());
    }

    @Test
    void theAlertShapeCheckHolds() throws Exception {
        long fu = followUpWithAlerts();
        Long checkIn = jdbc.queryForObject("select check_in_id from alerts where follow_up_id = ? limit 1", Long.class, fu);
        // a missed check-in must not have a check-in; an answer alert must not have a missed date
        assertThrows(DataIntegrityViolationException.class, () -> insertAlert(fu, "MISSED_CHECKIN", checkIn, null, null, "2026-10-10"));
        assertThrows(DataIntegrityViolationException.class, () -> insertAlert(fu, "MISSED_CHECKIN", null, null, null, null));
        assertThrows(DataIntegrityViolationException.class, () -> insertAlert(fu, "CHECK_IN_ANSWER", checkIn, "PAIN", "9", "2026-10-10"));
        assertThrows(DataIntegrityViolationException.class, () -> insertAlert(fu, "CHECK_IN_ANSWER", null, "PAIN", "9", null));
    }

    @Test
    void missedDateIsUniquePerFollowUpAndNullsAreFree() throws Exception {
        long fu = followUpWithAlerts();
        // several answer alerts of one check-in have a null missed_date: allowed
        assertTrue(jdbc.queryForObject("select count(*) from alerts where follow_up_id = ? and missed_date is null", Integer.class, fu) > 1);
        insertAlert(fu, "MISSED_CHECKIN", null, null, null, "2026-10-11");
        var ex = assertThrows(DataIntegrityViolationException.class, () -> insertAlert(fu, "MISSED_CHECKIN", null, null, null, "2026-10-11"));
        assertTrue(ex.getMessage().toLowerCase().contains("uk_alerts_follow_up_missed_date"), ex.getMessage());
        insertAlert(fu, "MISSED_CHECKIN", null, null, null, "2026-10-12");
    }

    @Test
    void auditEnumChecksCoverTheNewValues() {
        for (String action : List.of("STAFF_ROLE_CHANGED", "STAFF_BOOTSTRAPPED", "ACCESS_DENIED", "CONTACT_PREFERENCES_UPDATED",
                "NOTIFICATION_REQUESTED", "NOTIFICATION_SETTINGS_UPDATED", "RETENTION_SETTINGS_UPDATED", "RETENTION_DRY_RUN", "RETENTION_PURGE")) {
            jdbc.update("insert into audit_events (occurred_at, actor_sub, action, resource_type) values (?, 'm', ?, 'ENDPOINT')",
                    Timestamp.from(Instant.parse("2026-10-14T16:00:00Z")), action);
        }
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "insert into audit_events (occurred_at, actor_sub, action, resource_type) values (?, 'm', 'NOPE', 'PATIENT')",
                Timestamp.from(Instant.parse("2026-10-14T16:00:00Z"))));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "insert into audit_events (occurred_at, actor_sub, action, resource_type) values (?, 'm', 'PATIENT_UPDATED', 'NOPE')",
                Timestamp.from(Instant.parse("2026-10-14T16:00:00Z"))));
    }

    @Test
    void v7ArrivalColumnsAndChecksHold() {
        java.sql.Timestamp now = Timestamp.from(Instant.parse("2026-10-14T16:00:00Z"));
        for (String action : List.of("APPOINTMENT_VIEWED", "APPOINTMENT_LIST_VIEWED", "APPOINTMENT_ARRIVED",
                "APPOINTMENT_ARRIVAL_UNDONE", "ACCESS_LINK_ISSUED")) {
            jdbc.update("insert into audit_events (occurred_at, actor_sub, action, resource_type, actor_role) values (?, 'm', ?, 'APPOINTMENT', 'RECEPTION')",
                    now, action);
        }
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "insert into audit_events (occurred_at, actor_sub, action, resource_type) values (?, 'm', 'APPOINTMENT_ARRIVED', 'NOPE')", now));
        // the old values survive the re-created constraints
        jdbc.update("insert into audit_events (occurred_at, actor_sub, action, resource_type) values (?, 'm', 'RETENTION_PURGE', 'RETENTION')", now);
        jdbc.update("insert into audit_events (occurred_at, actor_sub, action, resource_type) values (?, 'm', 'PATIENT_UPDATED', 'PATIENT')", now);
        for (String kind : List.of("APPOINTMENT_ARRIVED", "APPOINTMENT_ARRIVAL_UNDONE", "NOTE_ADDED")) {
            assertEquals(1, jdbc.queryForObject("select count(*) from information_schema.check_constraints where constraint_name = 'patient_activity_kind_check' and check_clause like ?",
                    Integer.class, "%" + kind + "%"), kind);
        }
    }

    @Test
    void v7ArrivalShapeAndSourceChecks() throws Exception {
        long p = newPatient();
        long a = newAppointment(p, "GENERAL_CONSULT", "ORTHOPEDIC_SURGERY", "2026-10-20T10:00:00").get("appointment").get("id").asLong();
        // the default is "not arrived" and not a walk-in
        assertEquals(Boolean.FALSE, jdbc.queryForObject("select walk_in from appointments where id = ?", Boolean.class, a));
        // a timestamp without a source, and a source without a timestamp, are both rejected
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("update appointments set arrived_at = ? where id = ?",
                Timestamp.from(Instant.parse("2026-10-14T16:00:00Z")), a));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("update appointments set arrival_source = 'DESK' where id = ?", a));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "update appointments set arrived_at = ?, arrival_source = 'FAX' where id = ?", Timestamp.from(Instant.parse("2026-10-14T16:00:00Z")), a));
        jdbc.update("update appointments set arrived_at = ?, arrival_source = 'DESK' where id = ?", Timestamp.from(Instant.parse("2026-10-14T16:00:00Z")), a);
    }

    @Test
    void v9DropsTheMaskColumnAndKeepsTheFilesWhenUpgradingFromV8() throws Exception {
        String url = "jdbc:h2:mem:v9mask" + uniq() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1";
        String[] locations = {"classpath:db/migration/h2", "classpath:db/migration/common"};
        Flyway.configure().dataSource(url, "sa", "").locations(locations).target("8").load().migrate();
        try (var con = java.sql.DriverManager.getConnection(url, "sa", "")) {
            con.createStatement().executeUpdate("insert into patients (first_name, last_name, health_number_masked) values ('Zzz-Test', 'V8', '\u2022\u2022\u2022\u2022 \u2022\u2022\u2022\u2022 \u2022\u202212')");
            con.createStatement().executeUpdate("insert into clinic_settings (id, name, province, default_language, notify_high, notify_medium, version) values (1, 'Zzz-Test clinic', 'QC', 'FR', true, true, 0)");
            con.createStatement().executeUpdate("insert into staff_members (display_name, role, access_role, active, created_at, created_by_sub, updated_at, updated_by_sub, version) "
                    + "values ('Zzz-Test staff', 'OTHER', 'NURSE', true, now(), 'm', now(), 'm', 0)");
            Flyway.configure().dataSource(url, "sa", "").locations(locations).load().migrate();
            var rs = con.createStatement().executeQuery("select count(*) from patients where last_name = 'V8'");
            assertTrue(rs.next());
            assertEquals(1, rs.getInt(1), "the file survives");
            rs = con.createStatement().executeQuery("select count(*) from information_schema.columns where table_name = 'patients' and column_name = 'health_number_masked'");
            assertTrue(rs.next());
            assertEquals(0, rs.getInt(1), "the mask column is gone");
            // existing rows get the safe defaults
            rs = con.createStatement().executeQuery("select collect_gender, collect_address, message_wording from clinic_settings where id = 1");
            assertTrue(rs.next());
            assertFalse(rs.getBoolean(1));
            assertFalse(rs.getBoolean(2));
            assertEquals("NEUTRAL", rs.getString(3));
            rs = con.createStatement().executeQuery("select privacy_officer from staff_members");
            assertTrue(rs.next());
            assertFalse(rs.getBoolean(1));
        }
    }

    @Test
    void v10CopiesTheLinkContextOntoMessagesAndClosesReceptionLinksWhenUpgradingFromV9() throws Exception {
        String url = "jdbc:h2:mem:v10link" + uniq() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1";
        String[] locations = {"classpath:db/migration/h2", "classpath:db/migration/common"};
        Flyway.configure().dataSource(url, "sa", "").locations(locations).target("9").load().migrate();
        try (var con = java.sql.DriverManager.getConnection(url, "sa", "")) {
            var st = con.createStatement();
            st.execute("SET REFERENTIAL_INTEGRITY FALSE"); // the links point at fake follow-up/appointment ids 77/88 (this in-memory DB is private to the test)
            st.executeUpdate("insert into patients (first_name, last_name) values ('Zzz-Test', 'V10')");
            st.executeUpdate("insert into staff_members (display_name, role, access_role, active, auth0subject, created_at, created_by_sub, updated_at, updated_by_sub, version) "
                    + "values ('Zzz-Test reception', 'OTHER', 'RECEPTION', true, 'zzz|reception', now(), 'm', now(), 'm', 0)");
            st.executeUpdate("insert into staff_members (display_name, role, access_role, active, auth0subject, created_at, created_by_sub, updated_at, updated_by_sub, version) "
                    + "values ('Zzz-Test nurse', 'OTHER', 'NURSE', true, 'zzz|nurse', now(), 'm', now(), 'm', 0)");
            st.executeUpdate("insert into patient_access_links (kind, code_hash, created_at, created_by) values ('FOLLOW_UP', '" + "a".repeat(64) + "', now(), 'zzz|reception')");
            st.executeUpdate("insert into patient_access_links (kind, code_hash, created_at, created_by, follow_up_id) values ('FOLLOW_UP', '" + "b".repeat(64) + "', now(), 'zzz|nurse', 77)");
            st.executeUpdate("insert into patient_access_links (kind, code_hash, created_at, created_by, appointment_id) values ('APPOINTMENT', '" + "c".repeat(64) + "', now(), 'system', 88)");
            var rs = st.executeQuery("select id from patient_access_links order by id");
            long[] ids = new long[3];
            for (int i = 0; i < 3; i++) { assertTrue(rs.next()); ids[i] = rs.getLong(1); }
            st.executeUpdate("insert into patient_messages (patient_id, sender, body, created_at, access_link_id) select id, 'PATIENT', 'zzz', now(), " + ids[1] + " from patients where last_name = 'V10'");
            st.executeUpdate("insert into patient_messages (patient_id, sender, body, created_at, access_link_id) select id, 'PATIENT', 'zzz2', now(), " + ids[2] + " from patients where last_name = 'V10'");
            st.executeUpdate("insert into patient_messages (patient_id, sender, body, created_at) select id, 'STAFF', 'zzz', now() from patients where last_name = 'V10'");
            Flyway.configure().dataSource(url, "sa", "").locations(locations).load().migrate();
            rs = st.executeQuery("select opens_thread from patient_access_links order by id");
            assertTrue(rs.next()); assertFalse(rs.getBoolean(1), "reception link is closed");
            assertTrue(rs.next()); assertTrue(rs.getBoolean(1), "nurse link opens the thread");
            assertTrue(rs.next()); assertTrue(rs.getBoolean(1), "system link opens the thread");
            rs = st.executeQuery("select sender, follow_up_id, appointment_id from patient_messages order by id");
            assertTrue(rs.next());
            assertEquals("PATIENT", rs.getString(1));
            assertEquals(77L, rs.getLong(2), "follow-up link context is copied");
            rs.getLong(3); assertTrue(rs.wasNull());
            assertTrue(rs.next());
            rs.getLong(2); assertTrue(rs.wasNull());
            assertEquals(88L, rs.getLong(3), "appointment link context is copied");
            assertTrue(rs.next());
            rs.getLong(2); assertTrue(rs.wasNull(), "staff message keeps both contexts null");
            rs.getLong(3); assertTrue(rs.wasNull());
        }
    }

    @Test
    void v10AuditCheckAcceptsTheCodeDisplayActions() {
        java.sql.Timestamp now = Timestamp.from(Instant.parse("2026-10-14T16:00:00Z"));
        for (String action : List.of("ACCESS_LINK_CODE_SHOWN", "ACCESS_LINK_CODE_COPIED", "ACCESS_LINK_REVOKED", "PRIVACY_GATE_CHANGED")) {
            jdbc.update("insert into audit_events (occurred_at, actor_sub, action, resource_type) values (?, 'm', ?, 'ACCESS_LINK')", now, action);
        }
        assertEquals(Boolean.TRUE, jdbc.queryForObject("select count(*) > 0 from information_schema.columns where table_name = 'patient_access_links' and column_name = 'opens_thread'", Boolean.class));
    }

    @Test
    void v9HasNoMaskColumnAndTheGatesStartOff() {
        assertEquals(0, jdbc.queryForObject("select count(*) from information_schema.columns where table_name = 'patients' and column_name like '%mask%'", Integer.class));
        assertEquals(List.of("HEALTH_CARD_CAPTURE", "NAM_COLLECTION"), jdbc.queryForList("select gate from privacy_gates order by gate", String.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from privacy_gates where enabled or decision_ref is not null or decided_at is not null", Integer.class));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("insert into privacy_gates (gate) values ('PORTAL')"));
    }

    @Test
    void v9SettingsColumnsAndTheWordingCheck() {
        jdbc.update("insert into clinic_settings (id, name, province, default_language, notify_high, notify_medium, version) "
                + "select 1, 'Aftercare clinic', 'QC', 'FR', true, true, 0 where not exists (select 1 from clinic_settings where id = 1)");
        jdbc.update("update clinic_settings set message_wording = 'STANDARD' where id = 1");
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("update clinic_settings set message_wording = 'LOUD' where id = 1"));
        jdbc.update("update clinic_settings set message_wording = 'NEUTRAL', collect_gender = false, collect_address = false where id = 1");
        assertEquals(Boolean.FALSE, jdbc.queryForObject("select privacy_officer from staff_members limit 1", Boolean.class));
    }

    @Test
    void v9AuditAndTimelineChecksCoverTheNewValues() {
        java.sql.Timestamp now = Timestamp.from(Instant.parse("2026-10-14T16:00:00Z"));
        for (String action : List.of("PATIENT_LIST_VIEWED", "PATIENT_DATA_VIEWED", "AGGREGATE_VIEWED", "FOLLOW_UP_CREATED", "FOLLOW_UP_CLOSED",
                "APPOINTMENT_CREATED", "APPOINTMENT_UPDATED", "APPOINTMENT_STATUS_CHANGED", "APPOINTMENT_DELETED", "ALERT_ACKNOWLEDGED",
                "ALERT_RESOLVED", "LINK_OPENED", "LINK_SUBMITTED", "LINK_THREAD_VIEWED", "LINK_LOOKUP_FAILED", "ACCESS_LINK_REVOKED",
                "PRIVACY_GATE_CHANGED", "APPOINTMENT_CARD_NOTED", "PATIENT_CREATED")) {
            jdbc.update("insert into audit_events (occurred_at, actor_sub, action, resource_type) values (?, 'm', ?, 'PATIENT')", now, action);
        }
        for (String resource : List.of("FOLLOW_UP", "CHECK_IN", "ALERT", "ACCESS_LINK", "REPORT", "SETTINGS", "APPOINTMENT")) {
            jdbc.update("insert into audit_events (occurred_at, actor_sub, action, resource_type) values (?, 'm', 'PATIENT_FILE_VIEWED', ?)", now, resource);
        }
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "insert into audit_events (occurred_at, actor_sub, action, resource_type) values (?, 'm', 'LINK_PEEKED', 'PATIENT')", now));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "insert into audit_events (occurred_at, actor_sub, action, resource_type) values (?, 'm', 'PATIENT_FILE_VIEWED', 'NOPE')", now));
        assertEquals(1, jdbc.queryForObject("select count(*) from information_schema.check_constraints where constraint_name = 'patient_activity_kind_check' and check_clause like '%ACCESS_LINK_REVOKED%'", Integer.class));
        assertEquals(1, jdbc.queryForObject("select count(*) from information_schema.check_constraints where constraint_name = 'patient_activity_kind_check' and check_clause like '%APPOINTMENT_ARRIVED%'", Integer.class));
    }

    @Test
    void v8ConstraintsHold() throws Exception {
        java.sql.Timestamp now = Timestamp.from(Instant.parse("2026-10-14T16:00:00Z"));
        for (String action : List.of("PATIENT_CREATED", "PATIENT_SEARCHED", "HEALTH_CARD_UPDATED", "DUPLICATE_OVERRIDDEN",
                "DUPLICATE_FLAGGED", "DUPLICATE_FLAG_CLEARED", "SEARCH_LIMIT_REACHED", "APPOINTMENT_CARD_NOTED", "APPOINTMENT_ARRIVED", "ACCESS_LINK_ISSUED")) {
            jdbc.update("insert into audit_events (occurred_at, actor_sub, action, resource_type, probe_hash) values (?, 'm', ?, 'PATIENT', ?)",
                    now, action, "0".repeat(64));
        }
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "insert into audit_events (occurred_at, actor_sub, action, resource_type) values (?, 'm', 'NOPE', 'PATIENT')", now));
        long p = newPatient();
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("update patients set health_card_expiry_year = 2027 where id = ?", p));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("update patients set health_card_expiry_year = 1999, health_card_expiry_month = 3 where id = ?", p));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("update patients set health_card_expiry_year = 2027, health_card_expiry_month = 13 where id = ?", p));
        jdbc.update("update patients set health_card_expiry_year = 2027, health_card_expiry_month = 3, health_card_expiry_source = 'STAFF', "
                + "health_number_set_source = 'DESK', health_number_shared_reason = 'OTHER' where id = ?", p);
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("update patients set health_number_set_source = 'FAX' where id = ?", p));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("update patients set health_number_shared_reason = 'NOPE' where id = ?", p));
        long a = newAppointment(p, "GENERAL_CONSULT", "ORTHOPEDIC_SURGERY", "2026-10-20T10:00:00").get("appointment").get("id").asLong();
        jdbc.update("update appointments set card_note = 'NO_CARD' where id = ?", a);
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("update appointments set card_note = 'LOST' where id = ?", a));
        // a walk-in may have no questionnaire
        jdbc.update("update appointments set questionnaire_id = null where id = ?", a);
        // duplicate flags: ordered pair, known status
        jdbc.update("insert into patient_duplicate_flags (patient_id, other_patient_id, status, flagged_at, flagged_by_sub) values (1, 2, 'OPEN', ?, 'm')", now);
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "insert into patient_duplicate_flags (patient_id, other_patient_id, status, flagged_at, flagged_by_sub) values (5, 3, 'OPEN', ?, 'm')", now));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "insert into patient_duplicate_flags (patient_id, other_patient_id, status, flagged_at, flagged_by_sub) values (3, 5, 'DONE', ?, 'm')", now));
        jdbc.update("delete from patient_duplicate_flags where patient_id = 1 and other_patient_id = 2");
    }

    @Test
    void v2BackfilledNoStaffWithoutAnAccessRole() {
        assertEquals(0, jdbc.queryForObject("select count(*) from staff_members where access_role is null", Integer.class));
    }
}
