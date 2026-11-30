package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.support.DeskTestData;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import com.aftercare.aftercareapi.Services.NameKeys;
import com.aftercare.aftercareapi.Services.PatientService;
import org.hibernate.SessionFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** PRIV-A-03: GET /api/patients is paged, searchable by name and carries no contact values. Fake data only (« Zzz-Test »). */
class PatientListPagingTests extends DeskTestData {

    @Autowired
    SessionFactory sessionFactory;
    @Autowired
    PatientService patientService;

    private static String prefix;
    private static final int BULK = 120;

    /** Letters only for an index (a NAM-shaped name part would be refused). */
    private static String letters(int n) {
        StringBuilder sb = new StringBuilder();
        do {
            sb.append((char) ('a' + n % 26));
            n /= 26;
        } while (n > 0);
        return sb.toString();
    }

    /** 120 patients sharing a unique last-name prefix, created once per class run. */
    private String bulk() throws Exception {
        if (prefix == null) {
            String p = "Zzzlist" + uniqueNam().substring(1, 4).toLowerCase();
            for (int i = 0; i < BULK; i++) {
                newPatientWith("Zzz-Test-" + letters(i), p + letters(i), "1980-02-" + String.format("%02d", 1 + i % 27), null);
            }
            prefix = p;
        }
        return prefix;
    }

    private MvcResult list(AccessRole role, String query) throws Exception {
        return as(asRole(role), get("/api/patients" + query));
    }

    /** A search with the term passed as a request parameter (no URL-template re-encoding). */
    private MvcResult search(AccessRole role, String q) throws Exception {
        return as(asRole(role), get("/api/patients").param("q", q));
    }

    @Test
    void theListIsAPageWithPagingParameters() throws Exception {
        MvcResult r = list(AccessRole.NURSE, "?size=10");
        assertEquals(200, r.getResponse().getStatus(), raw(r));
        JsonNode body = json(r);
        assertTrue(body.isObject(), raw(r));
        assertTrue(body.get("items").size() <= 10);
        assertEquals(0, body.get("page").asInt());
        assertEquals(10, body.get("size").asInt());
        assertEquals(400, list(AccessRole.NURSE, "?size=101").getResponse().getStatus());
        assertTrue(json(list(AccessRole.NURSE, "?size=101")).get("fieldErrors").has("size"));
        assertTrue(json(list(AccessRole.NURSE, "?page=-1")).get("fieldErrors").has("page"));
    }

    @Test
    void rowsCarryNoContactValuesForAnyRole() throws Exception {
        String first = "Zzz-Test-" + letters();
        String email = "zzz-" + uniqueSuffix() + "@example.com";
        String phone = "438-555-0" + (100 + (int) (Math.random() * 899));
        String last = "Zzzrow" + letters();
        MvcResult reg = call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/patients/register?confirmNew=true")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(om.writeValueAsString(java.util.Map.of("firstName", first, "lastName", last, "email", email,
                        "phone", phone, "dateOfBirth", "1971-03-09"))));
        assertEquals(201, reg.getResponse().getStatus(), raw(reg));
        long id = json(reg).get("id").asLong();
        long bare = newPatientWith("Zzz-Test-" + letters(), "Zzzbare" + letters(), null, null);
        for (AccessRole role : AccessRole.values()) {
            boolean seen = false;
            // every page of the directory, so the new rows are found wherever they sort
            for (int page = 0; page < 50; page++) {
                MvcResult r = list(role, "?size=100&page=" + page);
                assertEquals(200, r.getResponse().getStatus(), role + " " + raw(r));
                String body = raw(r);
                assertFalse(body.contains(email), role + " leaks an e-mail");
                assertFalse(body.contains(phone), role + " leaks a phone");
                assertFalse(body.contains("\"email\""), role + " has an email key");
                assertFalse(body.contains("\"phone\""), role + " has a phone key");
                assertFalse(body.contains("\"gender\""), role + " has a gender key");
                assertFalse(body.contains("\"address\""), role + " has an address key");
                JsonNode items = json(r).get("items");
                for (JsonNode row : items) {
                    if (row.get("id").asLong() == id) {
                        seen = true;
                        assertTrue(row.get("hasEmail").asBoolean());
                        assertTrue(row.get("hasPhone").asBoolean());
                        assertEquals("1971-03-09", row.get("dateOfBirth").asText());
                        assertEquals(first, row.get("firstName").asText());
                    }
                    if (row.get("id").asLong() == bare) {
                        assertFalse(row.get("hasEmail").asBoolean());
                        assertFalse(row.get("hasPhone").asBoolean());
                    }
                }
                if (!json(r).get("hasMore").asBoolean()) break;
            }
            assertTrue(seen, role + " never saw the new row");
        }
    }

    @Test
    void searchPagesByLastNamePrefix() throws Exception {
        String p = bulk();
        JsonNode first = json(list(AccessRole.RECEPTION, "?q=" + p));
        assertEquals(50, first.get("items").size());
        assertTrue(first.get("hasMore").asBoolean());
        JsonNode third = json(list(AccessRole.RECEPTION, "?q=" + p + "&page=2"));
        assertEquals(20, third.get("items").size());
        assertFalse(third.get("hasMore").asBoolean());
        assertEquals(2, third.get("page").asInt());
        // ordered by last name key
        String prev = "";
        for (JsonNode row : first.get("items")) {
            String last = row.get("lastName").asText().toUpperCase();
            assertTrue(last.compareTo(prev) >= 0, last + " after " + prev);
            prev = last;
        }
    }

    @Test
    void searchValidatesTheTerm() throws Exception {
        MvcResult one = list(AccessRole.NURSE, "?q=a");
        assertEquals(400, one.getResponse().getStatus());
        assertTrue(json(one).get("fieldErrors").has("q"));
        for (String nam : new String[]{"TREM68541212", "TREM 68 54 12 12", "trem.6854.1212"}) {
            MvcResult r = search(AccessRole.NURSE, nam);
            assertEquals(400, r.getResponse().getStatus(), nam);
            assertEquals("looks like a health number", json(r).get("fieldErrors").get("q").asText(), nam);
        }
        assertEquals(0, json(list(AccessRole.NURSE, "?q=zzzznomatchzzzz")).get("items").size());
    }

    @Test
    void searchFoldsCaseAccentsAndHyphens() throws Exception {
        String last = "Zzzgag" + letters();
        long id = newPatientWith("Zzz-Test-" + letters(), last + "-\u00c9mond", null, null);
        for (String q : new String[]{last.toUpperCase() + " emond", last.toLowerCase() + "-\u00e9mond", "\u00c9MOND " + last}) {
            JsonNode items = json(search(AccessRole.NURSE, q)).get("items");
            assertEquals(1, items.size(), q);
            assertEquals(id, items.get(0).get("id").asLong());
        }
    }

    @Test
    void idsFetchesExactlyThoseRowsInIdOrder() throws Exception {
        long a = newPatientWith("Zzz-Test-" + letters(), "Zzzids" + letters(), null, null);
        long b = newPatientWith("Zzz-Test-" + letters(), "Zzzids" + letters(), null, null);
        long c = newPatientWith("Zzz-Test-" + letters(), "Zzzids" + letters(), null, null);
        MvcResult r = list(AccessRole.RECEPTION, "?ids=" + c + "," + a + "," + b + ",999999999");
        assertEquals(200, r.getResponse().getStatus(), raw(r));
        JsonNode body = json(r);
        assertEquals(3, body.get("items").size());
        assertEquals(a, body.get("items").get(0).get("id").asLong());
        assertEquals(b, body.get("items").get(1).get("id").asLong());
        assertEquals(c, body.get("items").get(2).get("id").asLong());
        assertFalse(body.get("hasMore").asBoolean());
    }

    @Test
    void idsAreValidated() throws Exception {
        StringBuilder many = new StringBuilder();
        for (int i = 1; i <= 101; i++) many.append(i).append(i < 101 ? "," : "");
        MvcResult tooMany = list(AccessRole.NURSE, "?ids=" + many);
        assertEquals(400, tooMany.getResponse().getStatus());
        assertTrue(json(tooMany).get("fieldErrors").has("ids"));
        MvcResult both = list(AccessRole.NURSE, "?ids=1&q=abc");
        assertEquals(400, both.getResponse().getStatus());
        assertTrue(json(both).get("fieldErrors").has("ids"));
        for (String bad : new String[]{"abc", "1,,2", "1,x", "-3", "99999999999999999999"}) {
            MvcResult r = list(AccessRole.NURSE, "?ids=" + bad);
            assertEquals(400, r.getResponse().getStatus(), bad);
            assertTrue(json(r).get("fieldErrors").has("ids"), bad);
        }
    }

    @Test
    void activeFollowUpFilterReturnsOnlyPatientsWithAnActiveFollowUp() throws Exception {
        long with = newPatientWith("Zzz-Test-" + letters(), "Zzzfu" + letters(), null, null);
        long without = newPatientWith("Zzz-Test-" + letters(), "Zzzfu" + letters(), null, null);
        newFollowUp(with, "VISCERAL_SURGERY", "2026-10-13", null);
        boolean seenWith = false;
        for (int page = 0; page < 60; page++) {
            MvcResult r = list(AccessRole.NURSE, "?activeFollowUp=true&size=100&page=" + page);
            assertEquals(200, r.getResponse().getStatus(), raw(r));
            for (JsonNode row : json(r).get("items")) {
                assertFalse(row.get("activeFollowUp").isNull(), "every row of the filter has its follow-up");
                assertNotEquals(without, row.get("id").asLong());
                seenWith |= row.get("id").asLong() == with;
            }
            if (!json(r).get("hasMore").asBoolean()) break;
        }
        assertTrue(seenWith);
        assertEquals(403, list(AccessRole.RECEPTION, "?activeFollowUp=true").getResponse().getStatus());
        for (String combo : new String[]{"&q=abc", "&ids=1"}) {
            MvcResult r = list(AccessRole.NURSE, "?activeFollowUp=true" + combo);
            assertEquals(400, r.getResponse().getStatus(), combo);
            assertTrue(json(r).get("fieldErrors").has("activeFollowUp"), combo);
        }
        // false (or absent) is the plain directory
        assertEquals(200, list(AccessRole.RECEPTION, "?activeFollowUp=false").getResponse().getStatus());
    }

    @Test
    void idsIgnoresPageSizeAndEchoesTheNumberOfIdsAsked() throws Exception {
        long a = newPatientWith("Zzz-Test-" + letters(), "Zzzids" + letters(), null, null);
        long b = newPatientWith("Zzz-Test-" + letters(), "Zzzids" + letters(), null, null);
        long c = newPatientWith("Zzz-Test-" + letters(), "Zzzids" + letters(), null, null);
        JsonNode body = json(list(AccessRole.RECEPTION, "?size=1&ids=" + a + "," + b + "," + c));
        assertEquals(3, body.get("items").size());
        assertEquals(3, body.get("size").asInt(), "size echoes the ids asked, never less than the rows returned");
        assertEquals(0, body.get("page").asInt());
    }

    @Test
    void activeFollowUpSecondPageHoldsTheNextPatientWithoutDuplicates() throws Exception {
        long one = newPatientWith("Zzz-Test-" + letters(), "Zzzfp" + letters(), null, null);
        long two = newPatientWith("Zzz-Test-" + letters(), "Zzzfp" + letters(), null, null);
        newFollowUp(one, "VISCERAL_SURGERY", "2026-10-13", null);
        newFollowUp(two, "VISCERAL_SURGERY", "2026-10-13", null);
        JsonNode p0 = json(list(AccessRole.NURSE, "?activeFollowUp=true&size=1&page=0"));
        JsonNode p1 = json(list(AccessRole.NURSE, "?activeFollowUp=true&size=1&page=1"));
        JsonNode both = json(list(AccessRole.NURSE, "?activeFollowUp=true&size=2&page=0"));
        assertEquals(1, p0.get("items").size());
        assertEquals(1, p1.get("items").size());
        assertTrue(p0.get("hasMore").asBoolean());
        assertEquals(both.get("items").get(0).get("id").asLong(), p0.get("items").get(0).get("id").asLong());
        assertEquals(both.get("items").get(1).get("id").asLong(), p1.get("items").get(0).get("id").asLong());
        assertNotEquals(p0.get("items").get(0).get("id").asLong(), p1.get("items").get(0).get("id").asLong());
    }

    @Test
    void aPageRunsAConstantNumberOfStatements() throws Exception {
        String p = bulk();
        long first = json(list(AccessRole.NURSE, "?q=" + p + "&size=1")).get("items").get(0).get("id").asLong();
        if (json(list(AccessRole.NURSE, "?ids=" + first)).get("items").get(0).get("activeFollowUp").isNull()) {
            newFollowUp(first, "VISCERAL_SURGERY", "2026-10-13", null);
        }
        var tokens = NameKeys.queryTokens(p);
        var stats = sessionFactory.getStatistics();
        stats.setStatisticsEnabled(true);
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("test|stats", "x", "PERM_CLINICAL_READ"));
        try {
            stats.clear();
            var small = patientService.listRows(tokens, 0, 10);
            long forTen = stats.getPrepareStatementCount();
            stats.clear();
            var big = patientService.listRows(tokens, 0, 100);
            long forHundred = stats.getPrepareStatementCount();
            assertEquals(10, small.items().size());
            assertEquals(100, big.items().size());
            assertFalse(big.items().get(0).activeFollowUp() == null, "the follow-up query ran for the page ids");
            assertTrue(forHundred <= 8, "a page must not issue one statement per row, got " + forHundred);
            assertEquals(forTen, forHundred, "10 rows and 100 rows cost the same");
        } finally {
            SecurityContextHolder.clearContext();
            stats.setStatisticsEnabled(false);
        }
    }
}
