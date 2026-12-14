package com.aftercare.aftercareapi.security;

import com.aftercare.aftercareapi.config.security.AccessPolicy;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * PRIV-A-47: pins how the deny-by-default matrix matches paths, independent of the matcher implementation. Spring
 * Security 6.5 deprecates AntPathRequestMatcher (removed in 7) in favour of PathPatternRequestMatcher; the whole
 * authorisation model rests on first-match order and on "*" meaning exactly one path segment, so these cases were
 * written against the Ant matcher first and must stay green after the swap.
 */
class AccessPolicyMatcherSemanticsTests {

    private static MockHttpServletRequest request(HttpMethod method, String path) {
        MockHttpServletRequest r = new MockHttpServletRequest(method.name(), path);
        r.setServletPath(path);
        return r;
    }

    private static Optional<AccessPolicy.Rule> match(HttpMethod method, String path) {
        return AccessPolicy.firstMatch(request(method, path));
    }

    @Test
    void everyRuleMatchesItsOwnConcretePathAndNoEarlierRuleShadowsIt() {
        List<AccessPolicy.Rule> rules = AccessPolicy.RULES;
        for (int i = 0; i < rules.size(); i++) {
            AccessPolicy.Rule rule = rules.get(i);
            String path = rule.pattern().replace("*", "1");
            Optional<AccessPolicy.Rule> found = match(rule.method(), path);
            assertTrue(found.isPresent(), "no rule for " + rule.method() + " " + path);
            assertSame(rule, found.get(), "rule #" + i + " " + rule.method() + " " + rule.pattern()
                    + " is shadowed by " + found.get().pattern());
        }
    }

    @Test
    void starIsExactlyOneSegment() {
        for (AccessPolicy.Rule rule : AccessPolicy.RULES) {
            if (!rule.pattern().contains("*")) {
                continue;
            }
            String deeper = rule.pattern().replace("*", "1/extra");
            Optional<AccessPolicy.Rule> found = match(rule.method(), deeper);
            assertTrue(found.isEmpty() || found.get() != rule,
                    rule.pattern() + " must not match the deeper path " + deeper);
        }
    }

    /**
     * Defence in depth: AntPathMatcher drops empty segments, so GET /api/patients//medical (an empty id) collapses to
     * /api/patients/medical and is authorised by the PATIENT_READ rule "/api/patients/*" instead of falling through
     * to deny. The firewall rejects "//" before this point, but the table must not rely on that. A path-pattern
     * matcher does not collapse segments. Red on AntPathRequestMatcher, green on PathPatternRequestMatcher.
     */
    @Test
    void anEmptySegmentNeverCollapsesOntoAnotherRule() {
        for (AccessPolicy.Rule rule : AccessPolicy.RULES) {
            int star = rule.pattern().indexOf("/*");
            if (star < 0) {
                continue;
            }
            String empty = rule.pattern().replaceFirst("/\\*", "/").replace("*", "1");
            Optional<AccessPolicy.Rule> found = match(rule.method(), empty);
            assertTrue(found.isEmpty() || found.get() == rule,
                    rule.method() + " " + empty + " (from " + rule.pattern() + ") collapsed onto "
                            + found.map(AccessPolicy.Rule::pattern).orElse("-"));
        }
    }

    @Test
    void methodIsPartOfTheMatch() {
        assertTrue(match(HttpMethod.GET, "/api/staff").isPresent());
        assertTrue(match(HttpMethod.POST, "/api/staff").isPresent());
        assertNotSame(match(HttpMethod.GET, "/api/staff").get(), match(HttpMethod.POST, "/api/staff").get());
        assertTrue(match(HttpMethod.PATCH, "/api/staff").isEmpty(), "PATCH /api/staff is not in the table");
        assertTrue(match(HttpMethod.DELETE, "/api/staff").isEmpty());
    }

    @Test
    void matchingIsCaseSensitive() {
        assertTrue(match(HttpMethod.GET, "/api/staff").isPresent());
        assertTrue(match(HttpMethod.GET, "/API/staff").isEmpty());
        assertTrue(match(HttpMethod.GET, "/api/Staff").isEmpty());
    }

    @Test
    void unknownApiPathsAreNotInTheTable() {
        assertTrue(match(HttpMethod.GET, "/api/does-not-exist").isEmpty());
        assertTrue(match(HttpMethod.GET, "/api").isEmpty());
        assertTrue(match(HttpMethod.GET, "/api/staff/1/unknown/deeper").isEmpty());
    }

    @Test
    void doubleSlashAndDotSegmentsNeverReachADifferentRuleThanTheCleanPath() {
        // The firewall and the servlet container normalise or reject these before the filter chain. Ant ignores empty
        // segments (so // matches the clean rule); a path-pattern matcher refuses them. Both are safe: the answer is
        // "no rule" (deny) or the SAME rule as the clean path, never another one.
        AccessPolicy.Rule clean = match(HttpMethod.GET, "/api/staff").orElseThrow();
        for (String odd : List.of("/api//staff", "/api/./staff", "/api/staff/../staff")) {
            Optional<AccessPolicy.Rule> found = match(HttpMethod.GET, odd);
            assertTrue(found.isEmpty() || found.get() == clean, odd);
        }
    }

    @Test
    void anEncodedSegmentIsMatchedByItsDecodedPath() {
        // A-02 lesson: the policy must see the path the controller sees. Container and MVC decode "%73" to "s", so the
        // encoded spelling of a known path reaches the same rule, and an encoded unknown path stays unknown.
        MockHttpServletRequest known = new MockHttpServletRequest("GET", "/api/%73taff");
        known.setServletPath("/api/staff");
        Optional<AccessPolicy.Rule> clean = match(HttpMethod.GET, "/api/staff");
        assertSame(clean.orElseThrow(), AccessPolicy.firstMatch(known).orElseThrow());
        MockHttpServletRequest unknown = new MockHttpServletRequest("GET", "/api/%73taffx");
        unknown.setServletPath("/api/staffx");
        assertTrue(AccessPolicy.firstMatch(unknown).isEmpty());
    }

    @Test
    void trailingSlashBehaviourIsPinned() {
        // Spring MVC (6+) does not match a trailing slash, so the controller answers 404 for /api/staff/. The policy
        // must never be MORE permissive than the single-segment rule for the clean path; record what it does today.
        Optional<AccessPolicy.Rule> clean = match(HttpMethod.GET, "/api/staff");
        Optional<AccessPolicy.Rule> slash = match(HttpMethod.GET, "/api/staff/");
        assertTrue(slash.isEmpty() || slash.get() == clean.get());
    }
}
