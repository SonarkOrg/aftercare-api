package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** PRIV-A-05 acceptance 4: 0 disables the reveal limit. */
@TestPropertySource(properties = "aftercare.staff-limits.reveals-per-hour=0")
class StaffLimitRevealDisabledTests extends IntegrationTest {

    @Test
    void hundredRevealsAllSucceed() throws Exception {
        long p = newPatient();
        as(staffAs(SUB_ADMIN), put("/api/patients/" + p + "/health-number").contentType(MediaType.APPLICATION_JSON)
                .content("{\"healthNumber\":\"" + uniqueNam() + "\"}"));
        String sub = "test|zzz-reveal-off-" + uniq();
        ensureStaff(sub, "Zzz-Test Reveal Off", "NURSE", true);
        for (int i = 0; i < 100; i++) {
            assertEquals(200, as(staffAs(sub), post("/api/patients/" + p + "/health-number/reveal")
                    .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Zzz-Test billing check\"}")).getResponse().getStatus(), "reveal " + i);
        }
    }
}
