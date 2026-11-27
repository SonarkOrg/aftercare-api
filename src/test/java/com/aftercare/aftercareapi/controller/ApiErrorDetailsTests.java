package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Exceptions.ApiError;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Exceptions.GlobalExceptionHandler;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** The optional {@code details} member: absent (byte-for-byte unchanged bodies) unless an exception carries it. */
class ApiErrorDetailsTests {

    private final ObjectMapper om = new ObjectMapper();
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    private JsonNode body(ResponseEntity<ApiError> r) throws Exception {
        return om.readTree(om.writeValueAsString(r.getBody()));
    }

    @Test
    void anExistingBodyHasNoDetailsMember() throws Exception {
        JsonNode b = body(handler.handleApiException(ApiException.invalidState("Appointment is closed")));
        assertEquals(List.of("status", "error", "message", "fieldErrors"), names(b));
        assertEquals(409, b.get("status").asInt());
        assertEquals("INVALID_STATE", b.get("error").asText());
        assertTrue(b.get("fieldErrors").isObject() && b.get("fieldErrors").isEmpty());
        JsonNode v = body(handler.handleApiException(ApiException.validation("cardExpiry", "must be YYYY-MM")));
        assertEquals(List.of("status", "error", "message", "fieldErrors"), names(v));
        assertEquals("must be YYYY-MM", v.get("fieldErrors").get("cardExpiry").asText());
    }

    @Test
    void theFourArgumentConstructorStillWorks() throws Exception {
        ApiError e = new ApiError(403, "FORBIDDEN", "nope", Map.of());
        assertNull(e.details());
        assertEquals(List.of("status", "error", "message", "fieldErrors"), names(om.readTree(om.writeValueAsString(e))));
    }

    @Test
    void conflictWithDetailsCarriesThem() throws Exception {
        ApiException ex = ApiException.conflict("POSSIBLE_DUPLICATE", "A similar file exists",
                Map.of("candidates", List.of(Map.of("matchedBy", "NAME")), "retryAfterSeconds", 30));
        ResponseEntity<ApiError> r = handler.handleApiException(ex);
        assertEquals(409, r.getStatusCode().value());
        JsonNode b = body(r);
        assertEquals("POSSIBLE_DUPLICATE", b.get("error").asText());
        assertEquals("NAME", b.get("details").get("candidates").get(0).get("matchedBy").asText());
        assertEquals(30, b.get("details").get("retryAfterSeconds").asInt());
        assertTrue(b.get("fieldErrors").isEmpty());
        assertEquals(Map.of("candidates", List.of(Map.of("matchedBy", "NAME")), "retryAfterSeconds", 30), ex.getDetails());
    }

    private static List<String> names(JsonNode n) {
        var out = new java.util.ArrayList<String>();
        n.fieldNames().forEachRemaining(out::add);
        return out;
    }
}
