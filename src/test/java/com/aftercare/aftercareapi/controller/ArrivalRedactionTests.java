package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** The arrivals view is a reception view for every role: no specialty, intake, flags or health number, ever. */
class ArrivalRedactionTests extends IntegrationTest {

    private static final Set<String> FORBIDDEN = Set.of("specialty", "flagCount", "intake", "intakeRedacted", "flags", "healthNumber",
            "healthNumberMasked", "masked", "medical", "responseJson", "intakeSubmittedAt", "questionnaireUrl");

    private static void keys(JsonNode n, Set<String> out) {
        if (n.isObject()) {
            n.fieldNames().forEachRemaining(out::add);
            n.elements().forEachRemaining(c -> keys(c, out));
        } else if (n.isArray()) {
            n.elements().forEachRemaining(c -> keys(c, out));
        }
    }

    @Test
    void noRoleSeesClinicalOrHealthNumberFields() throws Exception {
        long p = postJson("/api/patients/register", """
                {"firstName":"Redact%s","lastName":"Desk","email":"red@example.com","phone":"514-555-0102","gender":"female",
                 "dateOfBirth":"1962-03-03","address":{"city":"Montreal","state":"QC","zip":"H2X 1Y4"}}""".formatted(uniqueSuffix())).get("id").asLong();
        assertEquals(200, call(put("/api/patients/" + p + "/health-number").contentType(MediaType.APPLICATION_JSON)
                .content("{\"healthNumber\":\"trem 6203-0312\"}")).getResponse().getStatus());
        // a surgery appointment with an intake that raises a flag (anticoagulant), made for today
        JsonNode a = newAppointment(p, "SURGERY", "ORTHOPEDIC_SURGERY", "2026-10-15T08:00:00");
        long id = a.get("appointment").get("id").asLong();
        assertEquals(201, mockMvc.perform(post("/api/public/q/" + a.get("accessCode").asText()).contentType(MediaType.APPLICATION_JSON)
                .content(intakeBody(SURGERY_URL, true, true, true))).andReturn().getResponse().getStatus());
        jdbc.update("update appointments set scheduled_at = ? where id = ?", Timestamp.from(Instant.parse("2026-10-14T17:00:00Z")), id);
        assertEquals("NEEDS_REVIEW", jdbc.queryForObject("select status from appointments where id = ?", String.class, id));

        for (AccessRole role : AccessRole.values()) {
            MvcResult r = as(asRole(role), get("/api/appointments/arrivals"));
            assertEquals(200, r.getResponse().getStatus(), role.name());
            String body = r.getResponse().getContentAsString();
            JsonNode tree = json(r);
            Set<String> names = new HashSet<>();
            // phase 1B: walkInOptions (a list of {type, specialty} pairs that have a questionnaire) is the one documented member
            // that names a specialty; it describes the clinic, not a patient. Everything else is checked as before.
            JsonNode options = tree.get("walkInOptions");
            for (JsonNode o : options) {
                Set<String> optionKeys = new HashSet<>();
                o.fieldNames().forEachRemaining(optionKeys::add);
                assertEquals(Set.of("type", "specialty"), optionKeys, role + " walkInOptions shape");
            }
            ((com.fasterxml.jackson.databind.node.ObjectNode) tree).remove("walkInOptions");
            keys(tree, names);
            for (String f : FORBIDDEN) {
                assertFalse(names.contains(f), role + " sees member " + f);
            }
            names.forEach(n -> assertFalse(n.toLowerCase().contains("health"), role + " sees member " + n));
            body = tree.toString();
            assertFalse(body.toUpperCase().contains("TREM") || body.contains("••") || body.contains("6203"), role + " sees a health number");
            assertFalse(body.contains("Eliquis"), role + " sees an intake answer");
            assertFalse(body.contains("ORTHOPEDIC_SURGERY"), role + " sees the specialty");
            boolean found = false;
            for (JsonNode row : tree.get("rows")) {
                if (row.get("appointmentId").asLong() == id) {
                    found = true;
                    assertEquals("NEEDS_REVIEW", row.get("status").asText());
                    assertEquals("RECEIVED", row.get("questionnaire").asText());
                }
            }
            assertTrue(found, role.name());
        }
        // the write responses are the same shape
        MvcResult arrive = as(asRole(AccessRole.RECEPTION), post("/api/appointments/" + id + "/arrival"));
        Set<String> names = new HashSet<>();
        keys(json(arrive), names);
        for (String f : FORBIDDEN) {
            assertFalse(names.contains(f), "arrival response has member " + f);
        }
        assertFalse(arrive.getResponse().getContentAsString().contains("Eliquis"));
    }
}
