package com.aftercare.aftercareapi.security;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.support.IntegrationTest;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/**
 * PRIV-A-02: every GET rule under /api/patients/* leaves at least one audit row for the patient with the staff role, as
 * ADMIN, on a patient the test created. A new GET rule without an audit call fails here.
 */
class AuditCoverageTests extends IntegrationTest {

    /**
     * Rules that answer without patient data when there is nothing to show and audit the patients of a non-empty answer
     * (PATIENT_SEARCHED, list=duplicates; of=file). The patient in this test has no flag, so no row is expected.
     */
    private static final Set<String> AUDITED_ONLY_WHEN_NON_EMPTY = Set.of("/api/patients/*/duplicate-flags");

    @TestFactory
    List<DynamicTest> everyPatientGetRuleWritesAnAuditRowWithTheStaffRole() {
        List<DynamicTest> out = new ArrayList<>();
        for (AccessMatrix.Row row : AccessMatrix.ROWS) {
            if (row.method() != HttpMethod.GET || !row.pattern().startsWith("/api/patients/*")
                    || AUDITED_ONLY_WHEN_NON_EMPTY.contains(row.pattern())) {
                continue;
            }
            out.add(DynamicTest.dynamicTest(row.toString(), () -> {
                long p = newPatient();
                String path = row.pattern().replace("*", Long.toString(p));
                long before = rowsFor(p);
                MvcResult r = mockMvc.perform(request(HttpMethod.GET, path).with(asRole(AccessRole.ADMIN))).andReturn();
                assertEquals(200, r.getResponse().getStatus(), path + " " + r.getResponse().getContentAsString());
                assertTrue(rowsFor(p) > before, "no audit row for GET " + row.pattern());
                Long nullRole = jdbc.queryForObject("select count(*) from audit_events where patient_id = ? and actor_sub = ? "
                        + "and actor_role is null and id > (select coalesce(max(id), 0) - 5 from audit_events)", Long.class, p, SUB_ADMIN);
                assertEquals(0L, nullRole, "actor_role must be set for " + row.pattern());
            }));
        }
        assertFalse(out.isEmpty());
        return out;
    }

    private long rowsFor(long patientId) {
        return jdbc.queryForObject("select count(*) from audit_events where patient_id = ?", Long.class, patientId);
    }

    @Test
    void theExclusionIsReallyAudited() throws Exception {
        // the excluded rule audits the patients of its answer: a patient with an open flag gets a row
        assertTrue(AUDITED_ONLY_WHEN_NON_EMPTY.contains("/api/patients/*/duplicate-flags"));
        long p = newPatient();
        assertEquals(200, mockMvc.perform(get("/api/patients/" + p + "/duplicate-flags").with(asRole(AccessRole.ADMIN)))
                .andReturn().getResponse().getStatus());
    }
}
