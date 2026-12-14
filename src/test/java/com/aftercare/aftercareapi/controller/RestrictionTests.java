package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/**
 * PRIV-A-07: a patient's art. 7 access restriction and its logged art. 7 al. 2 override. All data is « Zzz-Test »; every
 * assertion is on ids this test created (the H2 database is shared and never truncated).
 */
class RestrictionTests extends DeskTestBase {

    record Fx(long patient, long appt, long doc, long note, long alert, long followUp) {
    }

    record Nurse(String sub, long staffId, RequestPostProcessor who) {
    }

    private Nurse newNurse() {
        String sub = "zzz-a07-" + uniq();
        ensureStaff(sub, "Zzz-Test Infirmiere " + sub.substring(8), "NURSE", true);
        long id = count("select id from staff_members where auth0subject = ?", sub);
        return new Nurse(sub, id, staffAs(sub));
    }

    private Fx fixture() throws Exception {
        long p = patient();
        String tomorrow = LocalDate.now(clock).plusDays(1).atTime(10, 0).toString() + ":00";
        long appt = newAppointment(p, "GENERAL_CONSULT", ORTHO, tomorrow).get("appointment").get("id").asLong();
        MvcResult d = call(multipart("/api/patients/" + p + "/documents", pdfFile("zzz.pdf"), "OTHER", null));
        assertEquals(201, d.getResponse().getStatus(), d.getResponse().getContentAsString());
        long doc = json(d).get("id").asLong();
        long note = postJson("/api/patients/" + p + "/notes", "{\"body\":\"zzz note\"}").get("id").asLong();
        JsonNode f = newFollowUp(p, "VISCERAL_SURGERY", "2026-10-13", null);
        assertEquals(201, mockMvc.perform(post("/api/public/q/" + f.get("accessCode").asText()).contentType(MediaType.APPLICATION_JSON)
                .content(checkInBody(8, 38.4, true))).andReturn().getResponse().getStatus());
        long alert = count("select id from alerts where patient_id = ? limit 1", p);
        long fu = f.has("followUp") ? f.get("followUp").get("id").asLong() : count("select id from follow_ups where patient_id = ? limit 1", p);
        return new Fx(p, appt, doc, note, alert, fu);
    }

    private MvcResult restrict(long patient, Map<String, Object> body) throws Exception {
        return as(asRole(AccessRole.ADMIN), post("/api/patients/" + patient + "/restrictions").contentType(MediaType.APPLICATION_JSON)
                .content(om.writeValueAsString(body)));
    }

    private Map<String, Object> staffTarget(Nurse n, String... sections) {
        Map<String, Object> b = new LinkedHashMap<>();
        b.put("targetKind", "STAFF");
        b.put("targetStaffId", n.staffId());
        b.put("sections", List.of(sections));
        b.put("noticeReceivedOn", LocalDate.now(clock).toString());
        b.put("noticeReference", "Zzz-Test classeur 1");
        b.put("consequencesExplained", true);
        return b;
    }

    private Map<String, Object> roleTarget(String role, String... sections) {
        Map<String, Object> b = new LinkedHashMap<>();
        b.put("targetKind", "ROLE");
        b.put("targetRole", role);
        b.put("sections", List.of(sections));
        b.put("noticeReceivedOn", LocalDate.now(clock).toString());
        b.put("consequencesExplained", true);
        return b;
    }

    private long restrictOk(long patient, Map<String, Object> body) throws Exception {
        MvcResult r = restrict(patient, body);
        assertEquals(201, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        return json(r).get("id").asLong();
    }

    private MvcResult hit(RequestPostProcessor who, String method, String path) throws Exception {
        return mockMvc.perform(request(HttpMethod.valueOf(method), path).contentType(MediaType.APPLICATION_JSON).content("{}").with(who)).andReturn();
    }

    private static String fill(String t, Fx f) {
        return t.replace("{p}", Long.toString(f.patient())).replace("{a}", Long.toString(f.appt())).replace("{d}", Long.toString(f.doc()))
                .replace("{n}", Long.toString(f.note())).replace("{al}", Long.toString(f.alert())).replace("{f}", Long.toString(f.followUp()));
    }

    /** Every patient-scoped route a NURSE may call (reads and writes), the entity-id ones included. */
    private static final List<String> NURSE_ROUTES = List.of(
            "GET /api/patients/{p}", "PUT /api/patients/{p}", "GET /api/patients/{p}/medical",
            "PUT /api/patients/{p}/health-number", "DELETE /api/patients/{p}/health-number", "POST /api/patients/{p}/health-number/reveal",
            "PUT /api/patients/{p}/health-card", "DELETE /api/patients/{p}/health-card",
            "POST /api/patients/{p}/allergies", "PUT /api/patients/{p}/allergies/1", "DELETE /api/patients/{p}/allergies/1",
            "POST /api/patients/{p}/medications", "PUT /api/patients/{p}/medications/1", "DELETE /api/patients/{p}/medications/1",
            "POST /api/patients/{p}/procedures", "PUT /api/patients/{p}/procedures/1", "DELETE /api/patients/{p}/procedures/1",
            "POST /api/patients/{p}/diagnoses", "PUT /api/patients/{p}/diagnoses/1", "DELETE /api/patients/{p}/diagnoses/1",
            "GET /api/patients/{p}/emergency-contacts", "POST /api/patients/{p}/emergency-contacts",
            "PUT /api/patients/{p}/emergency-contacts/1", "DELETE /api/patients/{p}/emergency-contacts/1",
            "GET /api/patients/{p}/care-team", "POST /api/patients/{p}/care-team", "DELETE /api/patients/{p}/care-team/1",
            "GET /api/patients/{p}/contact-preferences", "PUT /api/patients/{p}/contact-preferences", "PUT /api/patients/{p}/contact-consent",
            "GET /api/patients/{p}/duplicate-flags", "POST /api/patients/{p}/duplicate-flags", "POST /api/patients/{p}/duplicate-flags/1/clear",
            "GET /api/patients/{p}/notifications", "POST /api/patients/{p}/access-links/revoke",
            "GET /api/patients/{p}/communications", "POST /api/patients/{p}/communications",
            "POST /api/patients/{p}/follow-ups", "GET /api/patients/{p}/follow-ups", "GET /api/patients/{p}/check-ins",
            "GET /api/patients/{p}/alerts", "GET /api/patients/{p}/appointments", "GET /api/patients/{p}/timeline",
            "POST /api/patients/{p}/notes", "GET /api/patients/{p}/documents", "GET /api/patients/{p}/messages",
            "POST /api/patients/{p}/messages", "POST /api/patients/{p}/messages/read",
            "POST /api/follow-ups/{f}/access-code", "POST /api/follow-ups/{f}/access-code/revoke", "POST /api/follow-ups/{f}/access-code/copied",
            "POST /api/follow-ups/{f}/close", "POST /api/follow-ups/{f}/send-link",
            "POST /api/alerts/{al}/acknowledge", "POST /api/alerts/{al}/resolve",
            "GET /api/appointments/{a}", "PUT /api/appointments/{a}", "DELETE /api/appointments/{a}",
            "POST /api/appointments/{a}/access-code", "POST /api/appointments/{a}/access-code/revoke", "POST /api/appointments/{a}/access-code/copied",
            "POST /api/appointments/{a}/review", "POST /api/appointments/{a}/status", "POST /api/appointments/{a}/send-link",
            "POST /api/appointments/{a}/arrival", "DELETE /api/appointments/{a}/arrival", "POST /api/appointments/{a}/walk-in/undo",
            "PUT /api/appointments/{a}/card-note",
            "PUT /api/notes/{n}", "POST /api/notes/{n}/delete",
            "GET /api/documents/{d}/content", "POST /api/documents/{d}/delete");

    // ---- acceptance 1

    @Test
    void staffRestrictionOnAllRefusesEveryPatientScopedRouteForThatNurseOnly() throws Exception {
        Fx fx = fixture();
        Nurse n1 = newNurse();
        restrictOk(fx.patient(), staffTarget(n1, "ALL"));
        List<String> failures = new ArrayList<>();
        for (String route : NURSE_ROUTES) {
            String[] parts = fill(route, fx).split(" ", 2);
            MvcResult r = hit(n1.who(), parts[0], parts[1]);
            if (r.getResponse().getStatus() != 403 || !"RESTRICTED".equals(json(r).get("error").asText())) {
                failures.add(route + " -> " + r.getResponse().getStatus() + " " + r.getResponse().getContentAsString());
            }
        }
        // the document upload is multipart: the interceptor runs before the body is read
        MvcResult up = mockMvc.perform(multipart("/api/patients/" + fx.patient() + "/documents", pdfFile("zzz.pdf"), "OTHER", null).with(n1.who())).andReturn();
        assertEquals(403, up.getResponse().getStatus());
        assertEquals("RESTRICTED", json(up).get("error").asText());
        assertEquals(List.of(), failures);
        // another nurse is untouched
        for (String route : List.of("GET /api/patients/{p}", "GET /api/patients/{p}/medical", "GET /api/patients/{p}/timeline",
                "GET /api/appointments/{a}", "GET /api/patients/{p}/messages")) {
            String[] parts = fill(route, fx).split(" ", 2);
            assertEquals(200, hit(asRole(AccessRole.NURSE), parts[0], parts[1]).getResponse().getStatus(), route);
        }
    }

    @Test
    void restrictedRefusalIsAuditedAsAccessDeniedWithTheSectionAndNoNames() throws Exception {
        Fx fx = fixture();
        Nurse n1 = newNurse();
        restrictOk(fx.patient(), staffTarget(n1, "MEDICAL"));
        assertEquals(403, hit(n1.who(), "GET", "/api/patients/" + fx.patient() + "/medical").getResponse().getStatus());
        assertEquals(1, count("select count(*) from audit_events where patient_id = ? and action = 'ACCESS_DENIED' and actor_sub = ? "
                + "and detail = 'restricted; section=MEDICAL'", fx.patient(), n1.sub()));
        assertEquals(1, count("select count(*) from audit_events where patient_id = ? and action = 'RESTRICTION_RECORDED' and detail = 'target=STAFF; sections=MEDICAL'",
                fx.patient()));
    }

    // ---- acceptance 2

    @Test
    void roleAndSectionRestrictionsAreScopedToThatRoleAndSection() throws Exception {
        Fx fx = fixture();
        // RECEPTION + MEDICAL: care-team is a PATIENT_READ route in the MEDICAL section; demographics and appointments stay open
        restrictOk(fx.patient(), roleTarget("RECEPTION", "MEDICAL"));
        assertEquals(403, hit(asRole(AccessRole.RECEPTION), "GET", "/api/patients/" + fx.patient() + "/care-team").getResponse().getStatus());
        assertEquals("RESTRICTED", json(hit(asRole(AccessRole.RECEPTION), "GET", "/api/patients/" + fx.patient() + "/care-team")).get("error").asText());
        assertEquals(200, hit(asRole(AccessRole.RECEPTION), "GET", "/api/patients/" + fx.patient()).getResponse().getStatus());
        assertEquals(200, hit(asRole(AccessRole.RECEPTION), "GET", "/api/patients/" + fx.patient() + "/appointments").getResponse().getStatus());
        assertEquals(200, hit(asRole(AccessRole.PHYSICIAN), "GET", "/api/patients/" + fx.patient() + "/care-team").getResponse().getStatus());
        // PHYSICIAN + MESSAGES
        restrictOk(fx.patient(), roleTarget("PHYSICIAN", "MESSAGES"));
        assertEquals(403, hit(asRole(AccessRole.PHYSICIAN), "GET", "/api/patients/" + fx.patient() + "/messages").getResponse().getStatus());
        assertEquals(200, hit(asRole(AccessRole.PHYSICIAN), "GET", "/api/patients/" + fx.patient() + "/medical").getResponse().getStatus());
        assertEquals(200, hit(asRole(AccessRole.NURSE), "GET", "/api/patients/" + fx.patient() + "/messages").getResponse().getStatus());
    }

    // ---- acceptance 3

    @Test
    void listsDoNotNameOrCountARestrictedPatientForTheTargetedCaller() throws Exception {
        Fx fx = fixture();
        Fx other = fixture();
        long todayAppt = today(fx.patient(), LocalTime.of(9, 0));
        long otherToday = today(other.patient(), LocalTime.of(9, 30));
        jdbc.update("insert into patient_messages (patient_id, sender, body, created_at) values (?, 'PATIENT', 'zzz hello', ?)",
                fx.patient(), java.sql.Timestamp.from(clock.instant()));
        jdbc.update("insert into patient_messages (patient_id, sender, body, created_at) values (?, 'PATIENT', 'zzz hello', ?)",
                other.patient(), java.sql.Timestamp.from(clock.instant()));
        long pairWith = patient();
        assertEquals(201, as(asRole(AccessRole.ADMIN), post("/api/patients/" + fx.patient() + "/duplicate-flags").contentType(MediaType.APPLICATION_JSON)
                .content("{\"otherPatientId\":" + pairWith + "}")).getResponse().getStatus());
        String today = LocalDate.now(clock).toString();
        String tomorrow = LocalDate.now(clock).plusDays(1).toString();
        RequestPostProcessor nurse = asRole(AccessRole.NURSE);
        JsonNode unreadBefore = json(as(nurse, get("/api/messages/unread-count")));

        Nurse n1 = newNurse();
        restrictOk(fx.patient(), staffTarget(n1, "ALL"));
        // n1 is a NURSE like any other: compare with the untouched nurse on every list
        String ids = fx.patient() + "," + other.patient();
        assertEquals(List.of(other.patient()), idsOf(json(as(n1.who(), get("/api/patients").param("ids", ids))).get("items"), "id"));
        assertEquals(List.of(fx.patient(), other.patient()), idsOf(json(as(nurse, get("/api/patients").param("ids", ids))).get("items"), "id"));
        assertEquals(List.of(), alertPatients(n1.who(), fx.patient()));
        assertEquals(List.of(fx.patient()), alertPatients(nurse, fx.patient()).stream().distinct().toList());
        assertEquals(0, countPatient(json(as(n1.who(), get("/api/check-ins").param("from", today).param("to", today))), fx.patient()));
        assertTrue(countPatient(json(as(nurse, get("/api/check-ins").param("from", today).param("to", today))), fx.patient()) > 0);
        assertEquals(0, countPatient(json(as(n1.who(), get("/api/messages/inbox"))), fx.patient()));
        assertEquals(1, countPatient(json(as(n1.who(), get("/api/messages/inbox"))), other.patient()));
        assertEquals(1, countPatient(json(as(nurse, get("/api/messages/inbox"))), fx.patient()));
        JsonNode unreadN1 = json(as(n1.who(), get("/api/messages/unread-count")));
        JsonNode unreadNurse = json(as(nurse, get("/api/messages/unread-count")));
        assertEquals(unreadNurse.get("unreadMessages").asLong() - 1, unreadN1.get("unreadMessages").asLong());
        assertEquals(unreadNurse.get("conversations").asLong() - 1, unreadN1.get("conversations").asLong());
        assertEquals(unreadBefore.get("unreadMessages").asLong() + 0, unreadNurse.get("unreadMessages").asLong() - 0);
        assertEquals(0, countPatient(json(as(n1.who(), get("/api/appointments").param("from", tomorrow).param("to", tomorrow))), fx.patient()));
        assertTrue(countPatient(json(as(nurse, get("/api/appointments").param("from", tomorrow).param("to", tomorrow))), fx.patient()) > 0);
        // arrivals: no row and the day's counts are computed without it
        JsonNode arrN1 = json(as(n1.who(), get("/api/appointments/arrivals")));
        JsonNode arrNurse = json(as(nurse, get("/api/appointments/arrivals")));
        assertTrue(rowsOf(arrN1, todayAppt).isEmpty());
        assertEquals(1, rowsOf(arrNurse, todayAppt).size());
        assertEquals(1, rowsOf(arrN1, otherToday).size());
        assertEquals(arrNurse.get("counts").get("expected").asInt() - 1, arrN1.get("counts").get("expected").asInt());
        // metrics: the restricted appointments are not counted
        JsonNode mN1 = json(as(n1.who(), get("/api/appointments/metrics").param("from", today).param("to", today)));
        JsonNode mNurse = json(as(nurse, get("/api/appointments/metrics").param("from", today).param("to", today)));
        assertEquals(mNurse.get("total").asInt() - 1, mN1.get("total").asInt());
        // desk search and duplicate list
        String last = jdbc.queryForObject("select last_name from patients where id = ?", String.class, fx.patient());
        String body = "{\"query\":" + om.writeValueAsString(last) + "}";
        JsonNode sN1 = json(as(n1.who(), post("/api/patients/search").contentType(MediaType.APPLICATION_JSON).content(body)));
        JsonNode sNurse = json(as(nurse, post("/api/patients/search").contentType(MediaType.APPLICATION_JSON).content(body)));
        assertEquals(0, sN1.get("matches").size());
        assertEquals(1, sNurse.get("matches").size());
        JsonNode dupN1 = json(as(n1.who(), get("/api/patients/duplicate-flags")));
        JsonNode dupNurse = json(as(nurse, get("/api/patients/duplicate-flags")));
        assertEquals(0, flagsOf(dupN1, fx.patient()));
        assertEquals(1, flagsOf(dupNurse, fx.patient()));
        // the typed patient list
        assertEquals(0, idsOf(json(as(n1.who(), get("/api/patients").param("q", last))).get("items"), "id").size());
        assertEquals(1, idsOf(json(as(nurse, get("/api/patients").param("q", last))).get("items"), "id").size());
    }

    @Test
    void aSectionRestrictionOnlyHidesTheListsOfThatSection() throws Exception {
        Fx fx = fixture();
        Nurse n1 = newNurse();
        restrictOk(fx.patient(), staffTarget(n1, "FOLLOW_UPS_CHECKINS_ALERTS"));
        assertEquals(List.of(), alertPatients(n1.who(), fx.patient()));
        assertEquals(List.of(fx.patient()), idsOf(json(as(n1.who(), get("/api/patients").param("ids", "" + fx.patient()))).get("items"), "id"));
    }

    // ---- acceptance 4

    @Test
    void theRefusalBodyIsIdenticalForEverySection() throws Exception {
        Fx fx = fixture();
        Nurse n1 = newNurse();
        restrictOk(fx.patient(), staffTarget(n1, "ALL"));
        MvcResult medical = hit(n1.who(), "GET", "/api/patients/" + fx.patient() + "/medical");
        MvcResult docs = hit(n1.who(), "GET", "/api/patients/" + fx.patient() + "/documents");
        MvcResult entity = hit(n1.who(), "GET", "/api/appointments/" + fx.appt());
        assertEquals(403, medical.getResponse().getStatus());
        String a = medical.getResponse().getContentAsString();
        assertEquals(a, docs.getResponse().getContentAsString());
        assertEquals(a, entity.getResponse().getContentAsString());
        JsonNode j = json(medical);
        assertEquals(403, j.get("status").asInt());
        assertEquals("RESTRICTED", j.get("error").asText());
        assertEquals("Access to this file is restricted at the patient's request", j.get("message").asText());
        assertEquals("ALL", j.get("details").get("sections").get(0).asText());
        assertTrue(j.get("details").get("overridable").asBoolean());
        assertFalse(a.contains(Long.toString(fx.patient())) && a.contains("medical"));
    }

    @Test
    void anOverlappingSectionListIsTheSameForEverySectionAsked() throws Exception {
        Fx fx = fixture();
        Nurse n1 = newNurse();
        restrictOk(fx.patient(), staffTarget(n1, "MEDICAL", "DOCUMENTS"));
        String a = hit(n1.who(), "GET", "/api/patients/" + fx.patient() + "/medical").getResponse().getContentAsString();
        String b = hit(n1.who(), "GET", "/api/patients/" + fx.patient() + "/documents").getResponse().getContentAsString();
        assertEquals(a, b);
        assertEquals(List.of("MEDICAL", "DOCUMENTS"), textsOf(om.readTree(a).get("details").get("sections")));
    }

    @Test
    void receptionIsToldTheRestrictionCannotBeOverridden() throws Exception {
        Fx fx = fixture();
        restrictOk(fx.patient(), roleTarget("RECEPTION", "DEMOGRAPHICS"));
        JsonNode j = json(hit(asRole(AccessRole.RECEPTION), "GET", "/api/patients/" + fx.patient()));
        assertEquals("RESTRICTED", j.get("error").asText());
        assertFalse(j.get("details").get("overridable").asBoolean());
    }

    // ---- acceptance 5, 6

    private MvcResult override(RequestPostProcessor who, long patient, String body) throws Exception {
        return as(who, post("/api/patients/" + patient + "/restriction-override").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static final String BOTH = "{\"reason\":\"LIFE_OR_INTEGRITY_AT_RISK\",\"consentNotObtainableInTime\":true}";

    @Test
    void overrideNeedsBothConfirmationsOpensSixtyMinutesAndIsIdempotent() throws Exception {
        Fx fx = fixture();
        Nurse n1 = newNurse();
        restrictOk(fx.patient(), staffTarget(n1, "ALL"));
        String medical = "/api/patients/" + fx.patient() + "/medical";
        for (String bad : List.of("{}", "{\"reason\":\"LIFE_OR_INTEGRITY_AT_RISK\"}", "{\"consentNotObtainableInTime\":true}",
                "{\"reason\":\"LIFE_OR_INTEGRITY_AT_RISK\",\"consentNotObtainableInTime\":false}",
                "{\"reason\":\"BORED\",\"consentNotObtainableInTime\":true}")) {
            assertEquals(400, override(n1.who(), fx.patient(), bad).getResponse().getStatus(), bad);
        }
        assertEquals(0, count("select count(*) from patient_restriction_overrides where patient_id = ?", fx.patient()));
        assertEquals(403, hit(n1.who(), "GET", medical).getResponse().getStatus());

        MvcResult ok = override(n1.who(), fx.patient(), BOTH);
        assertEquals(200, ok.getResponse().getStatus(), ok.getResponse().getContentAsString());
        assertEquals(200, hit(n1.who(), "GET", medical).getResponse().getStatus());
        clock.plus(Duration.ofMinutes(59));
        assertEquals(200, hit(n1.who(), "GET", medical).getResponse().getStatus());
        // a second override inside the window is idempotent: same expiry, no new row, no new audit row, no new signal
        MvcResult again = override(n1.who(), fx.patient(), BOTH);
        assertEquals(200, again.getResponse().getStatus());
        assertEquals(json(ok).get("expiresAt").asText(), json(again).get("expiresAt").asText());
        assertEquals(1, count("select count(*) from patient_restriction_overrides where patient_id = ?", fx.patient()));
        assertEquals(1, count("select count(*) from audit_events where patient_id = ? and action = 'RESTRICTION_OVERRIDDEN'", fx.patient()));
        assertEquals(1, count("select count(*) from security_signals where kind = 'RESTRICTION_OVERRIDE' and actor_sub = ?", n1.sub()));
        clock.plus(Duration.ofMinutes(2));
        assertEquals(403, hit(n1.who(), "GET", medical).getResponse().getStatus());
        assertEquals(1, count("select count(*) from audit_events where patient_id = ? and action = 'RESTRICTION_OVERRIDDEN'", fx.patient()));
        // an override is a distinct audit action and carries no free text
        assertEquals("reason=LIFE_OR_INTEGRITY_AT_RISK; minutes=60", jdbc.queryForObject(
                "select detail from audit_events where patient_id = ? and action = 'RESTRICTION_OVERRIDDEN'", String.class, fx.patient()));
    }

    @Test
    void overrideLiftsTheListsToo() throws Exception {
        Fx fx = fixture();
        Nurse n1 = newNurse();
        restrictOk(fx.patient(), staffTarget(n1, "ALL"));
        assertEquals(List.of(), idsOf(json(as(n1.who(), get("/api/patients").param("ids", "" + fx.patient()))).get("items"), "id"));
        assertEquals(200, override(n1.who(), fx.patient(), BOTH).getResponse().getStatus());
        assertEquals(List.of(fx.patient()), idsOf(json(as(n1.who(), get("/api/patients").param("ids", "" + fx.patient()))).get("items"), "id"));
    }

    @Test
    void overrideSignalIsOnePerActorAndDayAndCountsEachOverride() throws Exception {
        Fx a = fixture();
        Fx b = fixture();
        Nurse n1 = newNurse();
        restrictOk(a.patient(), staffTarget(n1, "ALL"));
        restrictOk(b.patient(), staffTarget(n1, "ALL"));
        assertEquals(200, override(n1.who(), a.patient(), BOTH).getResponse().getStatus());
        assertEquals(200, override(n1.who(), b.patient(), BOTH).getResponse().getStatus());
        assertEquals(1, count("select count(*) from security_signals where kind = 'RESTRICTION_OVERRIDE' and actor_sub = ?", n1.sub()));
        assertEquals(2, count("select observed from security_signals where kind = 'RESTRICTION_OVERRIDE' and actor_sub = ?", n1.sub()));
        assertEquals(2, count("select count(*) from audit_events where action = 'RESTRICTION_OVERRIDDEN' and actor_sub = ?", n1.sub()));
    }

    @Test
    void overrideWithoutARestrictionIsAConflictAndWritesNothing() throws Exception {
        Fx fx = fixture();
        Nurse n1 = newNurse();
        assertEquals(409, override(n1.who(), fx.patient(), BOTH).getResponse().getStatus());
        assertEquals(0, count("select count(*) from audit_events where patient_id = ? and action = 'RESTRICTION_OVERRIDDEN'", fx.patient()));
        assertEquals(404, override(n1.who(), 999999, BOTH).getResponse().getStatus());
    }

    @Test
    void receptionCannotOverride() throws Exception {
        Fx fx = fixture();
        restrictOk(fx.patient(), roleTarget("RECEPTION", "DEMOGRAPHICS"));
        MvcResult r = override(asRole(AccessRole.RECEPTION), fx.patient(), BOTH);
        assertEquals(403, r.getResponse().getStatus());
        assertEquals("FORBIDDEN", json(r).get("error").asText());
        assertEquals(403, hit(asRole(AccessRole.RECEPTION), "GET", "/api/patients/" + fx.patient()).getResponse().getStatus());
    }

    // ---- acceptance 7

    @Test
    void revokeRestoresAccessAtTheNextRequestAndIsIdempotent() throws Exception {
        Fx fx = fixture();
        Nurse n1 = newNurse();
        long id = restrictOk(fx.patient(), staffTarget(n1, "ALL"));
        String medical = "/api/patients/" + fx.patient() + "/medical";
        assertEquals(403, hit(n1.who(), "GET", medical).getResponse().getStatus());
        assertEquals(200, as(asRole(AccessRole.ADMIN), post("/api/patients/" + fx.patient() + "/restrictions/" + id + "/revoke")).getResponse().getStatus());
        assertEquals(200, hit(n1.who(), "GET", medical).getResponse().getStatus());
        assertEquals(200, as(asRole(AccessRole.ADMIN), post("/api/patients/" + fx.patient() + "/restrictions/" + id + "/revoke")).getResponse().getStatus());
        assertEquals(1, count("select count(*) from audit_events where patient_id = ? and action = 'RESTRICTION_REVOKED'", fx.patient()));
        // another patient's restriction id is a 404, not a revoke
        Fx other = fixture();
        assertEquals(404, as(asRole(AccessRole.ADMIN), post("/api/patients/" + other.patient() + "/restrictions/" + id + "/revoke")).getResponse().getStatus());
        // the list keeps the revoked row, marked
        JsonNode list = json(as(asRole(AccessRole.ADMIN), get("/api/patients/" + fx.patient() + "/restrictions")));
        assertEquals(1, list.size());
        assertFalse(list.get(0).get("revokedAt").isNull());
        assertEquals("STAFF", list.get(0).get("targetKind").asText());
        assertEquals(n1.staffId(), list.get(0).get("targetStaffId").asLong());
    }

    // ---- acceptance 8

    @Test
    void createValidationAndTheOnlyAdminGuard() throws Exception {
        Fx fx = fixture();
        Nurse n1 = newNurse();
        // {} on an unknown patient is a 400, a valid body on an unknown patient is a 404
        assertEquals(400, restrict(999999, new LinkedHashMap<>()).getResponse().getStatus());
        assertEquals(404, restrict(999999, staffTarget(n1, "ALL")).getResponse().getStatus());
        // consequences not explained
        Map<String, Object> b = staffTarget(n1, "ALL");
        b.put("consequencesExplained", false);
        assertEquals(400, restrict(fx.patient(), b).getResponse().getStatus());
        // ADMIN is not a role target
        assertEquals(400, restrict(fx.patient(), roleTarget("ADMIN", "ALL")).getResponse().getStatus());
        assertEquals(400, restrict(fx.patient(), roleTarget("BOGUS", "ALL")).getResponse().getStatus());
        // shape errors: a staff target without a staff id, a role target with a staff id, unknown or empty sections
        Map<String, Object> noStaff = staffTarget(n1, "ALL");
        noStaff.remove("targetStaffId");
        assertEquals(400, restrict(fx.patient(), noStaff).getResponse().getStatus());
        Map<String, Object> both = roleTarget("NURSE", "ALL");
        both.put("targetStaffId", n1.staffId());
        assertEquals(400, restrict(fx.patient(), both).getResponse().getStatus());
        assertEquals(400, restrict(fx.patient(), staffTarget(n1, "BOGUS")).getResponse().getStatus());
        assertEquals(400, restrict(fx.patient(), staffTarget(n1)).getResponse().getStatus());
        // an unknown or inactive staff member
        Map<String, Object> ghost = staffTarget(n1, "ALL");
        ghost.put("targetStaffId", 987654321L);
        assertEquals(400, restrict(fx.patient(), ghost).getResponse().getStatus());
        // a future notice date and a NAM-shaped reference
        Map<String, Object> future = staffTarget(n1, "ALL");
        future.put("noticeReceivedOn", LocalDate.now(clock).plusDays(2).toString());
        assertEquals(400, restrict(fx.patient(), future).getResponse().getStatus());
        Map<String, Object> nam = staffTarget(n1, "ALL");
        nam.put("noticeReference", "Zzzz " + uniqueNam());
        assertEquals(400, restrict(fx.patient(), nam).getResponse().getStatus());
        assertEquals(0, count("select count(*) from patient_access_restrictions where patient_id = ?", fx.patient()));

        // a STAFF restriction on the only active administrator is refused
        List<Long> otherAdmins = jdbc.queryForList("select id from staff_members where access_role = 'ADMIN' and active = true and auth0subject is not null "
                + "and auth0subject <> ?", Long.class, SUB_ADMIN);
        try {
            for (Long id : otherAdmins) {
                jdbc.update("update staff_members set active = false where id = ?", id);
            }
            long adminId = count("select id from staff_members where auth0subject = ?", SUB_ADMIN);
            Map<String, Object> onAdmin = staffTarget(n1, "ALL");
            onAdmin.put("targetStaffId", adminId);
            // the officer (not the target) records it: naming yourself is a different refusal (SELF_RESTRICTION)
            Nurse officer = newNurse();
            jdbc.update("update staff_members set privacy_officer = true where id = ?", officer.staffId());
            assertEquals(400, as(officer.who(), post("/api/patients/" + fx.patient() + "/restrictions").contentType(MediaType.APPLICATION_JSON)
                    .content(om.writeValueAsString(onAdmin))).getResponse().getStatus());
        } finally {
            for (Long id : otherAdmins) {
                jdbc.update("update staff_members set active = true where id = ?", id);
            }
        }
        // with another administrator the same request is accepted
        long adminId = count("select id from staff_members where auth0subject = ?", SUB_ADMIN);
        Map<String, Object> onAdmin = staffTarget(n1, "AUDIT_NOT_A_SECTION");
        onAdmin.put("sections", List.of("MESSAGES"));
        onAdmin.put("targetStaffId", adminId);
        Nurse officer2 = newNurse();
        jdbc.update("update staff_members set privacy_officer = true where id = ?", officer2.staffId());
        assertEquals(201, as(officer2.who(), post("/api/patients/" + fx.patient() + "/restrictions").contentType(MediaType.APPLICATION_JSON)
                .content(om.writeValueAsString(onAdmin))).getResponse().getStatus());
    }

    @Test
    void anAdministratorRestrictedByNameStillReadsTheAuditAndTheRestrictionsOfThatPatient() throws Exception {
        Fx fx = fixture();
        long adminId = count("select id from staff_members where auth0subject = ?", SUB_ADMIN);
        Map<String, Object> b = new LinkedHashMap<>();
        b.put("targetKind", "STAFF");
        b.put("targetStaffId", adminId);
        b.put("sections", List.of("ALL"));
        b.put("noticeReceivedOn", LocalDate.now(clock).toString());
        b.put("consequencesExplained", true);
        // recorded by the legacy administrator login (the restricted one is SUB_ADMIN)
        MvcResult made = as(staffAs(SUB_LEGACY), post("/api/patients/" + fx.patient() + "/restrictions").contentType(MediaType.APPLICATION_JSON)
                .content(om.writeValueAsString(b)));
        assertEquals(201, made.getResponse().getStatus(), made.getResponse().getContentAsString());
        RequestPostProcessor admin = asRole(AccessRole.ADMIN);
        assertEquals(403, hit(admin, "GET", "/api/patients/" + fx.patient()).getResponse().getStatus());
        assertEquals("RESTRICTED", json(hit(admin, "GET", "/api/patients/" + fx.patient())).get("error").asText());
        assertEquals(200, hit(admin, "GET", "/api/patients/" + fx.patient() + "/audit").getResponse().getStatus());
        assertEquals(200, hit(admin, "GET", "/api/patients/" + fx.patient() + "/restrictions").getResponse().getStatus());
        jdbc.update("update patient_access_restrictions set revoked_at = ?, revoked_by_sub = 'zzz' where patient_id = ?",
                java.sql.Timestamp.from(clock.instant()), fx.patient());
    }

    // ---- permissions on the endpoints (the matrix covers the roles; these cover the privacy officer)

    @Test
    void thePrivacyOfficerManagesRestrictionsAndOtherNursesCannot() throws Exception {
        Fx fx = fixture();
        Nurse n1 = newNurse();
        Nurse officer = newNurse();
        jdbc.update("update staff_members set privacy_officer = true where id = ?", officer.staffId());
        MvcResult made = as(officer.who(), post("/api/patients/" + fx.patient() + "/restrictions").contentType(MediaType.APPLICATION_JSON)
                .content(om.writeValueAsString(staffTarget(n1, "MESSAGES"))));
        assertEquals(201, made.getResponse().getStatus(), made.getResponse().getContentAsString());
        assertEquals(403, as(n1.who(), get("/api/patients/" + fx.patient() + "/restrictions")).getResponse().getStatus());
        assertEquals(200, as(officer.who(), get("/api/patients/" + fx.patient() + "/restrictions")).getResponse().getStatus());
    }

    // ---- fix round: non-decimal ids, override binding, self-target, flag clear, in-use candidates

    @Test
    void nonDecimalIdSpellingsNeverReachARestrictedFile() throws Exception {
        Fx fx = fixture();
        Nurse n1 = newNurse();
        restrictOk(fx.patient(), staffTarget(n1, "ALL"));
        long p = fx.patient();
        for (String spelling : List.of("0x" + Long.toHexString(p), "0X" + Long.toHexString(p), "+" + p, "0" + p, "%2B" + p)) {
            for (String suffix : List.of("", "/medical", "/timeline")) {
                MvcResult r = hit(n1.who(), "GET", "/api/patients/" + spelling + suffix);
                assertNotEquals(200, r.getResponse().getStatus(), spelling + suffix);
                assertTrue(r.getResponse().getStatus() >= 400, spelling + suffix);
            }
            assertNotEquals(204, hit(n1.who(), "DELETE", "/api/patients/" + spelling).getResponse().getStatus(), spelling);
        }
        // a restricted administrator cannot delete through any spelling either
        long adminId = count("select id from staff_members where auth0subject = ?", SUB_ADMIN);
        Map<String, Object> onAdmin = staffTarget(n1, "ALL");
        onAdmin.put("targetStaffId", adminId);
        assertEquals(201, as(staffAs(SUB_LEGACY), post("/api/patients/" + p + "/restrictions").contentType(MediaType.APPLICATION_JSON)
                .content(om.writeValueAsString(onAdmin))).getResponse().getStatus());
        for (String spelling : List.of("" + p, "0x" + Long.toHexString(p), "+" + p)) {
            int st = hit(asRole(AccessRole.ADMIN), "DELETE", "/api/patients/" + spelling).getResponse().getStatus();
            assertTrue(st != 200 && st != 204, spelling + " -> " + st);
        }
        assertEquals(1, count("select count(*) from patients where id = ?", p));
        // the answer is the same 404 for a caller with no restriction at all
        assertEquals(404, hit(asRole(AccessRole.NURSE), "GET", "/api/patients/0x" + Long.toHexString(p)).getResponse().getStatus());
    }

    @Test
    void anOverrideOnlyBypassesRestrictionsRecordedBeforeItStarted() throws Exception {
        Fx fx = fixture();
        Nurse n1 = newNurse();
        long first = restrictOk(fx.patient(), staffTarget(n1, "MEDICAL"));
        String medical = "/api/patients/" + fx.patient() + "/medical";
        String timeline = "/api/patients/" + fx.patient() + "/timeline";
        assertEquals(403, hit(n1.who(), "GET", medical).getResponse().getStatus());
        clock.plus(Duration.ofMinutes(1));
        assertEquals(200, override(n1.who(), fx.patient(), BOTH).getResponse().getStatus());
        assertEquals(200, hit(n1.who(), "GET", medical).getResponse().getStatus());
        assertEquals(200, as(asRole(AccessRole.ADMIN), post("/api/patients/" + fx.patient() + "/restrictions/" + first + "/revoke")).getResponse().getStatus());
        clock.plus(Duration.ofMinutes(1));
        restrictOk(fx.patient(), staffTarget(n1, "ALL"));
        assertEquals(403, hit(n1.who(), "GET", medical).getResponse().getStatus());
        assertEquals(403, hit(n1.who(), "GET", timeline).getResponse().getStatus());
        assertEquals(List.of(), idsOf(json(as(n1.who(), get("/api/patients").param("ids", "" + fx.patient()))).get("items"), "id"));
        // a fresh override covers the new restriction
        assertEquals(200, override(n1.who(), fx.patient(), BOTH).getResponse().getStatus());
        assertEquals(200, hit(n1.who(), "GET", timeline).getResponse().getStatus());
    }

    @Test
    void aStaffMemberCannotCreateOrRevokeARestrictionThatNamesThem() throws Exception {
        Fx fx = fixture();
        Nurse other = newNurse();
        long rid = restrictOk(fx.patient(), staffTarget(other, "MESSAGES"));
        long adminId = count("select id from staff_members where auth0subject = ?", SUB_ADMIN);
        Map<String, Object> self = staffTarget(other, "ALL");
        self.put("targetStaffId", adminId);
        MvcResult r = as(asRole(AccessRole.ADMIN), post("/api/patients/" + fx.patient() + "/restrictions").contentType(MediaType.APPLICATION_JSON)
                .content(om.writeValueAsString(self)));
        assertEquals(409, r.getResponse().getStatus());
        assertEquals("SELF_RESTRICTION", json(r).get("error").asText());
        assertEquals("Another administrator must change a restriction that names you", json(r).get("message").asText());
        assertEquals(1, count("select count(*) from audit_events where patient_id = ? and action = 'ACCESS_DENIED' and actor_sub = ? and detail = 'self-restriction'",
                fx.patient(), SUB_ADMIN));
        // a restriction that names the officer, made by an administrator, cannot be revoked by the officer
        Nurse officer = newNurse();
        jdbc.update("update staff_members set privacy_officer = true where id = ?", officer.staffId());
        long named = restrictOk(fx.patient(), staffTarget(officer, "MESSAGES"));
        MvcResult rev = as(officer.who(), post("/api/patients/" + fx.patient() + "/restrictions/" + named + "/revoke"));
        assertEquals(409, rev.getResponse().getStatus());
        assertEquals("SELF_RESTRICTION", json(rev).get("error").asText());
        assertEquals(0, count("select count(*) from patient_access_restrictions where id = ? and revoked_at is not null", named));
        // another administrator can
        assertEquals(200, as(asRole(AccessRole.ADMIN), post("/api/patients/" + fx.patient() + "/restrictions/" + named + "/revoke")).getResponse().getStatus());
        assertEquals(200, as(asRole(AccessRole.ADMIN), post("/api/patients/" + fx.patient() + "/restrictions/" + rid + "/revoke")).getResponse().getStatus());
    }

    @Test
    void clearingAFlagNeedsAccessToBothFilesOfThePair() throws Exception {
        Fx fx = fixture();
        long other = patient();
        JsonNode flag = json(as(asRole(AccessRole.ADMIN), post("/api/patients/" + other + "/duplicate-flags").contentType(MediaType.APPLICATION_JSON)
                .content("{\"otherPatientId\":" + fx.patient() + "}")));
        long flagId = flag.get("id").asLong();
        Nurse n1 = newNurse();
        restrictOk(fx.patient(), staffTarget(n1, "DEMOGRAPHICS"));
        // the nurse names the file she may open; the flag's other file is restricted for her
        MvcResult r = as(n1.who(), post("/api/patients/" + other + "/duplicate-flags/" + flagId + "/clear"));
        assertEquals(403, r.getResponse().getStatus());
        assertEquals("RESTRICTED", json(r).get("error").asText());
        assertEquals("OPEN", jdbc.queryForObject("select status from patient_duplicate_flags where id = ?", String.class, flagId));
        assertEquals(200, as(asRole(AccessRole.NURSE), post("/api/patients/" + other + "/duplicate-flags/" + flagId + "/clear")).getResponse().getStatus());
    }

    @Test
    void aNumberInUseOnARestrictedFileAnswers409WithNoCandidates() throws Exception {
        Fx fx = fixture();
        long mine = patient();
        String nam = uniqueNam();
        assertEquals(200, as(asRole(AccessRole.ADMIN), org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/patients/" + fx.patient() + "/health-number")
                .contentType(MediaType.APPLICATION_JSON).content("{\"healthNumber\":\"" + nam + "\"}")).getResponse().getStatus());
        Nurse n1 = newNurse();
        restrictOk(fx.patient(), staffTarget(n1, "ALL"));
        MvcResult r = as(n1.who(), org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/patients/" + mine + "/health-number")
                .contentType(MediaType.APPLICATION_JSON).content("{\"healthNumber\":\"" + nam + "\"}"));
        assertEquals(409, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        assertEquals("HEALTH_NUMBER_IN_USE", json(r).get("error").asText());
        assertEquals(0, json(r).get("details").get("candidates").size());
    }

    // ---- helpers

    private List<Long> alertPatients(RequestPostProcessor who, long patient) throws Exception {
        List<Long> out = new ArrayList<>();
        for (JsonNode a : json(as(who, get("/api/alerts")))) {
            if (a.get("patientId").asLong() == patient) {
                out.add(patient);
            }
        }
        return out;
    }

    private static int countPatient(JsonNode list, long patient) {
        int n = 0;
        for (JsonNode r : list) {
            if (r.get("patientId").asLong() == patient) {
                n++;
            }
        }
        return n;
    }

    private static List<JsonNode> rowsOf(JsonNode arrivals, long appointmentId) {
        List<JsonNode> out = new ArrayList<>();
        for (JsonNode r : arrivals.get("rows")) {
            if (r.get("appointmentId").asLong() == appointmentId) {
                out.add(r);
            }
        }
        return out;
    }

    private static int flagsOf(JsonNode flags, long patient) {
        int n = 0;
        for (JsonNode f : flags) {
            if (f.get("a").get("id").asLong() == patient || f.get("b").get("id").asLong() == patient) {
                n++;
            }
        }
        return n;
    }

    private static List<Long> idsOf(JsonNode list, String field) {
        List<Long> out = new ArrayList<>();
        for (JsonNode n : list) {
            out.add(n.get(field).asLong());
        }
        return out;
    }

    private static List<String> textsOf(JsonNode list) {
        List<String> out = new ArrayList<>();
        for (JsonNode n : list) {
            out.add(n.asText());
        }
        return out;
    }
}
