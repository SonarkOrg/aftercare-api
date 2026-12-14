package com.aftercare.aftercareapi.security;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.support.DeskTestData;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * PRIV-A-40 acceptance 8, 9 and the settings resource, in a context where the gates are enforced the way a deployed profile
 * enforces them (the suite itself runs under profile {@code test}, where nothing changes). Fake data only (« Zzz-Test »).
 */
@TestPropertySource(properties = "aftercare.privacy-gates.enforce=true")
class PrivacyGateTests extends DeskTestData {

    @BeforeEach
    @AfterEach
    void gatesOff() {
        jdbc.update("update privacy_gates set enabled = false, decision_ref = null, decided_at = null, decided_by_sub = null, decided_by_name = null");
    }

    private List<String> permissions(AccessRole role) throws Exception {
        List<String> out = new ArrayList<>();
        json(as(asRole(role), get("/api/me"))).get("permissions").forEach(x -> out.add(x.asText()));
        return out;
    }

    private MvcResult gate(String sub, String key, String body) throws Exception {
        return send(staffAs(sub), "PUT", "/api/settings/privacy-gates/" + key, body);
    }

    private void enable(String key, String ref) throws Exception {
        MvcResult r = gate(SUB_ADMIN, key, "{\"enabled\":true,\"decisionRef\":\"" + ref + "\"}");
        assertEquals(200, r.getResponse().getStatus(), raw(r));
    }

    private long gateRows() {
        return jdbc.queryForObject("select count(*) from audit_events where action = 'PRIVACY_GATE_CHANGED'", Long.class);
    }

    @Test
    void aFreshDatabaseGrantsCaptureToNoRoleAndReceptionCannotUseTheCardEndpoint() throws Exception {
        for (AccessRole role : AccessRole.values()) {
            assertFalse(permissions(role).contains("HEALTH_CARD_CAPTURE"), role.name());
        }
        // the rest of each role is untouched (ADMIN keeps every other permission)
        assertEquals(16, permissions(AccessRole.ADMIN).size()); // 15 + RESTRICTION_MANAGE (PRIV-A-07)
        long id = newPatientWith("Zzz-Test Gate", "Gate" + letters(), "1950-01-02", null);
        MvcResult r = send(asRole(AccessRole.RECEPTION), "PUT", "/api/patients/" + id + "/health-card",
                "{\"healthNumber\":\"" + namFor(LocalDate.of(1950, 1, 2), false) + "\"}");
        assertEquals(403, r.getResponse().getStatus());
    }

    @Test
    void enablingNeedsADecisionReferenceThenReceptionGetsCaptureAndOneAuditRowIsWritten() throws Exception {
        long before = gateRows();
        for (String body : List.of("{\"enabled\":true}", "{\"enabled\":true,\"decisionRef\":\"   \"}")) {
            MvcResult r = gate(SUB_ADMIN, "HEALTH_CARD_CAPTURE", body);
            assertEquals(400, r.getResponse().getStatus(), body);
            assertTrue(json(r).get("fieldErrors").has("decisionRef"));
        }
        assertEquals(400, gate(SUB_ADMIN, "HEALTH_CARD_CAPTURE", "{\"enabled\":true,\"decisionRef\":\"TREM 6854 1212\"}").getResponse().getStatus());
        assertEquals(400, gate(SUB_ADMIN, "HEALTH_CARD_CAPTURE", "{\"enabled\":true,\"decisionRef\":\"" + "x".repeat(201) + "\"}").getResponse().getStatus());
        assertEquals(400, gate(SUB_ADMIN, "HEALTH_CARD_CAPTURE", "{\"decisionRef\":\"ok\"}").getResponse().getStatus());
        assertEquals(before, gateRows(), "refused changes write nothing");
        assertFalse(permissions(AccessRole.RECEPTION).contains("HEALTH_CARD_CAPTURE"));

        MvcResult ok = gate(SUB_ADMIN, "HEALTH_CARD_CAPTURE", "{\"enabled\":true,\"decisionRef\":\"Z-DECISION Q1 2026-11-27\"}");
        assertEquals(200, ok.getResponse().getStatus(), raw(ok));
        JsonNode j = json(ok);
        assertEquals("HEALTH_CARD_CAPTURE", j.get("gate").asText());
        assertTrue(j.get("enabled").asBoolean());
        assertEquals("Z-DECISION Q1 2026-11-27", j.get("decisionRef").asText());
        assertEquals("Test Admin", j.get("decidedByName").asText());
        assertNotNull(j.get("decidedAt").asText());
        assertFalse(raw(ok).contains("decidedBySub") || raw(ok).contains(SUB_ADMIN), "the decider's login is never returned");
        assertEquals(before + 1, gateRows());
        assertEquals("gate=HEALTH_CARD_CAPTURE; on; ref=Z-DECISION Q1 2026-11-27", jdbc.queryForObject(
                "select detail from audit_events where action = 'PRIVACY_GATE_CHANGED' order by id desc limit 1", String.class));
        assertEquals("SETTINGS", jdbc.queryForObject(
                "select resource_type from audit_events where action = 'PRIVACY_GATE_CHANGED' order by id desc limit 1", String.class));

        for (AccessRole role : AccessRole.values()) {
            assertTrue(permissions(role).contains("HEALTH_CARD_CAPTURE"), role.name());
        }
        // not a decision for anyone but an administrator
        for (AccessRole role : List.of(AccessRole.PHYSICIAN, AccessRole.NURSE, AccessRole.RECEPTION)) {
            assertEquals(403, send(asRole(role), "PUT", "/api/settings/privacy-gates/HEALTH_CARD_CAPTURE", "{\"enabled\":false}").getResponse().getStatus(), role.name());
            assertEquals(403, send(asRole(role), "GET", "/api/settings/privacy-gates", null).getResponse().getStatus(), role.name());
        }
        // switching it off again takes it away from every role at the next request
        MvcResult off = gate(SUB_ADMIN, "HEALTH_CARD_CAPTURE", "{\"enabled\":false}");
        assertEquals(200, off.getResponse().getStatus());
        assertFalse(json(off).get("enabled").asBoolean());
        assertEquals("Z-DECISION Q1 2026-11-27", json(off).get("decisionRef").asText(), "the earlier reference is kept as history");
        assertFalse(permissions(AccessRole.RECEPTION).contains("HEALTH_CARD_CAPTURE"));
        assertEquals("gate=HEALTH_CARD_CAPTURE; off", jdbc.queryForObject(
                "select detail from audit_events where action = 'PRIVACY_GATE_CHANGED' order by id desc limit 1", String.class));
    }

    @Test
    void anHonestReferenceWithADateIsAcceptedAndASameStatePutIsANoOp() throws Exception {
        long before = gateRows();
        // "sion" + 2026-11-27 is NAM-shaped but month 20 is never valid: accepted (review fix)
        MvcResult ok = gate(SUB_ADMIN, "NAM_COLLECTION", "{\"enabled\":true,\"decisionRef\":\"Décision 2026-11-27\"}");
        assertEquals(200, ok.getResponse().getStatus(), raw(ok));
        assertEquals(before + 1, gateRows());
        // enabling again with another reference changes nothing and writes nothing
        MvcResult again = gate(SUB_ADMIN, "NAM_COLLECTION", "{\"enabled\":true,\"decisionRef\":\"Zzz-Test autre\"}");
        assertEquals(200, again.getResponse().getStatus(), raw(again));
        assertEquals("Décision 2026-11-27", json(again).get("decisionRef").asText());
        assertEquals(before + 1, gateRows());
        // off, then on with a new reference: both references stay in the audit history
        assertEquals(200, gate(SUB_ADMIN, "NAM_COLLECTION", "{\"enabled\":false}").getResponse().getStatus());
        assertEquals(200, gate(SUB_ADMIN, "NAM_COLLECTION", "{\"enabled\":false}").getResponse().getStatus());
        assertEquals(before + 2, gateRows(), "a second off is a no-op");
        enable("NAM_COLLECTION", "Zzz-Test Décision 2026-12-01");
        List<String> details = jdbc.queryForList("select detail from audit_events where action = 'PRIVACY_GATE_CHANGED'"
                + " and detail like 'gate=NAM_COLLECTION%' order by id desc limit 3", String.class);
        assertEquals(List.of("gate=NAM_COLLECTION; on; ref=Zzz-Test Décision 2026-12-01", "gate=NAM_COLLECTION; off",
                "gate=NAM_COLLECTION; on; ref=Décision 2026-11-27"), details);
        // a valid number pasted anywhere in the reference is still refused
        assertEquals(400, gate(SUB_ADMIN, "HEALTH_CARD_CAPTURE", "{\"enabled\":true,\"decisionRef\":\"vu TREM.6854.1212 ok\"}").getResponse().getStatus());
    }

    @Test
    void listIsInGateOrderAndAnUnknownGateIs404() throws Exception {
        JsonNode list = json(send(staffAs(SUB_ADMIN), "GET", "/api/settings/privacy-gates", null));
        assertEquals(2, list.size());
        assertEquals("NAM_COLLECTION", list.get(0).get("gate").asText(), "P1 first, then Q1 (enum order)");
        assertEquals("HEALTH_CARD_CAPTURE", list.get(1).get("gate").asText());
        for (JsonNode g : list) {
            assertFalse(g.get("enabled").asBoolean());
            assertTrue(g.get("decisionRef").isNull());
        }
        assertEquals(404, gate(SUB_ADMIN, "PORTAL", "{\"enabled\":false}").getResponse().getStatus());
    }

    @Test
    void whileNamCollectionIsOffTheFourNamPathsAnswer409AndChangeNothing() throws Exception {
        // capture on, collection off: the permission passes, the collection gate still refuses
        enable("HEALTH_CARD_CAPTURE", "Z-DECISION Q1");
        LocalDate dob = LocalDate.of(1951, 3, 4);
        long id = newPatientWith("Zzz-Test Nam", "Nam" + letters(), dob.toString(), null);
        String nam = namFor(dob, false);

        List<MvcResult> refused = List.of(
                send(staffAs(SUB_ADMIN), "PUT", "/api/patients/" + id + "/health-number", "{\"healthNumber\":\"" + nam + "\"}"),
                send(asRole(AccessRole.RECEPTION), "PUT", "/api/patients/" + id + "/health-card", "{\"healthNumber\":\"" + nam + "\"}"),
                send(asRole(AccessRole.RECEPTION), "PUT", "/api/patients/" + id + "/health-card", "{\"seen\":true}"),
                send(asRole(AccessRole.RECEPTION), "POST", "/api/patients/quick", "{\"firstName\":\"Zzz-Test Q\",\"lastName\":\"Q" + letters()
                        + "\",\"dateOfBirth\":\"1952-05-06\",\"healthNumber\":\"" + uniqueNam() + "\",\"confirmNew\":true}"),
                send(asRole(AccessRole.RECEPTION), "POST", "/api/patients/search", "{\"healthNumber\":\"" + nam + "\"}"));
        for (MvcResult r : refused) {
            assertEquals(409, r.getResponse().getStatus(), raw(r));
            JsonNode j = json(r);
            assertEquals("NAM_COLLECTION_OFF", j.get("error").asText());
            assertEquals("Health numbers are not collected in this clinic", j.get("message").asText());
            assertFalse(raw(r).contains(nam));
        }
        Map<String, Object> row = jdbc.queryForMap("select health_number_enc, health_number_hash from patients where id = ?", id);
        assertNull(row.get("health_number_enc"));
        assertNull(row.get("health_number_hash"));
        assertEquals(0, jdbc.queryForObject("select count(*) from patients where first_name = 'Zzz-Test Q'", Integer.class));

        // quick create without a number still works, and so does a search by name
        MvcResult q = send(asRole(AccessRole.RECEPTION), "POST", "/api/patients/quick", "{\"firstName\":\"Zzz-Test Plain\",\"lastName\":\"Plain"
                + letters() + "\",\"dateOfBirth\":\"1953-07-08\",\"confirmNew\":true}");
        assertEquals(201, q.getResponse().getStatus(), raw(q));
        assertEquals(200, send(asRole(AccessRole.RECEPTION), "POST", "/api/patients/search", "{\"query\":\"Plain\"}").getResponse().getStatus());
    }

    @Test
    void whileNamCollectionIsOffAConfirmedReplaceAlsoAnswers409AndKeepsTheStoredNumber() throws Exception {
        enable("NAM_COLLECTION", "Z-DECISION P1");
        enable("HEALTH_CARD_CAPTURE", "Z-DECISION Q1");
        LocalDate dob = LocalDate.of(1956, 1, 2);
        long id = newPatientWith("Zzz-Test Keep2", "Keep" + letters(), dob.toString(), null);
        clinicalNumber(id, namFor(dob, false));
        Map<String, Object> before = jdbc.queryForMap("select health_number_enc, health_number_hash from patients where id = ?", id);
        long setRows = jdbc.queryForObject("select count(*) from audit_events where patient_id = ? and action = 'HEALTH_NUMBER_SET'", Long.class, id);
        gate(SUB_ADMIN, "NAM_COLLECTION", "{\"enabled\":false}");
        String nam = namFor(dob, false);
        MvcResult r = send(asRole(AccessRole.RECEPTION), "PUT", "/api/patients/" + id + "/health-card",
                "{\"healthNumber\":\"" + nam + "\",\"confirmReplace\":true}");
        assertEquals(409, r.getResponse().getStatus(), raw(r));
        assertEquals("NAM_COLLECTION_OFF", json(r).get("error").asText());
        assertFalse(raw(r).contains(nam));
        assertEquals(before, jdbc.queryForMap("select health_number_enc, health_number_hash from patients where id = ?", id));
        assertEquals(setRows, jdbc.queryForObject("select count(*) from audit_events where patient_id = ? and action = 'HEALTH_NUMBER_SET'", Long.class, id));
    }

    @Test
    void anExistingNumberStaysRevealableAndDeletableWhileCollectionIsOff() throws Exception {
        enable("NAM_COLLECTION", "Z-DECISION P1");
        LocalDate dob = LocalDate.of(1954, 9, 10);
        long id = newPatientWith("Zzz-Test Keep", "Keep" + letters(), dob.toString(), null);
        clinicalNumber(id, namFor(dob, false));
        gate(SUB_ADMIN, "NAM_COLLECTION", "{\"enabled\":false}");
        MvcResult reveal = send(staffAs(SUB_ADMIN), "POST", "/api/patients/" + id + "/health-number/reveal", "{\"reason\":\"Z-test reveal\"}");
        assertEquals(200, reveal.getResponse().getStatus(), raw(reveal));
        assertEquals(204, send(staffAs(SUB_ADMIN), "DELETE", "/api/patients/" + id + "/health-number", null).getResponse().getStatus());
    }

    @Test
    void withBothGatesOnTheDeskWorksAsBefore() throws Exception {
        enable("NAM_COLLECTION", "Z-DECISION P1");
        enable("HEALTH_CARD_CAPTURE", "Z-DECISION Q1");
        LocalDate dob = LocalDate.of(1955, 11, 12);
        long id = newPatientWith("Zzz-Test Open", "Open" + letters(), dob.toString(), null);
        MvcResult r = send(asRole(AccessRole.RECEPTION), "PUT", "/api/patients/" + id + "/health-card",
                "{\"healthNumber\":\"" + namFor(dob, false) + "\"}");
        assertEquals(200, r.getResponse().getStatus(), raw(r));
    }
}
