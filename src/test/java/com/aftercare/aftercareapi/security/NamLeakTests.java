package com.aftercare.aftercareapi.security;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.support.DeskTestData;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * PRIV-A-01: no stored mask exists, so no read of a patient (whatever the role) carries any character of the number. Only the
 * audited reveal does. Obviously fake data: "Zzz-Test" names and numbers from namFor() (unique letters).
 */
class NamLeakTests extends DeskTestData {

    private void clean(String where, String raw, String nam) {
        assertFalse(raw.contains(nam), where + " leaked the number");
        assertFalse(raw.contains(nam.substring(4)), where + " leaked the digits");
        assertFalse(raw.contains(nam.substring(0, 4) + " ") || raw.contains(nam.substring(0, 4) + "•"), where + " leaked the letters next to a mask");
        assertFalse(raw.contains("•"), where + " carries a mask bullet");
        assertFalse(raw.contains(nam.substring(nam.length() - 2) + "\"") && raw.contains("•"), where + " leaked the tail of a mask");
        assertFalse(raw.contains("healthNumberMasked"), where + " names the removed member");
        assertFalse(raw.contains("health_number"), where + " names a column");
    }

    @Test
    void everyReadAndTheSetResponseAreCleanForEveryRoleAndOnlyTheRevealCarriesTheNumber() throws Exception {
        LocalDate dob = LocalDate.of(1963, 7, 8);
        String last = "Leak" + letters();
        long id = newPatientWith("Zzz-Test Leak", last, dob.toString(), "438-555-0177");
        String nam = namFor(dob, false);

        MvcResult set = call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/patients/" + id + "/health-number")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"healthNumber\":\"" + nam + "\"}"));
        assertEquals(200, set.getResponse().getStatus());
        assertEquals("{\"healthNumberOnFile\":true}", raw(set));

        List<String> gets = List.of("/api/patients", "/api/patients/" + id, "/api/patients/" + id + "/medical",
                "/api/patients/" + id + "/timeline", "/api/patients/" + id + "/audit", "/api/patients/" + id + "/appointments",
                "/api/patients/" + id + "/contact-preferences", "/api/patients/" + id + "/documents",
                "/api/patients/" + id + "/emergency-contacts", "/api/patients/" + id + "/care-team",
                "/api/patients/" + id + "/duplicate-flags", "/api/appointments", "/api/appointments/arrivals");
        int ok = 0;
        for (AccessRole role : AccessRole.values()) {
            String sub = newStaffSub(role.name());
            for (String url : gets) {
                MvcResult r = send(staffAs(sub), "GET", url, null);
                int s = r.getResponse().getStatus();
                assertTrue(s == 200 || s == 403 || s == 404, role + " " + url + " -> " + s);
                if (s == 200) ok++;
                clean(role + " GET " + url, raw(r), nam);
            }
            for (String body : List.of("{\"query\":\"" + last + "\"}", "{\"healthNumber\":\"" + nam + "\"}")) {
                clean(role + " search", raw(send(staffAs(sub), "POST", "/api/patients/search", body)), nam);
            }
            clean(role + " health-card", raw(send(staffAs(sub), "PUT", "/api/patients/" + id + "/health-card", "{\"healthNumber\":\"" + nam + "\",\"cardExpiry\":\"2030-01\"}")), nam);
            MvcResult put = send(staffAs(sub), "PUT", "/api/patients/" + id + "/health-number", "{\"healthNumber\":\"" + nam + "\"}");
            clean(role + " PUT health-number", raw(put), nam);
        }
        assertTrue(ok > 20, "the reads actually answered (" + ok + ")");

        // the reveal is the only place the number leaves the server
        MvcResult reveal = call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/patients/" + id + "/health-number/reveal")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"reason\":\"Zzz-Test leak check\"}"));
        assertEquals(200, reveal.getResponse().getStatus());
        assertTrue(raw(reveal).contains(nam));
        assertFalse(raw(reveal).contains("Masked"));
    }

    @Test
    void aRevealReasonHoldingANumberIs400AndWritesNoAuditRow() throws Exception {
        LocalDate dob = LocalDate.of(1965, 9, 10);
        long id = newPatientWith("Zzz-Test Reason", "Reason" + letters(), dob.toString(), null);
        String nam = namFor(dob, false);
        clinicalNumber(id, nam);
        String spaced = nam.substring(0, 4) + " " + nam.substring(4, 8) + " " + nam.substring(8);
        long before = jdbc.queryForObject("select count(*) from audit_events where action = 'HEALTH_NUMBER_REVEALED'", Long.class);
        for (String reason : List.of("vérif " + spaced, "Zzz " + nam, nam.toLowerCase())) {
            MvcResult r = call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/patients/" + id + "/health-number/reveal")
                    .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"reason\":\"" + reason + "\"}"));
            assertEquals(400, r.getResponse().getStatus(), reason);
            assertEquals("must not contain a health number", json(r).get("fieldErrors").get("reason").asText());
            assertFalse(raw(r).contains(nam.substring(4)), "the 400 does not echo the number");
        }
        assertEquals(before, jdbc.queryForObject("select count(*) from audit_events where action = 'HEALTH_NUMBER_REVEALED'", Long.class));
        // an ordinary reason with a date still works
        MvcResult ok = call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/patients/" + id + "/health-number/reveal")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"reason\":\"Facturation 2026-11-27\"}"));
        assertEquals(200, ok.getResponse().getStatus(), raw(ok));
        assertEquals(before + 1, jdbc.queryForObject("select count(*) from audit_events where action = 'HEALTH_NUMBER_REVEALED'", Long.class));
    }

    @Test
    void medicalSaysOnFileTrueAfterSetFalseAfterDeleteAndFalseForAPatientWithoutOne() throws Exception {
        LocalDate dob = LocalDate.of(1964, 8, 9);
        long id = newPatientWith("Zzz-Test None", "None" + letters(), dob.toString(), null);
        var get = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/patients/" + id + "/medical");
        assertFalse(json(call(get)).get("healthNumberOnFile").asBoolean());
        clinicalNumber(id, namFor(dob, false));
        assertTrue(json(call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/patients/" + id + "/medical"))).get("healthNumberOnFile").asBoolean());
        assertEquals(204, call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/patients/" + id + "/health-number")).getResponse().getStatus());
        assertFalse(json(call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/patients/" + id + "/medical"))).get("healthNumberOnFile").asBoolean());
    }
}
