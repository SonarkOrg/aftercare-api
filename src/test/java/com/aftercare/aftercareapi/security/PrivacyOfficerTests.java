package com.aftercare.aftercareapi.security;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** PRIV-A-23: the per-person privacy officer flag adds AUDIT_READ and RESTRICTION_MANAGE (PRIV-A-07) and nothing else. Fake staff only. */
class PrivacyOfficerTests extends IntegrationTest {

    private static final List<String> CLINICAL_PLUS_AUDIT = List.of("PATIENT_READ", "PATIENT_WRITE", "CLINICAL_READ", "CLINICAL_WRITE",
            "HEALTH_NUMBER_REVEAL", "HEALTH_CARD_CAPTURE", "APPOINTMENT_READ", "APPOINTMENT_WRITE", "FORMS_READ", "REPORTS_READ",
            "AUDIT_READ", "RESTRICTION_MANAGE", "STAFF_READ", "SETTINGS_READ");
    private static final List<String> RECEPTION_PLUS_AUDIT = List.of("PATIENT_READ", "PATIENT_WRITE", "HEALTH_CARD_CAPTURE",
            "APPOINTMENT_READ", "APPOINTMENT_WRITE", "FORMS_READ", "AUDIT_READ", "RESTRICTION_MANAGE", "STAFF_READ", "SETTINGS_READ");

    /** A fresh active staff member of this access role with its own login; returns {id, sub}. */
    private Object[] member(String accessRole) throws Exception {
        String u = uniq();
        String sub = "test|po-" + u;
        long id = newStaff("Zzz-Test Officer " + u, "NURSE", accessRole, null, sub);
        return new Object[]{id, sub};
    }

    private MvcResult putStaff(org.springframework.test.web.servlet.request.RequestPostProcessor who, long id, String sub, String accessRole, Boolean officer) throws Exception {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("displayName", "Zzz-Test Officer " + id);
        m.put("role", "NURSE");
        m.put("accessRole", accessRole);
        m.put("auth0Subject", sub);
        if (officer != null) m.put("privacyOfficer", officer);
        return as(who, put("/api/staff/" + id).contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(m)));
    }

    private int status(String sub, String url) throws Exception {
        return as(staffAs(sub), get(url)).getResponse().getStatus();
    }

    private List<String> permissions(String sub) throws Exception {
        List<String> out = new ArrayList<>();
        json(as(staffAs(sub), get("/api/me"))).get("permissions").forEach(x -> out.add(x.asText()));
        return out;
    }

    private long officerRows(long staffId) {
        return jdbc.queryForObject("select count(*) from audit_events where action = 'STAFF_ROLE_CHANGED' and resource_id = ? and detail like 'privacyOfficer=%'",
                Long.class, staffId);
    }

    @Test
    void aNurseWithTheFlagReadsTheAuditLogButGainsNothingElse() throws Exception {
        Object[] m = member("NURSE");
        long id = (Long) m[0];
        String sub = (String) m[1];
        long patient = newPatient();
        assertEquals(403, status(sub, "/api/audit"), "flag off");
        assertEquals(403, status(sub, "/api/patients/" + patient + "/audit"));

        assertEquals(200, putStaff(asRole(AccessRole.ADMIN), id, sub, "NURSE", true).getResponse().getStatus());
        // next request, no restart: roles are read per request
        assertEquals(200, status(sub, "/api/audit"));
        assertEquals(200, status(sub, "/api/patients/" + patient + "/audit"));
        assertEquals(200, status(sub, "/api/staff"), "STAFF_READ unchanged");
        assertEquals(403, as(staffAs(sub), post("/api/staff").contentType(MediaType.APPLICATION_JSON)
                .content("{\"displayName\":\"X\",\"role\":\"NURSE\",\"accessRole\":\"NURSE\"}")).getResponse().getStatus());
        assertEquals(403, as(staffAs(sub), put("/api/settings/clinic").contentType(MediaType.APPLICATION_JSON).content("{}")).getResponse().getStatus());
        assertEquals(403, as(staffAs(sub), delete("/api/patients/" + patient)).getResponse().getStatus());
        assertEquals(CLINICAL_PLUS_AUDIT, permissions(sub));

        assertEquals(200, putStaff(asRole(AccessRole.ADMIN), id, sub, "NURSE", false).getResponse().getStatus());
        assertEquals(403, status(sub, "/api/audit"), "flag off again, next request");
    }

    @Test
    void receptionWithTheFlagOnlyGainsAuditRead() throws Exception {
        Object[] m = member("RECEPTION");
        long id = (Long) m[0];
        String sub = (String) m[1];
        long patient = newPatient();
        assertEquals(200, putStaff(asRole(AccessRole.ADMIN), id, sub, "RECEPTION", true).getResponse().getStatus());
        assertEquals(RECEPTION_PLUS_AUDIT, permissions(sub));
        assertFalse(permissions(sub).contains("CLINICAL_READ"));
        assertEquals(200, status(sub, "/api/audit"));
        assertEquals(403, status(sub, "/api/patients/" + patient + "/medical"));
    }

    @Test
    void onlyAnAdministratorChangesTheFlagAndEachChangeIsOneAuditRow() throws Exception {
        Object[] m = member("NURSE");
        long id = (Long) m[0];
        String sub = (String) m[1];
        assertEquals(403, putStaff(asRole(AccessRole.NURSE), id, sub, "NURSE", true).getResponse().getStatus());
        assertEquals(0, officerRows(id));
        MvcResult on = putStaff(asRole(AccessRole.ADMIN), id, sub, "NURSE", true);
        assertEquals(200, on.getResponse().getStatus());
        assertTrue(json(on).get("privacyOfficer").asBoolean());
        assertEquals(1, officerRows(id));
        assertEquals("privacyOfficer=on", jdbc.queryForObject("select detail from audit_events where action = 'STAFF_ROLE_CHANGED' and resource_id = ? order by id desc limit 1",
                String.class, id));
        // a request without the field keeps the value, and writes no row
        MvcResult keep = putStaff(asRole(AccessRole.ADMIN), id, sub, "NURSE", null);
        assertEquals(200, keep.getResponse().getStatus());
        assertTrue(json(keep).get("privacyOfficer").asBoolean());
        assertEquals(1, officerRows(id));
        // same value again: no row
        putStaff(asRole(AccessRole.ADMIN), id, sub, "NURSE", true);
        assertEquals(1, officerRows(id));
        // off
        MvcResult off = putStaff(asRole(AccessRole.ADMIN), id, sub, "NURSE", false);
        assertFalse(json(off).get("privacyOfficer").asBoolean());
        assertEquals(2, officerRows(id));
        assertEquals("privacyOfficer=off", jdbc.queryForObject("select detail from audit_events where action = 'STAFF_ROLE_CHANGED' and resource_id = ? order by id desc limit 1",
                String.class, id));
    }

    @Test
    void createWithTheFlagStoresItAndTheListShowsIt() throws Exception {
        String u = uniq();
        MvcResult r = as(asRole(AccessRole.ADMIN), post("/api/staff").contentType(MediaType.APPLICATION_JSON)
                .content("{\"displayName\":\"Zzz-Test Created " + u + "\",\"role\":\"OTHER\",\"accessRole\":\"RECEPTION\",\"privacyOfficer\":true,\"auth0Subject\":\"test|po-c-" + u + "\"}"));
        assertEquals(201, r.getResponse().getStatus());
        long id = json(r).get("id").asLong();
        assertTrue(json(r).get("privacyOfficer").asBoolean());
        assertEquals(1, officerRows(id));
        JsonNode list = json(as(asRole(AccessRole.RECEPTION), get("/api/staff")));
        boolean seen = false;
        for (JsonNode s : list) {
            if (s.get("id").asLong() == id) {
                seen = true;
                assertTrue(s.get("privacyOfficer").asBoolean());
            }
        }
        assertTrue(seen);
        // a create without the field defaults to false
        long plain = newStaff("Zzz-Test Plain " + u, "NURSE", null, "test|po-p-" + u);
        assertEquals(Boolean.FALSE, jdbc.queryForObject("select privacy_officer from staff_members where id = ?", Boolean.class, plain));
    }

    @Test
    void aDeactivatedOfficerLosesAccessWithTheLogin() throws Exception {
        Object[] m = member("NURSE");
        long id = (Long) m[0];
        String sub = (String) m[1];
        putStaff(asRole(AccessRole.ADMIN), id, sub, "NURSE", true);
        assertEquals(200, status(sub, "/api/audit"));
        assertEquals(200, as(asRole(AccessRole.ADMIN), post("/api/staff/" + id + "/deactivate")).getResponse().getStatus());
        assertEquals(403, status(sub, "/api/audit"));
    }
}
