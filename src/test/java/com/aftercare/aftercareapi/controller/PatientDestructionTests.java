package com.aftercare.aftercareapi.controller;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.Enums.AppointmentStatus;
import com.aftercare.aftercareapi.Services.DocumentStorage;
import com.aftercare.aftercareapi.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MvcResult;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** PRIV-A-10 acceptance 4, 5, 6, 8: destroying a whole patient file, in one transaction, with a proof that holds no name. */
class PatientDestructionTests extends IntegrationTest {

    @MockitoSpyBean DocumentStorage storage;
    @Autowired com.aftercare.aftercareapi.Services.PatientDestructionService destructions;

    private final List<Long> outboxToClean = new ArrayList<>();
    private ListAppender<ILoggingEvent> logs;

    @BeforeEach
    void captureLogs() {
        logs = new ListAppender<>();
        logs.start();
        ((Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME)).addAppender(logs);
    }

    @AfterEach
    void cleanUp() {
        ((Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME)).detachAppender(logs);
        Mockito.reset(storage);
        for (Long id : outboxToClean) {
            jdbc.update("delete from notification_outbox where id = ?", id);
        }
    }

    private record File(long patient, String lastName, String firstName, long followUp, long appointment, String docKey, long otherLow,
                        long otherHigh) {
    }

    private static String letters() {
        return uniqueSuffix().replaceAll("[0-9]", "q");
    }

    private long id(JsonNode n) {
        return n.get("id").asLong();
    }

    /** One of every child type, all in the past (nothing open). Fake data only. */
    private File fullFile() throws Exception {
        String last = "Zzz-Destroy-" + letters();
        String first = "Zzz-Test-" + letters();
        long p = newPatientMinimal(first, last);
        String nam = uniqueNam();
        assertEquals(200, call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/patients/" + p + "/health-number")
                .contentType(MediaType.APPLICATION_JSON).content("{\"healthNumber\":\"" + nam + "\"}")).getResponse().getStatus());

        // a closed follow-up with a check-in, alerts and a link
        JsonNode fu = newFollowUp(p, "VISCERAL_SURGERY", "2026-10-13", 7);
        long followUp = fu.get("followUp").get("id").asLong();
        mockMvc.perform(post("/api/public/q/" + fu.get("accessCode").asText()).contentType(MediaType.APPLICATION_JSON)
                .content(checkInBody(8, 38.4, true))).andExpect(status().isCreated());
        assertEquals(200, call(post("/api/follow-ups/" + followUp + "/close")).getResponse().getStatus());

        // an appointment with an intake (flags) and a link, finished and in the past
        JsonNode a = newAppointment(p, "SURGERY", "ORTHOPEDIC_SURGERY", "2026-10-16T08:00:00");
        long appt = a.get("appointment").get("id").asLong();
        mockMvc.perform(post("/api/public/q/" + a.get("accessCode").asText()).contentType(MediaType.APPLICATION_JSON)
                .content(intakeBody(SURGERY_URL, true, true, true))).andExpect(status().isCreated());
        jdbc.update("update appointments set status = 'COMPLETED', scheduled_at = ? where id = ?", Timestamp.from(Instant.parse("2026-10-01T12:00:00Z")), appt);

        call(post("/api/patients/" + p + "/notes").contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"zzz note\"}"));
        String[][] medical = {
                {"allergies", "{\"substance\":\"Zzz-Test\",\"severity\":\"MILD\",\"reaction\":null}"},
                {"medications", "{\"name\":\"Zzz-Test\",\"dose\":null,\"frequency\":null,\"startDate\":null}"},
                {"procedures", "{\"name\":\"Zzz-Test\",\"performedOn\":\"2026-10-01\",\"surgeonStaffId\":null,\"surgeonName\":null}"},
                {"diagnoses", "{\"description\":\"Zzz-Test\",\"icd10Code\":null,\"diagnosedOn\":null}"}};
        for (String[] m : medical) {
            assertEquals(201, call(post("/api/patients/" + p + "/" + m[0]).contentType(MediaType.APPLICATION_JSON).content(m[1])).getResponse().getStatus());
        }
        long doc = id(json(call(multipart("/api/patients/" + p + "/documents", pdfFile("zzz-secret-name.pdf"), "OTHER", "zzz title"))));
        String key = jdbc.queryForObject("select storage_key from patient_documents where id = ?", String.class, doc);
        jdbc.update("insert into patient_messages (patient_id, sender, body, created_at) values (?, 'PATIENT', 'zzz hello', ?)", p, Timestamp.from(Instant.parse("2026-10-02T12:00:00Z")));
        assertEquals(201, call(post("/api/patients/" + p + "/emergency-contacts").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Zzz-Test Luc\",\"relationship\":\"Spouse\",\"phone\":\"514-555-0144\",\"preferredLanguage\":\"FR\"}")).getResponse().getStatus());
        long staff = jdbc.queryForObject("select id from staff_members where auth0subject = ?", Long.class, SUB_NURSE);
        assertEquals(201, call(post("/api/patients/" + p + "/care-team").contentType(MediaType.APPLICATION_JSON)
                .content("{\"staffId\":" + staff + ",\"role\":null}")).getResponse().getStatus());
        outboxToClean.add(insertOutbox(p, "APPOINTMENT_LINK", "SENT", false, Instant.parse("2026-10-02T12:00:00Z"), null, appt, null));

        // duplicate flags in BOTH columns (this patient is the smaller id of one pair and the larger of another)
        long low = newPatientMinimal("Zzz-Test", "Zzz-Low-" + letters());
        long high = newPatientMinimal("Zzz-Test", "Zzz-High-" + letters());
        flag(Math.min(p, low), Math.max(p, low));
        flag(Math.min(p, high), Math.max(p, high));
        jdbc.update("insert into communication_register (patient_id, communicated_on, nature, recipient_kind, recipient_name, purpose, justification, "
                + "source, recorded_at, recorded_by_sub) values (?, date '2026-10-01', 'OTHER', 'OTHER', 'Zzz-Test Dest', 'zzz', 'zzz', 'MANUAL', ?, 'zzz')",
                p, Timestamp.from(Instant.parse("2026-10-02T12:00:00Z")));
        jdbc.update("insert into patient_access_restrictions (patient_id, target_kind, target_staff_id, target_role, sections, notice_received_on, "
                + "consequences_explained, recorded_at, recorded_by_sub) values (?, 'ROLE', null, 'RECEPTION', 'MEDICAL', date '2026-10-01', true, ?, 'zzz')",
                p, Timestamp.from(Instant.parse("2026-10-02T12:00:00Z")));
        long restriction = jdbc.queryForObject("select max(id) from patient_access_restrictions where patient_id = ?", Long.class, p);
        jdbc.update("insert into patient_restriction_overrides (patient_id, staff_id, restriction_id, reason, started_at, expires_at) values (?, ?, ?, 'LIFE_OR_INTEGRITY_AT_RISK', ?, ?)",
                p, staff, restriction, Timestamp.from(Instant.parse("2026-10-02T12:00:00Z")), Timestamp.from(Instant.parse("2026-10-02T13:00:00Z")));
        return new File(p, last, first, followUp, appt, key, low, high);
    }

    private void flag(long a, long b) {
        jdbc.update("insert into patient_duplicate_flags (patient_id, other_patient_id, status, flagged_at, flagged_by_sub) values (?, ?, 'OPEN', ?, 'zzz')",
                a, b, Timestamp.from(Instant.parse("2026-10-02T12:00:00Z")));
    }

    /** Every per-patient table with its row count for the file, in one list so the same check runs before and after. */
    private long rows(File f) {
        long p = f.patient();
        String fu = "(select id from follow_ups where patient_id = " + p + ")";
        String ap = "(select id from appointments where patient_id = " + p + ")";
        String in = "(select id from appointment_intakes where appointment_id in " + ap + ")";
        long total = 0;
        for (String sql : List.of(
                "select count(*) from alerts where patient_id = " + p,
                "select count(*) from check_ins where follow_up_id in " + fu,
                "select count(*) from follow_ups where patient_id = " + p,
                "select count(*) from appointments where patient_id = " + p,
                "select count(*) from appointment_intakes where appointment_id in " + ap,
                "select count(*) from appointment_intake_flags where intake_id in " + in,
                "select count(*) from patient_access_links where follow_up_id in " + fu + " or appointment_id in " + ap,
                "select count(*) from care_notes where patient_id = " + p,
                "select count(*) from patient_allergies where patient_id = " + p,
                "select count(*) from patient_medications where patient_id = " + p,
                "select count(*) from patient_procedures where patient_id = " + p,
                "select count(*) from patient_diagnoses where patient_id = " + p,
                "select count(*) from patient_documents where patient_id = " + p,
                "select count(*) from document_blobs where id = '" + f.docKey() + "'",
                "select count(*) from patient_messages where patient_id = " + p,
                "select count(*) from emergency_contacts where patient_id = " + p,
                "select count(*) from care_team_assignments where patient_id = " + p,
                "select count(*) from notification_outbox where patient_id = " + p,
                "select count(*) from patient_activity where patient_id = " + p,
                "select count(*) from patient_duplicate_flags where patient_id = " + p,
                "select count(*) from patient_duplicate_flags where other_patient_id = " + p,
                "select count(*) from communication_register where patient_id = " + p,
                "select count(*) from patient_access_restrictions where patient_id = " + p,
                "select count(*) from patient_restriction_overrides where patient_id = " + p,
                "select count(*) from patients where id = " + p)) {
            total += jdbc.queryForObject(sql, Long.class);
        }
        return total;
    }

    private List<String> populatedTables(File f) {
        // names the tables that still hold rows, for a readable failure
        List<String> out = new ArrayList<>();
        long p = f.patient();
        for (String[] t : new String[][]{{"alerts", "patient_id"}, {"follow_ups", "patient_id"}, {"appointments", "patient_id"}, {"care_notes", "patient_id"},
                {"patient_allergies", "patient_id"}, {"patient_medications", "patient_id"}, {"patient_procedures", "patient_id"},
                {"patient_diagnoses", "patient_id"}, {"patient_documents", "patient_id"}, {"patient_messages", "patient_id"},
                {"emergency_contacts", "patient_id"}, {"care_team_assignments", "patient_id"}, {"notification_outbox", "patient_id"},
                {"patient_activity", "patient_id"}, {"patient_duplicate_flags", "patient_id"}, {"patient_duplicate_flags", "other_patient_id"},
                {"communication_register", "patient_id"}, {"patient_access_restrictions", "patient_id"}, {"patient_restriction_overrides", "patient_id"},
                {"patients", "id"}}) {
            if (jdbc.queryForObject("select count(*) from " + t[0] + " where " + t[1] + " = ?", Long.class, p) > 0) out.add(t[0] + "." + t[1]);
        }
        return out;
    }

    private MvcResult preview(long id) throws Exception {
        return as(asRole(AccessRole.ADMIN), get("/api/patients/" + id + "/destruction-preview"));
    }

    private MvcResult destroy(long id, String body) throws Exception {
        return as(asRole(AccessRole.ADMIN), post("/api/patients/" + id + "/destroy").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String body(String reason, String last) {
        return "{\"reason\":\"" + reason + "\",\"confirmLastName\":\"" + last + "\"}";
    }

    @Test
    void previewCountsMatchAndTheDestroyLeavesNoRowAndOneProof() throws Exception {
        File f = fullFile();
        long before = rows(f);
        assertTrue(before > 20, "the fixture holds one of every child: " + before);

        MvcResult pr = preview(f.patient());
        assertEquals(200, pr.getResponse().getStatus(), pr.getResponse().getContentAsString());
        JsonNode counts = json(pr).get("counts");
        assertEquals(1, counts.get("followUps").asInt());
        assertEquals(1, counts.get("checkIns").asInt());
        assertTrue(counts.get("alerts").asInt() >= 1);
        assertEquals(1, counts.get("appointments").asInt());
        assertEquals(1, counts.get("intakes").asInt());
        assertEquals(1, counts.get("notes").asInt());
        assertEquals(4, counts.get("medicalItems").asInt());
        assertEquals(1, counts.get("documents").asInt());
        assertEquals(1, counts.get("messages").asInt());
        assertEquals(1, counts.get("contacts").asInt());
        assertEquals(1, counts.get("careTeam").asInt());
        assertEquals(1, counts.get("notifications").asInt());
        assertEquals(2, counts.get("accessLinks").asInt());
        assertEquals(2, counts.get("duplicateFlags").asInt());
        assertEquals(1, counts.get("communications").asInt());
        assertEquals(2, counts.get("restrictions").asInt());
        assertEquals(0, json(pr).get("openItems").get("activeFollowUps").asInt());
        assertEquals(0, json(pr).get("openItems").get("futureAppointments").asInt());
        assertEquals(1, auditCount(f.patient(), "PATIENT_DESTRUCTION_PREVIEWED"));
        assertFalse(pr.getResponse().getContentAsString().contains(f.lastName()), "the preview never names the patient");

        MvcResult r = destroy(f.patient(), body("CREATED_IN_ERROR", f.lastName().toLowerCase()));
        assertEquals(200, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        JsonNode out = json(r);
        assertTrue(out.get("destructionId").asLong() > 0);
        assertEquals(counts, out.get("counts"));

        assertEquals(List.of(), populatedTables(f));
        assertEquals(0, rows(f), "every table holds 0 rows for the destroyed file");
        assertEquals(0, jdbc.queryForObject("select count(*) from document_blobs where id = ?", Long.class, f.docKey()));
        // the proof: id + counts + reason + actor, no name
        var proof = jdbc.queryForMap("select patient_id, reason, counts, destroyed_by_sub from patient_destructions where id = ?", out.get("destructionId").asLong());
        assertEquals(f.patient(), ((Number) proof.get("patient_id")).longValue());
        assertEquals("CREATED_IN_ERROR", proof.get("reason"));
        assertEquals(SUB_ADMIN, proof.get("destroyed_by_sub"));
        String text = proof.toString();
        assertFalse(text.toLowerCase().contains(f.lastName().toLowerCase()) || text.toLowerCase().contains(f.firstName().toLowerCase()), text);
        assertEquals(1, auditCount(f.patient(), "PATIENT_FILE_DESTROYED"));
        assertEquals("reason=CREATED_IN_ERROR", jdbc.queryForObject("select detail from audit_events where action = 'PATIENT_FILE_DESTROYED' and patient_id = ?", String.class, f.patient()));
        // the other two files of the flagged pairs are untouched
        assertEquals(2, jdbc.queryForObject("select count(*) from patients where id in (?, ?)", Long.class, f.otherLow(), f.otherHigh()));
        assertEquals(404, call(get("/api/patients/" + f.patient())).getResponse().getStatus());
        // a second destroy is a 404 and writes no second proof
        assertEquals(404, destroy(f.patient(), body("CREATED_IN_ERROR", f.lastName())).getResponse().getStatus());
        assertEquals(1, jdbc.queryForObject("select count(*) from patient_destructions where patient_id = ?", Long.class, f.patient()));
    }

    @Test
    void theProofListIsClinicWideWithoutNamesAndHasACsv() throws Exception {
        File f = fullFile();
        assertEquals(200, destroy(f.patient(), body("PATIENT_REQUEST", f.lastName())).getResponse().getStatus());
        MvcResult list = as(asRole(AccessRole.ADMIN), get("/api/settings/destructions"));
        assertEquals(200, list.getResponse().getStatus());
        JsonNode first = json(list).get(0);
        assertEquals(f.patient(), first.get("patientId").asLong());
        assertEquals("PATIENT_REQUEST", first.get("reason").asText());
        assertEquals("Test Admin", first.get("destroyedByName").asText());
        assertEquals(1, first.get("counts").get("followUps").asLong(), "same object shape as the preview counts");
        assertEquals(16, first.get("counts").size());
        String raw = list.getResponse().getContentAsString().toLowerCase();
        assertFalse(raw.contains(f.lastName().toLowerCase()) || raw.contains(f.firstName().toLowerCase()));
        MvcResult csv = as(asRole(AccessRole.ADMIN), get("/api/settings/destructions").param("format", "csv"));
        assertEquals(200, csv.getResponse().getStatus());
        assertTrue(csv.getResponse().getContentType().startsWith("text/csv"));
        String c = csv.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(c.contains("PATIENT_REQUEST") && c.contains("followUps=1"));
        assertFalse(c.toLowerCase().contains(f.lastName().toLowerCase()));
        assertEquals(400, as(asRole(AccessRole.ADMIN), get("/api/settings/destructions").param("format", "xml")).getResponse().getStatus());
    }

    @Test
    void anotherPatientsFileIsUntouched() throws Exception {
        File bystander = fullFile();
        File f = fullFile();
        long before = rows(bystander);
        assertEquals(200, destroy(f.patient(), body("CREATED_IN_ERROR", f.lastName())).getResponse().getStatus());
        assertEquals(0, rows(f));
        assertEquals(before, rows(bystander), "every row of the other file is still there");
    }

    @Test
    void twoDestroysAtOnceWriteOneProof() throws Exception {
        File f = fullFile();
        Mockito.doAnswer(i -> {
            Thread.sleep(400); // keeps the first destroy open while the second one arrives
            return i.callRealMethod();
        }).when(storage).delete(Mockito.anyString());
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.Callable<Integer> one = () -> destroy(f.patient(), body("CREATED_IN_ERROR", f.lastName())).getResponse().getStatus();
            List<Integer> got = new ArrayList<>();
            for (var r : pool.invokeAll(List.of(one, one))) got.add(r.get());
            assertEquals(List.of(200, 404), got.stream().sorted().toList());
        } finally {
            pool.shutdownNow();
        }
        assertEquals(1, jdbc.queryForObject("select count(*) from patient_destructions where patient_id = ?", Long.class, f.patient()));
        assertEquals(1, auditCount(f.patient(), "PATIENT_FILE_DESTROYED"));
    }

    @Test
    void aConfirmationWithoutLettersIsRefusedNotAServerError() throws Exception {
        File f = fullFile();
        long before = rows(f);
        for (String name : List.of("-", "'", "- -")) {
            MvcResult r = destroy(f.patient(), body("CREATED_IN_ERROR", name));
            assertEquals(400, r.getResponse().getStatus(), name);
            assertEquals("does not match", json(r).get("fieldErrors").get("confirmLastName").asText());
        }
        assertEquals(before, rows(f));
    }

    @Test
    void anyRestrictionOnTheCallerBlocksPreviewAndDestroy() throws Exception {
        File f = fullFile();
        as(asRole(AccessRole.ADMIN), get("/api/me")); // links the staff row
        long admin = jdbc.queryForObject("select id from staff_members where auth0subject = ?", Long.class, SUB_ADMIN);
        for (String section : List.of("DOCUMENTS", "DEMOGRAPHICS", "ALL")) {
            jdbc.update("delete from patient_restriction_overrides where patient_id = ?", f.patient());
            jdbc.update("delete from patient_access_restrictions where patient_id = ?", f.patient());
            jdbc.update("insert into patient_access_restrictions (patient_id, target_kind, target_staff_id, target_role, sections, notice_received_on, "
                    + "consequences_explained, recorded_at, recorded_by_sub) values (?, 'STAFF', ?, null, ?, date '2026-10-01', true, ?, 'zzz')",
                    f.patient(), admin, section, Timestamp.from(Instant.parse("2026-10-02T12:00:00Z")));
            long before = rows(f);
            assertEquals(403, preview(f.patient()).getResponse().getStatus(), section);
            MvcResult r = destroy(f.patient(), body("CREATED_IN_ERROR", f.lastName()));
            assertEquals(403, r.getResponse().getStatus(), section);
            assertEquals("RESTRICTED", json(r).get("error").asText());
            assertEquals(before, rows(f));
        }
    }

    @Test
    void theSweepRemovesLateRowsOfDestroyedFilesOnly() throws Exception {
        File bystander = fullFile();
        File f = fullFile();
        long before = rows(bystander);
        assertEquals(200, destroy(f.patient(), body("CREATED_IN_ERROR", f.lastName())).getResponse().getStatus());
        jdbc.update("insert into communication_register (patient_id, communicated_on, nature, recipient_kind, recipient_name, purpose, justification, "
                + "source, recorded_at, recorded_by_sub) values (?, date '2026-10-01', 'OTHER', 'OTHER', 'Zzz-Test Dest', 'zzz', 'zzz', 'MANUAL', ?, 'zzz')",
                f.patient(), Timestamp.from(Instant.parse("2026-10-02T12:00:00Z")));
        flag(Math.min(f.patient(), bystander.patient()), Math.max(f.patient(), bystander.patient()));
        assertEquals(2, destructions.sweepLateRows());
        assertEquals(0, rows(f));
        assertEquals(before, rows(bystander));
        assertEquals(0, destructions.sweepLateRows());
    }

    @Test
    void refusalsDeleteNothing() throws Exception {
        File f = fullFile();
        long before = rows(f);
        MvcResult wrong = destroy(f.patient(), body("CREATED_IN_ERROR", "Zzz-Other"));
        assertEquals(400, wrong.getResponse().getStatus());
        assertEquals("does not match", json(wrong).get("fieldErrors").get("confirmLastName").asText());
        assertFalse(wrong.getResponse().getContentAsString().contains(f.lastName()), "never echoes the stored name");
        MvcResult other = destroy(f.patient(), body("OTHER", f.lastName()));
        assertEquals(400, other.getResponse().getStatus());
        assertTrue(json(other).get("fieldErrors").has("reason"));
        assertEquals(400, destroy(f.patient(), "{}").getResponse().getStatus());
        assertEquals(400, destroy(f.patient(), body("CREATED_IN_ERROR", "  ")).getResponse().getStatus());
        assertEquals(404, destroy(999999, body("CREATED_IN_ERROR", "Zzz")).getResponse().getStatus());
        assertEquals(400, destroy(999999, "{}").getResponse().getStatus());
        assertEquals(404, preview(999999).getResponse().getStatus());
        assertEquals(before, rows(f));
        assertEquals(0, jdbc.queryForObject("select count(*) from patient_destructions where patient_id = ?", Long.class, f.patient()));
        assertEquals(0, auditCount(f.patient(), "PATIENT_FILE_DESTROYED"));
    }

    @Test
    void anActiveFollowUpOrAFutureAppointmentBlocksTheDestroy() throws Exception {
        File f = fullFile();
        long before = rows(f);
        jdbc.update("update follow_ups set status = 'ACTIVE' where id = ?", f.followUp());
        MvcResult r = destroy(f.patient(), body("CREATED_IN_ERROR", f.lastName()));
        assertEquals(409, r.getResponse().getStatus());
        assertEquals("PATIENT_HAS_OPEN_CARE", json(r).get("error").asText());
        assertEquals(1, json(preview(f.patient())).get("openItems").get("activeFollowUps").asInt());
        jdbc.update("update follow_ups set status = 'CLOSED' where id = ?", f.followUp());
        jdbc.update("update appointments set status = ?, scheduled_at = ? where id = ?", AppointmentStatus.SCHEDULED.name(),
                Timestamp.from(Instant.parse("2026-10-20T12:00:00Z")), f.appointment());
        r = destroy(f.patient(), body("CREATED_IN_ERROR", f.lastName()));
        assertEquals(409, r.getResponse().getStatus());
        assertEquals("PATIENT_HAS_OPEN_CARE", json(r).get("error").asText());
        assertEquals(1, json(preview(f.patient())).get("openItems").get("futureAppointments").asInt());
        assertEquals(before, rows(f));
        // a cancelled future appointment is not open care
        jdbc.update("update appointments set status = 'CANCELLED' where id = ?", f.appointment());
        assertEquals(200, destroy(f.patient(), body("CREATED_IN_ERROR", f.lastName())).getResponse().getStatus());
    }

    @Test
    void aCrashAfterTheMessagesWereDeletedRollsEverythingBack() throws Exception {
        File f = fullFile();
        long before = rows(f);
        Mockito.doThrow(new IllegalStateException("boom")).when(storage).delete(Mockito.anyString());
        MvcResult r = destroy(f.patient(), body("CREATED_IN_ERROR", f.lastName()));
        assertEquals(500, r.getResponse().getStatus());
        Mockito.reset(storage);
        assertEquals(before, rows(f), "messages, appointments, notes... all back");
        assertEquals(0, jdbc.queryForObject("select count(*) from patient_destructions where patient_id = ?", Long.class, f.patient()));
        assertEquals(0, auditCount(f.patient(), "PATIENT_FILE_DESTROYED"));
        // and it works once the storage does
        assertEquals(200, destroy(f.patient(), body("CREATED_IN_ERROR", f.lastName())).getResponse().getStatus());
        assertEquals(0, rows(f));
    }

    @Test
    void onlyAdminsCanPreviewOrDestroy() throws Exception {
        File f = fullFile();
        for (AccessRole role : new AccessRole[]{AccessRole.PHYSICIAN, AccessRole.NURSE, AccessRole.RECEPTION}) {
            assertEquals(403, as(asRole(role), get("/api/patients/" + f.patient() + "/destruction-preview")).getResponse().getStatus(), role.name());
            assertEquals(403, as(asRole(role), post("/api/patients/" + f.patient() + "/destroy").contentType(MediaType.APPLICATION_JSON)
                    .content(body("CREATED_IN_ERROR", f.lastName()))).getResponse().getStatus(), role.name());
            assertEquals(403, as(asRole(role), get("/api/settings/destructions")).getResponse().getStatus(), role.name());
        }
        assertEquals(1, rows(f) > 0 ? 1 : 0);
    }

    @Test
    void theLogsHoldCountsAndIdsOnly() throws Exception {
        File f = fullFile();
        assertEquals(200, destroy(f.patient(), body("CREATED_IN_ERROR", f.lastName())).getResponse().getStatus());
        boolean sawDestroy = false;
        for (ILoggingEvent e : new ArrayList<>(logs.list)) {
            String m = e.getFormattedMessage().toLowerCase();
            for (String secret : List.of(f.lastName(), f.firstName(), "zzz note", "zzz-secret-name", "zzz title", "zzz hello", "zzz-test luc")) {
                assertFalse(m.contains(secret.toLowerCase()), "log line leaks: " + secret);
            }
            if (m.contains("destroyed patient file")) {
                sawDestroy = true;
                assertTrue(m.contains("followups=1"), m);
            }
            assertTrue(e.getLevel().isGreaterOrEqual(Level.TRACE));
        }
        assertTrue(sawDestroy);
    }
}
