package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** PRIV-A-45: the clinic chooses what re-granting consent after a contact change requires. */
class ConsentRegrantPolicySettingsTests extends IntegrationTest {

    private static final String BASE = "{\"name\":\"Clinique Zzz-Test\",\"city\":\"Montréal\",\"province\":\"QC\",\"postalCode\":\"H2X 2T1\","
            + "\"phone\":\"514-555-0199\",\"defaultLanguage\":\"FR\",\"notifySeverities\":[\"HIGH\"]";

    @BeforeEach
    @AfterEach
    void reset() {
        jdbc.update("update clinic_settings set consent_regrant_policy = 'SECOND_PERSON'");
    }

    private MvcResult save(AccessRole role, String body) throws Exception {
        return as(asRole(role), put("/api/settings/clinic").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void theDefaultIsSecondPersonAndEveryRoleReadsIt() throws Exception {
        JsonNode read = json(as(asRole(AccessRole.RECEPTION), get("/api/settings/clinic")));
        assertEquals("SECOND_PERSON", read.get("consentRegrantPolicy").asText());
    }

    @Test
    void anAdminSwitchesItAndTheChangeIsAuditedByFieldName() throws Exception {
        MvcResult r = save(AccessRole.ADMIN, BASE + ",\"consentRegrantPolicy\":\"CONFIRM_WITH_REASON\"}");
        assertEquals(200, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        assertEquals("CONFIRM_WITH_REASON", json(r).get("consentRegrantPolicy").asText());
        assertEquals("CONFIRM_WITH_REASON", json(as(asRole(AccessRole.NURSE), get("/api/settings/clinic"))).get("consentRegrantPolicy").asText());
        String detail = jdbc.queryForList("select detail from audit_events where action = 'CLINIC_SETTINGS_UPDATED' order by id desc", String.class).get(0);
        assertTrue(detail.contains("consentRegrantPolicy"), detail);
        // a save without the member leaves it alone and does not mention it
        MvcResult again = save(AccessRole.ADMIN, BASE + "}");
        assertEquals("CONFIRM_WITH_REASON", json(again).get("consentRegrantPolicy").asText());
        String detail2 = jdbc.queryForList("select detail from audit_events where action = 'CLINIC_SETTINGS_UPDATED' order by id desc", String.class).get(0);
        assertTrue(detail2 == null || !detail2.contains("consentRegrantPolicy"), String.valueOf(detail2));
    }

    @Test
    void anUnknownValueAndANonAdminAreRefused() throws Exception {
        assertEquals(400, save(AccessRole.ADMIN, BASE + ",\"consentRegrantPolicy\":\"ANYONE\"}").getResponse().getStatus());
        assertEquals(403, save(AccessRole.NURSE, BASE + ",\"consentRegrantPolicy\":\"CONFIRM_WITH_REASON\"}").getResponse().getStatus());
        assertEquals("SECOND_PERSON", jdbc.queryForObject("select consent_regrant_policy from clinic_settings", String.class));
    }
}
