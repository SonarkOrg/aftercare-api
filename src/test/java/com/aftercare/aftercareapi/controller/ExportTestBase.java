package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** PRIV-A-11 helpers: a patient with one row of every exported kind (and soft-deleted rows that must NOT be exported). Fake data only. */
abstract class ExportTestBase extends IntegrationTest {

    /** Everything a test needs to know about the seeded file. */
    record Seed(long patient, String firstName, String lastName, String nam, String linkCode, String authorName, String deletedNote,
                String deletedAllergy, String deletedDocTitle, String liveNote, long documentId) {
    }

    protected static String letters() {
        return uniqueSuffix().replaceAll("[0-9]", "q");
    }

    protected MvcResult export(RequestPostProcessor who, long patient, String body) throws Exception {
        return as(who, post("/api/patients/" + patient + "/export").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    protected static String body(String format, String destination, boolean documents, boolean nam) {
        return "{\"format\":\"" + format + "\",\"destination\":\"" + destination + "\",\"includeDocuments\":" + documents
                + ",\"includeHealthNumber\":" + nam + "}";
    }

    protected static String raw(MvcResult r) throws Exception {
        return r.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    }

    private long id(JsonNode n) {
        return n.get("id").asLong();
    }

    /** Row count of every table, to prove an export writes nothing but its audit rows. Job locks are excluded (a lease may tick). */
    protected Map<String, Long> tableCounts() {
        Map<String, Long> out = new TreeMap<>();
        for (String t : jdbc.queryForList("select table_name from information_schema.tables where table_schema = 'PUBLIC' "
                + "and table_type = 'BASE TABLE' and table_name not in ('job_locks', 'flyway_schema_history')", String.class)) {
            out.put(t, jdbc.queryForObject("select count(*) from \"" + t + "\"", Long.class));
        }
        return out;
    }

    /** One of every kind, plus a soft-deleted note, allergy and document that the export must leave out. */
    protected Seed seed() throws Exception {
        String last = "Zzz-Export-" + letters();
        String first = "Zzz-Test-" + letters();
        long p = newPatientMinimal(first, last);
        String nam = uniqueNam();
        assertEquals(200, call(put("/api/patients/" + p + "/health-number").contentType(MediaType.APPLICATION_JSON)
                .content("{\"healthNumber\":\"" + nam + "\"}")).getResponse().getStatus());

        JsonNode fu = newFollowUp(p, "VISCERAL_SURGERY", "2026-10-13", 7);
        String code = fu.get("accessCode").asText();
        mockMvc.perform(post("/api/public/q/" + code).contentType(MediaType.APPLICATION_JSON).content(checkInBody(8, 38.4, true)))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isCreated());

        JsonNode a = newAppointment(p, "SURGERY", "ORTHOPEDIC_SURGERY", "2026-10-16T08:00:00");
        mockMvc.perform(post("/api/public/q/" + a.get("accessCode").asText()).contentType(MediaType.APPLICATION_JSON)
                .content(intakeBody(SURGERY_URL, true, true, true)))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isCreated());

        String live = "Zzz note vivante « œdème » " + letters();
        String dead = "Zzz note supprimee " + letters();
        call(post("/api/patients/" + p + "/notes").contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"" + live + "\"}"));
        long deadNote = id(json(call(post("/api/patients/" + p + "/notes").contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"" + dead + "\"}"))));
        assertEquals(200, call(post("/api/notes/" + deadNote + "/delete").contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"entered in error\"}")).getResponse().getStatus());

        String deadAllergy = "Zzz-Supprimee-" + letters();
        assertEquals(201, call(post("/api/patients/" + p + "/allergies").contentType(MediaType.APPLICATION_JSON)
                .content("{\"substance\":\"Zzz-Test pénicilline\",\"severity\":\"SEVERE\",\"reaction\":\"Urticaire\"}")).getResponse().getStatus());
        long da = id(json(call(post("/api/patients/" + p + "/allergies").contentType(MediaType.APPLICATION_JSON)
                .content("{\"substance\":\"" + deadAllergy + "\",\"severity\":\"MILD\",\"reaction\":null}"))));
        assertEquals(204, call(delete("/api/patients/" + p + "/allergies/" + da)).getResponse().getStatus());
        assertEquals(201, call(post("/api/patients/" + p + "/medications").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Zzz-Test acétaminophène\",\"dose\":\"500 mg\",\"frequency\":\"aux 6 h\",\"startDate\":null}")).getResponse().getStatus());
        assertEquals(201, call(post("/api/patients/" + p + "/procedures").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Zzz-Test cholécystectomie\",\"performedOn\":\"2026-10-01\",\"surgeonStaffId\":null,\"surgeonName\":null}")).getResponse().getStatus());
        assertEquals(201, call(post("/api/patients/" + p + "/diagnoses").contentType(MediaType.APPLICATION_JSON)
                .content("{\"description\":\"Zzz-Test lithiase\",\"icd10Code\":\"K80.2\",\"diagnosedOn\":null}")).getResponse().getStatus());

        long doc = id(json(call(multipart("/api/patients/" + p + "/documents", pdfFile("zzz-name.pdf"), "OTHER", "zzz-doc-vivant"))));
        String deadDoc = "zzz-doc-supprime-" + letters();
        long dd = id(json(call(multipart("/api/patients/" + p + "/documents", pdfFile("zzz-dead.pdf"), "OTHER", deadDoc))));
        assertEquals(204, call(post("/api/documents/" + dd + "/delete").contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"entered in error\"}")).getResponse().getStatus());

        assertEquals(201, call(post("/api/patients/" + p + "/emergency-contacts").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Zzz-Test Luc\",\"relationship\":\"Spouse\",\"phone\":\"514-555-0144\",\"preferredLanguage\":\"FR\"}")).getResponse().getStatus());
        long careStaff = jdbc.queryForObject("select id from staff_members where auth0subject = ?", Long.class, SUB_NURSE);
        assertEquals(201, call(post("/api/patients/" + p + "/care-team").contentType(MediaType.APPLICATION_JSON)
                .content("{\"staffId\":" + careStaff + ",\"role\":null}")).getResponse().getStatus());

        // a staff message from a distinctively named author, and one from the patient
        String author = "Zzz-Test Auteur-" + letters();
        String authorSub = "test|zzz-author-" + uniq();
        ensureStaff(authorSub, author, "NURSE", true);
        assertEquals(201, as(staffAs(authorSub, author), post("/api/patients/" + p + "/messages").contentType(MediaType.APPLICATION_JSON)
                .content("{\"body\":\"Zzz message de la clinique\"}")).getResponse().getStatus());
        jdbc.update("insert into patient_messages (patient_id, sender, body, created_at) values (?, 'PATIENT', 'Zzz bonjour', ?)", p,
                Timestamp.from(Instant.parse("2026-10-02T12:00:00Z")));
        return new Seed(p, first, last, nam, code, author, dead, deadAllergy, deadDoc, live, doc);
    }

    protected static Map<String, List<JsonNode>> byType(JsonNode bundle) {
        Map<String, List<JsonNode>> out = new TreeMap<>();
        for (JsonNode e : bundle.get("entry")) {
            out.computeIfAbsent(e.get("resource").get("resourceType").asText(), k -> new ArrayList<>()).add(e.get("resource"));
        }
        return out;
    }
}
