package com.aftercare.aftercareapi.support;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDate;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** Helpers of the phase 1B desk tests (obviously fake data: names start with "Zzz-Test", numbers come from uniqueNam()). */
public abstract class DeskTestData extends IntegrationTest {

    /** The subject of a fresh staff member of this access role (own rate-limit bucket); use {@code staffAs(sub)} to call. */
    protected String newStaffSub(String accessRole) {
        String sub = "test|desk-" + uniqueSuffix();
        ensureStaff(sub, "Desk " + accessRole.toLowerCase(), accessRole, true);
        return sub;
    }

    /** A letters-only unique string (a name part with digits could look like a health number). */
    protected static String letters() {
        StringBuilder b = new StringBuilder();
        for (char c : uniqueSuffix().toCharArray()) {
            b.append(Character.isDigit(c) ? (char) ('g' + (c - '0')) : c);
        }
        return b.toString();
    }

    protected MvcResult send(RequestPostProcessor who, String method, String url, String body) throws Exception {
        var b = switch (method) {
            case "POST" -> post(url);
            case "PUT" -> put(url);
            case "DELETE" -> delete(url);
            default -> get(url);
        };
        if (body != null) {
            b = b.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return as(who, b);
    }

    protected String raw(MvcResult r) throws Exception {
        return r.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    }

    /** A patient registered with names, an optional birth date and an optional phone. Returns the id. */
    protected long newPatientWith(String first, String last, String dob, String phone) throws Exception {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("firstName", first);
        m.put("lastName", last);
        if (dob != null) m.put("dateOfBirth", dob);
        if (phone != null) m.put("phone", phone);
        MvcResult r = call(post("/api/patients/register").contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(m)));
        if (r.getResponse().getStatus() != 201) {
            throw new AssertionError("register -> " + r.getResponse().getStatus() + " " + raw(r));
        }
        return json(r).get("id").asLong();
    }

    /** A unique, well-formed number for a birth date (YY, MM + 50 when {@code female}, DD) with fake letters. */
    protected static String namFor(LocalDate dob, boolean female) {
        String letters = uniqueNam().substring(0, 4);
        return letters + String.format("%02d%02d%02d", dob.getYear() % 100, dob.getMonthValue() + (female ? 50 : 0),
                dob.getDayOfMonth()) + "00";
    }

    /** Sets a number through the clinical endpoint (ADMIN), asserting success. */
    protected void clinicalNumber(long patientId, String nam) throws Exception {
        MvcResult r = call(put("/api/patients/" + patientId + "/health-number").contentType(MediaType.APPLICATION_JSON)
                .content("{\"healthNumber\":\"" + nam + "\"}"));
        if (r.getResponse().getStatus() != 200) {
            throw new AssertionError("set number -> " + r.getResponse().getStatus() + " " + raw(r));
        }
    }
}
