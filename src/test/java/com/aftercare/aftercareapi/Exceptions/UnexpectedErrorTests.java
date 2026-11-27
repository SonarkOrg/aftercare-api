package com.aftercare.aftercareapi.Exceptions;

import com.aftercare.aftercareapi.config.UnhandledExceptionFilter;
import com.aftercare.aftercareapi.support.BoomController;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import jakarta.servlet.http.HttpServlet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** PRIV-A-48: unexpected exceptions never reach a log line or a response body with their message. */
@ExtendWith(OutputCaptureExtension.class)
class UnexpectedErrorTests {

    private static final String LINK_CODE = "dev-marie-checkin-code-00000000000000000000";
    private final ObjectMapper om = new ObjectMapper();
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new BoomController()).setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    private static void assertNoLeak(String text) {
        assertFalse(text.contains("ZZ-MARKER"), "marker leaked");
        assertFalse(text.contains("TREM68541212"), "NAM leaked");
        assertFalse(text.contains("zz@example.com"), "e-mail leaked");
    }

    private String refOf(CapturedOutput out) {
        Matcher m = Pattern.compile("Unhandled (\\S+) ref=([0-9a-f]{8}) ").matcher(out.getAll());
        assertTrue(m.find(), "no Unhandled line in: " + out.getAll());
        return m.group(2);
    }

    @Test
    void aThrownExceptionGivesA500WithAReferenceAndNoValues(CapturedOutput out) throws Exception {
        MvcResult r = mvc.perform(get("/boom/plain")).andReturn();
        assertEquals(500, r.getResponse().getStatus());
        assertEquals("no-store", r.getResponse().getHeader("Cache-Control"));
        String body = r.getResponse().getContentAsString();
        JsonNode b = om.readTree(body);
        assertEquals("INTERNAL_ERROR", b.get("error").asText());
        assertEquals("Unexpected error", b.get("message").asText());
        assertTrue(b.get("details").get("reference").asText().matches("[0-9a-f]{8}"));
        assertNoLeak(body);
        assertTrue(out.getAll().contains("java.lang.IllegalStateException"));
        assertEquals(b.get("details").get("reference").asText(), refOf(out));
        assertTrue(out.getAll().contains("at=BoomController.plain:"), out.getAll());
        assertNoLeak(out.getAll());
        assertEquals(1, out.getAll().split("Unhandled ", -1).length - 1, "exactly one line");
    }

    @Test
    void aMarkerOnlyInANestedCauseIsStillNotLogged(CapturedOutput out) throws Exception {
        MvcResult r = mvc.perform(get("/boom/nested")).andReturn();
        assertEquals(500, r.getResponse().getStatus());
        assertNoLeak(r.getResponse().getContentAsString());
        assertNoLeak(out.getAll());
        assertTrue(out.getAll().contains("causes=[java.lang.IllegalArgumentException]"), out.getAll());
        assertTrue(out.getAll().contains("ref="));
    }

    @Test
    void theLogShowsTheRoutePatternNotTheLinkCode(CapturedOutput out) throws Exception {
        mvc.perform(get("/boom/q/" + LINK_CODE)).andExpect(r -> assertEquals(500, r.getResponse().getStatus()));
        assertTrue(out.getAll().contains("/boom/q/{code}"), out.getAll());
        assertFalse(out.getAll().contains(LINK_CODE));
        assertFalse(out.getAll().contains("bad "));
    }

    @Test
    void anUnknownPathIs404AndAWrongMethodIs405WithAllowAndNoErrorLine(CapturedOutput out) throws Exception {
        MvcResult nf = mvc.perform(get("/nowhere")).andReturn();
        assertEquals(404, nf.getResponse().getStatus());
        JsonNode b = om.readTree(nf.getResponse().getContentAsString());
        assertEquals("NOT_FOUND", b.get("error").asText());
        assertEquals("Not found", b.get("message").asText());
        assertTrue(b.get("fieldErrors").isEmpty());

        MvcResult na = mvc.perform(post("/boom/plain")).andReturn();
        assertEquals(405, na.getResponse().getStatus());
        assertNotNull(na.getResponse().getHeader("Allow"));
        assertTrue(na.getResponse().getHeader("Allow").contains("GET"));
        assertEquals("METHOD_NOT_ALLOWED", om.readTree(na.getResponse().getContentAsString()).get("error").asText());
        assertFalse(out.getAll().contains("ERROR"), out.getAll());
        assertFalse(out.getAll().contains("Unhandled"));
    }

    @Test
    void anAccessDeniedExceptionIsNotTurnedInto500() {
        Exception thrown = assertThrows(Exception.class, () -> mvc.perform(get("/boom/denied")));
        Throwable root = thrown;
        while (root.getCause() != null && !(root instanceof AccessDeniedException)) {
            root = root.getCause();
        }
        assertInstanceOf(AccessDeniedException.class, root);
    }

    @Test
    void theFilterAnswers500WithoutTheMarker(CapturedOutput out) throws Exception {
        UnhandledExceptionFilter filter = new UnhandledExceptionFilter(om);
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/public/q/" + LINK_CODE + "/messages");
        MockHttpServletResponse res = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain(new HttpServlet() { }, filter, (rq, rs, c) -> {
            throw new RuntimeException("ZZ-MARKER");
        });
        chain.doFilter(req, res);
        assertEquals(500, res.getStatus());
        assertEquals("no-store", res.getHeader("Cache-Control"));
        JsonNode b = om.readTree(res.getContentAsString());
        assertEquals("INTERNAL_ERROR", b.get("error").asText());
        assertTrue(b.get("details").get("reference").asText().matches("[0-9a-f]{8}"));
        assertNoLeak(res.getContentAsString());
        assertNoLeak(out.getAll());
        assertTrue(out.getAll().contains("java.lang.RuntimeException ref=" + b.get("details").get("reference").asText()));
        assertTrue(out.getAll().contains("/api/public/q/{code}"));
        assertFalse(out.getAll().contains(LINK_CODE));
    }

    @Test
    void theFilterLabelsOtherPathsWithTwoSegmentsOnly(CapturedOutput out) throws Exception {
        UnhandledExceptionFilter filter = new UnhandledExceptionFilter(om);
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/patients/123456/medical");
        MockHttpServletResponse res = new MockHttpServletResponse();
        new MockFilterChain(new HttpServlet() { }, filter, (rq, rs, c) -> {
            throw new RuntimeException("ZZ-MARKER");
        }).doFilter(req, res);
        assertTrue(out.getAll().contains("/api/patients/…"), out.getAll());
        assertFalse(out.getAll().contains("123456"));
    }

    @Test
    void aCommittedResponseIsNotRewritten(CapturedOutput out) throws Exception {
        UnhandledExceptionFilter filter = new UnhandledExceptionFilter(om);
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/patients/1/documents/2");
        MockHttpServletResponse res = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain(new HttpServlet() { }, filter, (rq, rs, c) -> {
            rs.getWriter().write("partial");
            rs.flushBuffer();
            throw new RuntimeException("ZZ-MARKER");
        });
        chain.doFilter(req, res);
        assertEquals("partial", res.getContentAsString());
        assertEquals(200, res.getStatus());
        assertTrue(out.getAll().contains("Unhandled java.lang.RuntimeException"));
        assertNoLeak(out.getAll());
    }

    @Test
    void anErrorPropagatesThroughTheFilter() {
        UnhandledExceptionFilter filter = new UnhandledExceptionFilter(om);
        MockFilterChain chain = new MockFilterChain(new HttpServlet() { }, filter, (rq, rs, c) -> {
            throw new StackOverflowError();
        });
        assertThrows(StackOverflowError.class, () -> chain.doFilter(new MockHttpServletRequest("GET", "/x"), new MockHttpServletResponse()));
    }

    @Test
    void referencesAreEightHexAndDifferent() {
        String a = UnhandledErrors.newReference();
        String b = UnhandledErrors.newReference();
        assertTrue(a.matches("[0-9a-f]{8}") && b.matches("[0-9a-f]{8}"));
        assertNotEquals(a, b);
    }
}
