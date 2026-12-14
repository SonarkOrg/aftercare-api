package com.aftercare.aftercareapi.security;

import com.aftercare.aftercareapi.config.security.AccessPolicy;
import com.aftercare.aftercareapi.config.security.RestrictionMap;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * PRIV-A-07 acceptance 9: every rule on a patient-scoped path is either mapped to a section of the file or explicitly exempt.
 * A new route on such a path fails this test until someone decides which section it touches.
 */
class RestrictionMappingTests {

    /** /api/patients/{id}..., and the routes that name an appointment, document, note, alert or follow-up by id. */
    private static final Pattern PATIENT_SCOPED = Pattern.compile("^/api/(patients|appointments|notes|documents|alerts|follow-ups)/\\*(/.*)?$");

    @Test
    void everyPatientScopedRuleHasASectionOrIsExempt() {
        List<String> unmapped = new ArrayList<>();
        for (AccessPolicy.Rule rule : AccessPolicy.RULES) {
            if (!PATIENT_SCOPED.matcher(rule.pattern()).matches()) {
                continue;
            }
            if (RestrictionMap.isExempt(rule)) {
                continue;
            }
            if (RestrictionMap.lookup(rule).isEmpty()) {
                unmapped.add(rule.method() + " " + rule.pattern());
            }
        }
        assertEquals(List.of(), unmapped, "rules on a patient-scoped path without a restriction section");
    }

    @Test
    void everyMapEntryIsAPolicyRuleAndNothingIsBothMappedAndExempt() {
        Set<String> rules = new HashSet<>();
        for (AccessPolicy.Rule rule : AccessPolicy.RULES) {
            rules.add(rule.method() + " " + rule.pattern());
            if (RestrictionMap.lookup(rule).isPresent()) {
                assertFalse(RestrictionMap.isExempt(rule), "mapped and exempt: " + rule);
            }
        }
        for (String key : RestrictionMap.keys()) {
            assertTrue(rules.contains(key), "map entry without a policy rule: " + key);
        }
        for (String key : RestrictionMap.EXEMPT) {
            assertTrue(rules.contains(key), "exempt entry without a policy rule: " + key);
        }
    }

    @Test
    void theOnlyExemptionsAreTheAccessLogAndTheRestrictionRoutes() {
        Set<String> exempt = new HashSet<>();
        for (AccessPolicy.Rule rule : AccessPolicy.RULES) {
            if (PATIENT_SCOPED.matcher(rule.pattern()).matches() && RestrictionMap.isExempt(rule)) {
                exempt.add(rule.method() + " " + rule.pattern());
            }
        }
        assertEquals(Set.of("GET /api/patients/*/restrictions", "POST /api/patients/*/restrictions", "POST /api/patients/*/restrictions/*/revoke",
                "POST /api/patients/*/restriction-override", "GET /api/patients/*/audit"), exempt);
    }
}
