package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.Services.NameKeys;
import com.aftercare.aftercareapi.Services.PhoneKeys;
import com.aftercare.aftercareapi.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Helpers of the phase 1B desk tests (walk-in, card note, family rows). The H2 database is shared and never truncated and the
 * clock freezes one business day, so every assertion is on ids created by the test. Test data is obviously fake (« Zzz-Test »).
 */
abstract class DeskTestBase extends IntegrationTest {

    protected static final String ORTHO = "ORTHOPEDIC_SURGERY";

    /**
     * A « Zzz-Test » patient made through the register endpoint with e-mail and phone, then given the search keys with JDBC so these
     * tests do not depend on the registration package (name keys, phone reverse, birth date).
     */
    protected long patient(String lastName, String phone, String email) throws Exception {
        String first = "Zzz-Test-" + uniqueSuffix();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("firstName", first);
        body.put("lastName", lastName);
        body.put("email", email == null ? "zzz-" + uniqueSuffix() + "@example.com" : email);
        body.put("phone", phone == null ? "514-555-0100" : phone);
        body.put("gender", "female");
        body.put("dateOfBirth", "1990-01-15");
        body.put("address", Map.of("city", "Montreal", "state", "QC", "zip", "H2X 1Y4"));
        // confirmNew: siblings share a phone and a birth date here on purpose; the duplicate guard is not what these tests are about
        long id = postJson("/api/patients/register?confirmNew=true", om.writeValueAsString(body)).get("id").asLong();
        jdbc.update("update patients set first_name_key = ?, last_name_key = ?, name_tokens = ?, phone_rev = ? where id = ?",
                NameKeys.of(first), NameKeys.of(lastName), NameKeys.tokensColumn(first, lastName), PhoneKeys.rev(phone == null ? "514-555-0100" : phone), id);
        return id;
    }

    protected long patient() throws Exception {
        return patient("Zzz-Test-" + uniqueSuffix(), "514-" + (200 + (int) (Math.random() * 700)) + "-" + (1000 + (int) (Math.random() * 8999)), null);
    }

    /** A random 514 phone, unique enough for one test run. */
    protected static String phone() {
        return "514-" + (200 + (int) (Math.random() * 700)) + "-" + (1000 + (int) (Math.random() * 8999));
    }

    /** An appointment of the business day at {@code time} (created for tomorrow through the endpoint, then moved with JDBC). */
    protected long today(long patientId, LocalTime time) throws Exception {
        LocalDate today = LocalDate.now(clock);
        String tomorrow = today.plusDays(1).atTime(time).toString();
        if (tomorrow.length() == 16) {
            tomorrow += ":00";
        }
        long id = newAppointment(patientId, "GENERAL_CONSULT", ORTHO, tomorrow).get("appointment").get("id").asLong();
        Instant at = today.atTime(time).atZone(clock.getZone()).toInstant();
        jdbc.update("update appointments set scheduled_at = ? where id = ?", Timestamp.from(at), id);
        return id;
    }

    protected MvcResult arrivals(AccessRole role) throws Exception {
        MvcResult r = as(asRole(role), get("/api/appointments/arrivals"));
        assertEquals(200, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        return r;
    }

    protected JsonNode rowOf(long appointmentId) throws Exception {
        return rowIn(json(arrivals(AccessRole.RECEPTION)), appointmentId);
    }

    protected static JsonNode rowIn(JsonNode arrivals, long appointmentId) {
        for (JsonNode r : arrivals.get("rows")) {
            if (r.get("appointmentId").asLong() == appointmentId) {
                return r;
            }
        }
        throw new org.opentest4j.AssertionFailedError("no row for " + appointmentId);
    }

    protected MvcResult arrive(long appointmentId) throws Exception {
        MvcResult r = as(asRole(AccessRole.RECEPTION), post("/api/appointments/" + appointmentId + "/arrival"));
        assertEquals(200, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        return r;
    }

    protected MvcResult walkIn(AccessRole role, long patientId, String type, String specialty) throws Exception {
        return as(asRole(role), post("/api/appointments/walk-in").contentType(MediaType.APPLICATION_JSON)
                .content("{\"patientId\":%d,\"type\":\"%s\",\"specialty\":\"%s\"}".formatted(patientId, type, specialty)));
    }

    protected long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }
}
