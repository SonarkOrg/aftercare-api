package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.Services.AccessLinkService;
import com.aftercare.aftercareapi.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** PRIV-A-44: a link opens only its own messages and a link issued without CLINICAL_READ opens none. */
class LinkScopeTests extends IntegrationTest {

    @Autowired
    AccessLinkService links;

    /** Creates an appointment as {@code role} and returns the response (appointment.id, accessCode or null). */
    private JsonNode apptAs(AccessRole role, long patientId, String when) throws Exception {
        String body = "{\"patientId\":%d,\"type\":\"GENERAL_CONSULT\",\"specialty\":\"ORTHOPEDIC_SURGERY\",\"scheduledAt\":\"%s\",\"durationMinutes\":30}"
                .formatted(patientId, when);
        MvcResult r = mockMvc.perform(post("/api/appointments").with(asRole(role)).contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
        assertEquals(201, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        return json(r);
    }

    private boolean opensThread(long appointmentId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "select opens_thread from patient_access_links where appointment_id = ? and revoked_at is null", Boolean.class, appointmentId));
    }

    @Test
    void aLinkIssuedByReceptionOpensNoThreadAndAClinicianLinkDoes() throws Exception {
        long p = newPatient();
        long byReception = apptAs(AccessRole.RECEPTION, p, "2026-10-20T10:00:00").get("appointment").get("id").asLong();
        assertFalse(opensThread(byReception));
        long byNurse = apptAs(AccessRole.NURSE, p, "2026-10-20T11:00:00").get("appointment").get("id").asLong();
        assertTrue(opensThread(byNurse));
        // a clinician regenerates the reception-booked appointment's link: the new link opens its thread
        assertEquals(200, mockMvc.perform(post("/api/appointments/" + byReception + "/access-code").with(asRole(AccessRole.PHYSICIAN))).andReturn().getResponse().getStatus());
        assertTrue(opensThread(byReception));
    }

    @Test
    void aLinkIssuedOutsideAStaffRequestOpensTheThread() throws Exception {
        long p = newPatient();
        long id = apptAs(AccessRole.NURSE, p, "2026-10-20T12:00:00").get("appointment").get("id").asLong();
        var appt = jdbc.queryForObject("select id from appointments where id = ?", Long.class, id);
        assertNotNull(appt);
        long fu = newFollowUp(p, "VISCERAL_SURGERY", "2026-10-13", null).get("followUp").get("id").asLong();
        // no authentication in this thread: the seeder and system callers
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
        String code = AccessLinkService.generateCode();
        links.issueWithCode(followUpEntity(fu), code, "system");
        assertTrue(jdbc.queryForObject("select opens_thread from patient_access_links where code_hash = ?", Boolean.class, AccessLinkService.hash(code)));
    }

    @Autowired
    com.aftercare.aftercareapi.Repositories.FollowUpRepository followUps;

    private com.aftercare.aftercareapi.Models.FollowUp followUpEntity(long id) {
        return followUps.findById(id).orElseThrow();
    }

    // ---- API-4: public thread, unread count and markRead are scoped to the link's context

    private record Ctx(long patientId, long followUpId, String fuCode, long appointmentId, String apptCode) {
    }

    private Ctx twoContexts() throws Exception {
        long p = newPatient();
        JsonNode f = newFollowUp(p, "VISCERAL_SURGERY", "2026-10-13", null);
        JsonNode a = apptAs(AccessRole.NURSE, p, "2026-10-20T10:00:00");
        return new Ctx(p, f.get("followUp").get("id").asLong(), f.get("accessCode").asText(),
                a.get("appointment").get("id").asLong(), a.get("accessCode").asText());
    }

    private long staffMessage(long patientId, Long followUpId, Long appointmentId, String body) {
        jdbc.update("insert into patient_messages (patient_id, sender, body, created_at, staff_name, follow_up_id, appointment_id) "
                + "values (?, 'STAFF', ?, ?, 'Zzz-Test staff', ?, ?)", patientId, body,
                java.sql.Timestamp.from(java.time.Instant.parse("2026-10-14T15:00:00Z")), followUpId, appointmentId);
        return jdbc.queryForObject("select max(id) from patient_messages where patient_id = ?", Long.class, patientId);
    }

    private MvcResult pub(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder b) throws Exception {
        return mockMvc.perform(b).andReturn();
    }

    private JsonNode thread(String code) throws Exception {
        MvcResult r = pub(get("/api/public/q/" + code + "/messages"));
        assertEquals(200, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        return json(r);
    }

    private int unread(String code) throws Exception {
        MvcResult r = pub(get("/api/public/q/" + code + "/messages/unread-count"));
        assertEquals(200, r.getResponse().getStatus());
        return json(r).get("unreadCount").asInt();
    }

    private String texts(JsonNode thread) {
        StringBuilder sb = new StringBuilder();
        thread.get("items").forEach(i -> sb.append(i.get("body").asText()).append('|'));
        return sb.toString();
    }

    @Test
    void aThreadShowsOnlyItsOwnContextAndLegacyStaffMessagesNoLink() throws Exception {
        Ctx c = twoContexts();
        long inA = staffMessage(c.patientId(), null, c.appointmentId(), "zzz-for-appointment");
        staffMessage(c.patientId(), c.followUpId(), null, "zzz-for-followup");
        staffMessage(c.patientId(), null, null, "zzz-legacy");
        assertEquals(201, pub(post("/api/public/q/" + c.fuCode() + "/messages").contentType(MediaType.APPLICATION_JSON)
                .content("{\"body\":\"zzz-from-patient-fu\"}")).getResponse().getStatus());
        String fu = texts(thread(c.fuCode()));
        String ap = texts(thread(c.apptCode()));
        assertTrue(fu.contains("zzz-for-followup") && fu.contains("zzz-from-patient-fu"));
        assertFalse(fu.contains("zzz-for-appointment") || fu.contains("zzz-legacy"), fu);
        assertTrue(ap.contains("zzz-for-appointment"));
        assertFalse(ap.contains("zzz-for-followup") || ap.contains("zzz-from-patient-fu") || ap.contains("zzz-legacy"), ap);
        assertEquals(1, unread(c.fuCode()));
        assertEquals(1, unread(c.apptCode()));
        assertEquals(1, thread(c.apptCode()).get("unreadCount").asInt());
        // the legacy message stays in the staff thread
        assertTrue(json(call(get("/api/patients/" + c.patientId() + "/messages"))).toString().contains("zzz-legacy"));
        // markRead through F's link does not touch A's message
        assertEquals(204, pub(post("/api/public/q/" + c.fuCode() + "/messages/read").contentType(MediaType.APPLICATION_JSON)
                .content("{\"upToId\":" + (inA + 100) + "}")).getResponse().getStatus());
        assertEquals(0, unread(c.fuCode()));
        assertEquals(1, unread(c.apptCode()));
        assertNull(jdbc.queryForObject("select read_by_patient_at from patient_messages where id = ?", Object.class, inA));
    }

    // ---- API-5

    @Test
    void aPatientSendStoresTheContextOfTheLink() throws Exception {
        Ctx c = twoContexts();
        pub(post("/api/public/q/" + c.fuCode() + "/messages").contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"zzz-ctx\"}"));
        pub(post("/api/public/q/" + c.apptCode() + "/messages").contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"zzz-ctx2\"}"));
        var rows = jdbc.queryForList("select follow_up_id, appointment_id from patient_messages where patient_id = ? and sender = 'PATIENT' order by id", c.patientId());
        assertEquals(c.followUpId(), ((Number) rows.get(0).get("follow_up_id")).longValue());
        assertNull(rows.get(0).get("appointment_id"));
        assertNull(rows.get(1).get("follow_up_id"));
        assertEquals(c.appointmentId(), ((Number) rows.get(1).get("appointment_id")).longValue());
    }

    @Test
    void aReceptionLinkHasNoMessagesAndLooksLikeAnUnknownCodeOnTheThreadEndpoints() throws Exception {
        long p = newPatient();
        JsonNode a = apptAs(AccessRole.RECEPTION, p, "2026-10-20T10:00:00");
        long id = a.get("appointment").get("id").asLong();
        // reception's response carries no code (A-44): read the code of the link RECEPTION really created, the way the notification renderer does
        assertTrue(a.path("accessCode").isMissingNode() || a.get("accessCode").isNull(), "reception gets no plaintext code");
        assertFalse(opensThread(id), "link created by reception opens no thread");
        String code = links.currentCodeForAppointment(id).orElseThrow();
        MvcResult session = pub(get("/api/public/q/" + code));
        assertEquals(200, session.getResponse().getStatus());
        assertFalse(json(session).get("messagesEnabled").asBoolean());
        String unknown = pub(get("/api/public/q/" + "z".repeat(43) + "/messages")).getResponse().getContentAsString();
        for (var b : java.util.List.of(get("/api/public/q/" + code + "/messages"), get("/api/public/q/" + code + "/messages/unread-count"))) {
            MvcResult r = pub(b);
            assertEquals(404, r.getResponse().getStatus());
            assertEquals(unknown.replaceAll("\"timestamp\":\"[^\"]*\",?", ""), r.getResponse().getContentAsString().replaceAll("\"timestamp\":\"[^\"]*\",?", ""));
        }
        assertEquals(404, pub(post("/api/public/q/" + code + "/messages").contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"x\"}")).getResponse().getStatus());
        assertEquals(404, pub(post("/api/public/q/" + code + "/messages/read").contentType(MediaType.APPLICATION_JSON).content("{\"upToId\":1}")).getResponse().getStatus());
        // the appointment made by reception: clinician regenerates -> messagesEnabled true
        String regen = json(mockMvc.perform(post("/api/appointments/" + id + "/access-code").with(asRole(AccessRole.PHYSICIAN))).andReturn()).get("accessCode").asText();
        assertTrue(json(pub(get("/api/public/q/" + regen))).get("messagesEnabled").asBoolean());
        assertEquals(200, pub(get("/api/public/q/" + regen + "/messages")).getResponse().getStatus());
    }
}
