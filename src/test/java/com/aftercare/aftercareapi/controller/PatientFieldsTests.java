package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** PRIV-A-17: gender and address are collected only when the clinic switches them on; e-mail and phone are optional. */
class PatientFieldsTests extends IntegrationTest {

    private static final String NOT_COLLECTED = "is not collected by this clinic";

    private MvcResult register(String body) throws Exception {
        return as(asRole(AccessRole.ADMIN), post("/api/patients/register?confirmNew=true").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private MvcResult update(long id, String body) throws Exception {
        return as(asRole(AccessRole.ADMIN), put("/api/patients/" + id).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private void collect(boolean gender, boolean address) {
        jdbc.update("update clinic_settings set collect_gender = ?, collect_address = ? where id = 1", gender, address);
    }

    private static String name() {
        return "Zzz-Test-" + uniq().replaceAll("[0-9]", "q");
    }

    @Test
    void withBothSwitchesOffOnlyNamesAreNeeded() throws Exception {
        String first = name();
        MvcResult ok = register("{\"firstName\":\"" + first + "\",\"lastName\":\"Fields\"}");
        assertEquals(201, ok.getResponse().getStatus(), ok.getResponse().getContentAsString());

        MvcResult g = register("{\"firstName\":\"" + name() + "\",\"lastName\":\"Fields\",\"gender\":\"female\"}");
        assertEquals(400, g.getResponse().getStatus());
        assertEquals(NOT_COLLECTED, json(g).get("fieldErrors").get("gender").asText());

        MvcResult a = register("{\"firstName\":\"" + name() + "\",\"lastName\":\"Fields\",\"address\":{\"city\":\"Laval\"}}");
        assertEquals(400, a.getResponse().getStatus());
        assertEquals(NOT_COLLECTED, json(a).get("fieldErrors").get("address").asText());

        // both at once: both field errors
        MvcResult both = register("{\"firstName\":\"" + name() + "\",\"lastName\":\"Fields\",\"gender\":\"x\",\"address\":{\"zip\":\"H2X 1Y4\"}}");
        assertEquals(400, both.getResponse().getStatus());
        assertTrue(json(both).get("fieldErrors").has("gender"));
        assertTrue(json(both).get("fieldErrors").has("address"));

        // null address and blank gender are accepted and stored as null
        MvcResult blank = register("{\"firstName\":\"" + name() + "\",\"lastName\":\"Fields\",\"address\":null,\"gender\":\"\"}");
        assertEquals(201, blank.getResponse().getStatus(), blank.getResponse().getContentAsString());
        long id = json(blank).get("id").asLong();
        Map<String, Object> row = jdbc.queryForMap("select gender, city, state, zip from patients where id = ?", id);
        for (String col : new String[]{"gender", "city", "state", "zip"}) {
            assertNull(row.get(col), col);
        }
        // an address of empty parts is the same as none
        assertEquals(201, register("{\"firstName\":\"" + name() + "\",\"lastName\":\"Fields\",\"address\":{\"city\":\" \",\"state\":\"\",\"zip\":\"\"}}").getResponse().getStatus());
    }

    @Test
    void updateRefusesANonCollectedValueAndKeepsWhatIsStored() throws Exception {
        collect(true, true);
        MvcResult reg = register("{\"firstName\":\"" + name() + "\",\"lastName\":\"Fields\",\"gender\":\"female\","
                + "\"address\":{\"city\":\"Laval\",\"state\":\"QC\",\"zip\":\"H7N 1A1\"}}");
        assertEquals(201, reg.getResponse().getStatus(), reg.getResponse().getContentAsString());
        JsonNode created = json(reg);
        long id = created.get("id").asLong();
        assertEquals("female", created.get("gender").asText());
        assertEquals("Laval", created.get("address").get("city").asText());
        String first = created.get("firstName").asText();

        collect(false, false);
        // the stored values are still there, but no output carries them
        assertEquals("female", jdbc.queryForObject("select gender from patients where id = ?", String.class, id));
        JsonNode one = json(as(asRole(AccessRole.ADMIN), get("/api/patients/" + id)));
        assertTrue(one.get("gender").isNull(), one.toString());
        assertTrue(one.get("address").isNull(), one.toString());
        // the list rows have no gender or address member at all (PRIV-A-03)
        String listBody = as(asRole(AccessRole.ADMIN), get("/api/patients?ids=" + id)).getResponse().getContentAsString();
        assertFalse(listBody.contains("\"gender\"") || listBody.contains("\"address\""), listBody);
        // a PUT without them keeps the stored values and records no gender/address change
        MvcResult put = update(id, "{\"firstName\":\"" + first + "\",\"lastName\":\"Renamed\",\"email\":\"zzz-fields@example.com\"}");
        assertEquals(200, put.getResponse().getStatus(), put.getResponse().getContentAsString());
        assertTrue(json(put).get("gender").isNull());
        Map<String, Object> row = jdbc.queryForMap("select gender, city, state, zip from patients where id = ?", id);
        assertEquals("female", row.get("gender"));
        assertEquals("Laval", row.get("city"));
        assertEquals("QC", row.get("state"));
        assertEquals("H7N 1A1", row.get("zip"));
        String detail = jdbc.queryForList("select detail from audit_events where patient_id = ? and action = 'PATIENT_UPDATED' order by id desc", String.class, id).get(0);
        assertFalse(detail.contains("gender") || detail.contains("address"), detail);
        // a non-blank value is refused while the switch is off
        MvcResult bad = update(id, "{\"firstName\":\"" + first + "\",\"lastName\":\"Renamed\",\"gender\":\"male\"}");
        assertEquals(400, bad.getResponse().getStatus());
        assertEquals(NOT_COLLECTED, json(bad).get("fieldErrors").get("gender").asText());

        // switched back on: the old values are visible again and a change is recorded
        collect(true, true);
        JsonNode back = json(as(asRole(AccessRole.ADMIN), get("/api/patients/" + id)));
        assertEquals("female", back.get("gender").asText());
        MvcResult changed = update(id, "{\"firstName\":\"" + first + "\",\"lastName\":\"Renamed\",\"gender\":\"x\"}");
        assertEquals(200, changed.getResponse().getStatus());
        assertEquals("x", jdbc.queryForObject("select gender from patients where id = ?", String.class, id));
    }

    @Test
    void theSwitchesAreAdminOnlyAndAuditedByName() throws Exception {
        String body = "{\"name\":\"Clinique Test\",\"city\":\"Montréal\",\"province\":\"QC\",\"postalCode\":\"H2X 2T1\","
                + "\"phone\":\"514-555-0199\",\"defaultLanguage\":\"FR\",\"notifySeverities\":[\"HIGH\"],\"collectGender\":true}";
        MvcResult r = as(asRole(AccessRole.ADMIN), put("/api/settings/clinic").contentType(MediaType.APPLICATION_JSON).content(body));
        assertEquals(200, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        assertTrue(json(r).get("collectGender").asBoolean());
        assertFalse(json(r).get("collectAddress").asBoolean(), "an absent switch is unchanged");
        String detail = jdbc.queryForList("select detail from audit_events where action = 'CLINIC_SETTINGS_UPDATED' order by id desc", String.class).get(0);
        assertTrue(detail.contains("collectGender"), detail);
        assertFalse(detail.contains("collectAddress"), detail);
        // every role reads them (forms adapt), an unchanged save records nothing about them
        JsonNode read = json(as(asRole(AccessRole.RECEPTION), get("/api/settings/clinic")));
        assertTrue(read.get("collectGender").asBoolean());
        assertEquals(403, as(asRole(AccessRole.NURSE), put("/api/settings/clinic").contentType(MediaType.APPLICATION_JSON).content(body)).getResponse().getStatus());
        // an explicit false switches it off again
        MvcResult off = as(asRole(AccessRole.ADMIN), put("/api/settings/clinic").contentType(MediaType.APPLICATION_JSON)
                .content(body.replace("\"collectGender\":true", "\"collectGender\":false,\"collectAddress\":true")));
        assertFalse(json(off).get("collectGender").asBoolean());
        assertTrue(json(off).get("collectAddress").asBoolean());
    }

    @Test
    void emailAndPhoneAreOptionalButAnEmailMustLookLikeOne() throws Exception {
        assertEquals(201, register("{\"firstName\":\"" + name() + "\",\"lastName\":\"Fields\"}").getResponse().getStatus());
        MvcResult bad = register("{\"firstName\":\"" + name() + "\",\"lastName\":\"Fields\",\"email\":\"not-an-email\"}");
        assertEquals(400, bad.getResponse().getStatus());
        assertTrue(json(bad).get("fieldErrors").has("email"));
        assertEquals(201, register("{\"firstName\":\"" + name() + "\",\"lastName\":\"Fields\",\"email\":\"\",\"phone\":\"\"}").getResponse().getStatus());
    }
}
