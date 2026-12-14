package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Services.ActivityService;
import com.aftercare.aftercareapi.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** PRIV-A-02: the follow-up, its link issue and their audit rows commit together or not at all. */
class AuditAtomicTests extends IntegrationTest {

    @MockitoBean
    ActivityService activity;

    @Test
    void aFailureAfterTheInsertLeavesNeitherTheFollowUpNorTheAuditRows() throws Exception {
        long p = newPatient();
        doThrow(new IllegalStateException("forced failure")).when(activity)
                .record(any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
        String body = "{\"specialty\":\"VISCERAL_SURGERY\",\"dischargeDate\":\"2026-10-13\"}";
        MvcResult r = call(post("/api/patients/" + p + "/follow-ups").contentType(MediaType.APPLICATION_JSON).content(body));
        assertEquals(500, r.getResponse().getStatus());
        assertEquals(0L, jdbc.queryForObject("select count(*) from follow_ups where patient_id = ?", Long.class, p));
        assertEquals(0, auditCount(p, "FOLLOW_UP_CREATED"));
        assertEquals(0, auditCount(p, "ACCESS_LINK_ISSUED"));
    }
}
