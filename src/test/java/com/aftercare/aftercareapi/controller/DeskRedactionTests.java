package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.support.DeskTestData;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * No response of the desk endpoints carries a health number, its mask or a member named like one, for every role (asserted
 * on the raw JSON). A patient holding a number is looked up, created and updated through every desk endpoint.
 */
class DeskRedactionTests extends DeskTestData {

    private void assertClean(String where, String raw, String nam) {
        assertFalse(raw.contains(nam), where + " leaked the number");
        assertFalse(raw.contains(nam.substring(4)), where + " leaked the digits");
        assertFalse(raw.contains("healthNumber"), where + " has a healthNumber member");
        assertFalse(raw.contains("Masked"), where + " has a masked member");
        assertFalse(raw.contains("masked"), where + " has a masked member");
        assertFalse(raw.contains("••"), where + " carries a mask");
        assertFalse(raw.contains("health_number"), where + " names a column");
    }

    @Test
    void searchQuickAndCardResponsesNeverCarryTheNumberOrItsMaskForAnyRole() throws Exception {
        LocalDate dob = LocalDate.of(1960, 3, 4);
        String last = "Redact" + letters();
        long holder = newPatientWith("Zzz-Test Holder", last, dob.toString(), "438-555-0142");
        String nam = namFor(dob, false);
        clinicalNumber(holder, nam);
        long infant = newPatientWith("Zzz-Test Baby", "Baby" + letters(), "2026-09-09", null);

        for (AccessRole role : AccessRole.values()) {
            String where = role.name();
            String sub = newStaffSub(role.name());
            MvcResult byNumber = send(staffAs(sub), "POST", "/api/patients/search", "{\"healthNumber\":\"" + nam + "\"}");
            assertEquals(200, byNumber.getResponse().getStatus(), where);
            assertTrue(raw(byNumber).contains("\"id\":" + holder), where);
            assertClean(where + " search by number", raw(byNumber), nam);
            for (String body : List.of("{\"query\":\"" + last + "\"}", "{\"dateOfBirth\":\"" + dob + "\"}", "{\"phoneDigits\":\"0142\"}")) {
                MvcResult r = send(staffAs(sub), "POST", "/api/patients/search", body);
                assertEquals(200, r.getResponse().getStatus(), where + " " + body);
                assertClean(where + " search " + body, raw(r), nam);
            }
            // an unknown number and a candidate lookup
            MvcResult unknown = send(staffAs(sub), "POST", "/api/patients/search",
                    "{\"healthNumber\":\"" + namFor(LocalDate.of(1960, 3, 5), false) + "\"}");
            assertEquals(200, unknown.getResponse().getStatus());
            assertClean(where + " unknown", raw(unknown), nam);

            // quick create with a number held elsewhere (409 with candidates) and the desk card calls
            MvcResult inUse = send(staffAs(sub), "POST", "/api/patients/quick", "{\"firstName\":\"Zzz-Test Q" + letters() + "\",\"lastName\":\"Q" + letters()
                    + "\",\"dateOfBirth\":\"1961-04-05\",\"healthNumber\":\"" + nam + "\"}");
            assertEquals(409, inUse.getResponse().getStatus(), where);
            assertClean(where + " quick 409", raw(inUse), nam);
            MvcResult mismatch = send(staffAs(sub), "PUT", "/api/patients/" + holder + "/health-card",
                    "{\"healthNumber\":\"" + namFor(dob, false) + "\"}");
            assertEquals(409, mismatch.getResponse().getStatus(), where);
            assertClean(where + " card 409", raw(mismatch), nam);
            MvcResult same = send(staffAs(sub), "PUT", "/api/patients/" + holder + "/health-card", "{\"healthNumber\":\"" + nam + "\",\"cardExpiry\":\"2028-04\"}");
            assertEquals(200, same.getResponse().getStatus(), where + raw(same));
            assertClean(where + " card 200", raw(same), nam);
            MvcResult infantCard = send(staffAs(sub), "PUT", "/api/patients/" + infant + "/health-card",
                    "{\"healthNumber\":\"" + nam + "\",\"sharedCardReason\":\"PARENT_CARD_CHILD_UNDER_1\"}");
            assertTrue(infantCard.getResponse().getStatus() == 200 || infantCard.getResponse().getStatus() == 409, where);
            assertClean(where + " infant card", raw(infantCard), nam);
        }
    }

    @Test
    void theArrivalsAndTheClinicalRoleOnlyReadTheMaskThroughMedical() throws Exception {
        LocalDate dob = LocalDate.of(1962, 6, 7);
        long id = newPatientWith("Zzz-Test Medical", "Med" + letters(), dob.toString(), null);
        String nam = namFor(dob, false);
        clinicalNumber(id, nam);
        // a desk patient carries the card state, never the number
        String sub = newStaffSub("RECEPTION");
        MvcResult r = send(staffAs(sub), "PUT", "/api/patients/" + id + "/health-card", "{\"cardExpiry\":\"2030-01\"}");
        assertEquals(200, r.getResponse().getStatus());
        assertClean("card expiry", raw(r), nam);
        // the stored mask keeps only the last two characters
        assertEquals("•••• •••• ••" + nam.substring(10), jdbc.queryForObject("select health_number_masked from patients where id = ?", String.class, id));
        // the clinical read still shows the (new) mask and the new card members
        MvcResult medical = call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/patients/" + id + "/medical"));
        assertEquals("•••• •••• ••" + nam.substring(10), json(medical).get("healthNumberMasked").asText());
        assertEquals("2030-01", json(medical).get("cardExpiry").asText());
        assertEquals("OK", json(medical).get("cardStatus").asText());
        // reception has no clinical read
        assertEquals(403, send(staffAs(sub), "GET", "/api/patients/" + id + "/medical", null).getResponse().getStatus());
    }
}
