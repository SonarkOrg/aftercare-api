package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Services.PhiCrypto;
import com.aftercare.aftercareapi.support.DeskTestData;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * Phase 1B review fixes: every comparison of a submitted number or name + birth date with the stored files is audited and
 * rate-limited like a search; consent follows a copied contact only when nothing was overridden; the clinic-wide
 * duplicate list is not read from a patient file; checks are serialised with the write. Test data: « Zzz-Test … » names,
 * numbers from namFor()/uniqueNam().
 */
class DeskProbeTests extends DeskTestData {

    @Autowired
    PhiCrypto crypto;

    private long searched(long patientId, String detail) {
        return jdbc.queryForObject("select count(*) from audit_events where patient_id = ? and action = 'PATIENT_SEARCHED' and detail = ?",
                Long.class, patientId, detail);
    }

    @Test
    void aCardComparisonOnAFileIsAuditedAsASearchSameOrMismatchWithAProbeHashOnly() throws Exception {
        LocalDate dob = LocalDate.of(1951, 3, 4);
        long id = newPatientWith("Zzz-Test Probe", "Probe" + letters(), dob.toString(), null);
        String nam = namFor(dob, false);
        clinicalNumber(id, nam);
        String sub = newStaffSub("RECEPTION");

        assertEquals(200, send(staffAs(sub), "PUT", "/api/patients/" + id + "/health-card", "{\"healthNumber\":\"" + nam + "\"}").getResponse().getStatus());
        assertEquals(1, searched(id, "by=HEALTH_NUMBER; check=same"));

        String wrong = namFor(dob, false);
        MvcResult r = send(staffAs(sub), "PUT", "/api/patients/" + id + "/health-card", "{\"healthNumber\":\"" + wrong + "\"}");
        assertEquals(409, r.getResponse().getStatus());
        assertEquals("HEALTH_NUMBER_MISMATCH", json(r).get("error").asText());
        assertEquals(1, searched(id, "by=HEALTH_NUMBER; check=mismatch"));
        String probe = jdbc.queryForObject("select probe_hash from audit_events where patient_id = ? and detail = 'by=HEALTH_NUMBER; check=mismatch'",
                String.class, id);
        assertEquals(crypto.keyedHash("aftercare/audit-probe/v1", wrong), probe);
        String all = jdbc.queryForList("select coalesce(detail,'') || coalesce(probe_hash,'') as d from audit_events where patient_id = ?", String.class, id).toString();
        assertFalse(all.contains(wrong));
        assertFalse(all.contains(nam));
    }

    @Test
    void cardComparisonsAtTheDeskSpendTheCardLookupBucket() throws Exception {
        LocalDate dob = LocalDate.of(1951, 3, 5);
        long id = newPatientWith("Zzz-Test Bucket", "Bucket" + letters(), dob.toString(), null);
        clinicalNumber(id, namFor(dob, false));
        String sub = newStaffSub("RECEPTION");
        int refusedAt = -1;
        for (int i = 0; i < 130; i++) {
            MvcResult r = send(staffAs(sub), "PUT", "/api/patients/" + id + "/health-card", "{\"healthNumber\":\"" + namFor(dob, false) + "\"}");
            if (r.getResponse().getStatus() == 429) {
                refusedAt = i;
                assertNotNull(r.getResponse().getHeader("Retry-After"));
                assertEquals("RATE_LIMITED", json(r).get("error").asText());
                break;
            }
            assertEquals(409, r.getResponse().getStatus());
        }
        assertEquals(120, refusedAt, "the 121st comparison of the hour is refused");
        // seen alone (no number) is not a lookup
        assertEquals(200, send(staffAs(sub), "PUT", "/api/patients/" + id + "/health-card", "{\"seen\":true}").getResponse().getStatus());
        // quick create with a number spends the same bucket
        MvcResult q = send(staffAs(sub), "POST", "/api/patients/quick", "{\"firstName\":\"Zzz-Test Q\",\"lastName\":\"Q" + letters()
                + "\",\"dateOfBirth\":\"1951-03-06\",\"healthNumber\":\"" + uniqueNam() + "\",\"confirmNew\":true}");
        assertEquals(429, q.getResponse().getStatus());
    }

    @Test
    void the409CandidatesOfQuickCreateAndRegisterAreAuditedOnTheNamedFiles() throws Exception {
        String last = "Cand" + letters();
        LocalDate dob = LocalDate.of(1944, 8, 9);
        long existing = newPatientWith("Zzz-Test Cand", last, dob.toString(), null);
        String nam = namFor(dob, false);
        clinicalNumber(existing, nam);
        String sub = newStaffSub("RECEPTION");

        MvcResult dup = send(staffAs(sub), "POST", "/api/patients/quick", "{\"firstName\":\"Zzz-Test Other\",\"lastName\":\"" + last
                + "\",\"dateOfBirth\":\"" + dob + "\"}");
        assertEquals(409, dup.getResponse().getStatus());
        assertEquals(1, searched(existing, "by=DUPLICATE_GUARD; results=1"));

        MvcResult inUse = send(staffAs(sub), "POST", "/api/patients/quick", "{\"firstName\":\"Zzz-Test Else\",\"lastName\":\"Else" + letters()
                + "\",\"dateOfBirth\":\"1960-01-01\",\"healthNumber\":\"" + nam + "\"}");
        assertEquals(409, inUse.getResponse().getStatus());
        assertEquals("HEALTH_NUMBER_IN_USE", json(inUse).get("error").asText());
        assertEquals(1, searched(existing, "by=HEALTH_NUMBER_IN_USE; results=1"));

        long empty = newPatientWith("Zzz-Test Empty", "Empty" + letters(), "1960-01-02", null);
        MvcResult cardInUse = send(staffAs(sub), "PUT", "/api/patients/" + empty + "/health-card", "{\"healthNumber\":\"" + nam + "\"}");
        assertEquals(409, cardInUse.getResponse().getStatus());
        assertEquals(2, searched(existing, "by=HEALTH_NUMBER_IN_USE; results=1"));

        MvcResult reg = send(staffAs(sub), "POST", "/api/patients/register", "{\"firstName\":\"Zzz-Test Form\",\"lastName\":\"" + last
                + "\",\"dateOfBirth\":\"" + dob + "\"}");
        assertEquals(409, reg.getResponse().getStatus());
        assertEquals(2, searched(existing, "by=DUPLICATE_GUARD; results=1"));
    }

    @Test
    void consentIsCopiedOnlyWithTheCopiedContactAndTheSourceFileLogsTheCopy() throws Exception {
        String phone = "514-555-" + String.format("%04d", (int) (Math.random() * 10000));
        MvcResult reg = send(staffAs(SUB_ADMIN), "POST", "/api/patients/register?confirmNew=true", "{\"firstName\":\"Zzz-Test Src\",\"lastName\":\"Src"
                + letters() + "\",\"email\":\"zzz.src@example.com\",\"phone\":\"" + phone + "\",\"dateOfBirth\":\"2012-02-02\"}");
        long source = json(reg).get("id").asLong();
        consent(source, "GRANTED", "SMS", "EN");
        String sub = newStaffSub("RECEPTION");

        MvcResult other = send(staffAs(sub), "POST", "/api/patients/quick", "{\"firstName\":\"Zzz-Test Redir\",\"lastName\":\"Redir" + letters()
                + "\",\"dateOfBirth\":\"2018-03-03\",\"copyContactFrom\":" + source + ",\"email\":\"zzz.other@example.com\"}");
        assertEquals(201, other.getResponse().getStatus(), raw(other));
        long id = json(other).get("patient").get("id").asLong();
        assertEquals("UNKNOWN", json(call(get("/api/patients/" + id + "/contact-preferences"))).get("contactConsent").asText());
        assertEquals(1L, jdbc.queryForObject("select count(*) from audit_events where patient_id = ? and action = 'PATIENT_FILE_VIEWED' and detail = 'part=contact; copiedToNewFile'",
                Long.class, source));
        String srcDetails = jdbc.queryForList("select coalesce(detail,'') from audit_events where patient_id = ?", String.class, source).toString();
        assertFalse(srcDetails.contains(String.valueOf(id)) && srcDetails.contains("copiedTo=" + id));
        assertFalse(srcDetails.contains("zzz.other"));
    }

    @Test
    void aPhoneOnlyFileRegisteredFromTheFormIsReachedBySms() throws Exception {
        MvcResult reg = send(staffAs(SUB_ADMIN), "POST", "/api/patients/register?confirmNew=true", "{\"firstName\":\"Zzz-Test Sms\",\"lastName\":\"Sms"
                + letters() + "\",\"phone\":\"514-555-0142\"}");
        assertEquals(201, reg.getResponse().getStatus(), raw(reg));
        long id = json(reg).get("id").asLong();
        assertEquals("SMS", jdbc.queryForObject("select preferred_channel from patients where id = ?", String.class, id));
    }

    @Test
    void aNumberWithAnySingleSeparatorIsRefusedInNamesAndClinician() throws Exception {
        for (String shaped : List.of("TREM-6854-1212", "TREM.6854.1212", "TREM 68 54 12 12", "trem_6854_1212")) {
            MvcResult r = send(staffAs(SUB_ADMIN), "POST", "/api/patients/register?confirmNew=true",
                    "{\"firstName\":\"Zzz-Test\",\"lastName\":\"" + shaped + "\"}");
            assertEquals(400, r.getResponse().getStatus(), shaped);
            assertFalse(raw(r).contains(shaped));
        }
    }

    @Test
    void theFileReadsOnlyItsOwnDuplicateFlagsAndAuditsOnlyThatPair() throws Exception {
        long a = newPatientWith("Zzz-Test FlagA", "FlagA" + letters(), null, null);
        long b = newPatientWith("Zzz-Test FlagB", "FlagB" + letters(), null, null);
        long c = newPatientWith("Zzz-Test FlagC", "FlagC" + letters(), null, null);
        long d = newPatientWith("Zzz-Test FlagD", "FlagD" + letters(), null, null);
        assertEquals(201, send(staffAs(SUB_ADMIN), "POST", "/api/patients/" + a + "/duplicate-flags", "{\"otherPatientId\":" + b + "}").getResponse().getStatus());
        assertEquals(201, send(staffAs(SUB_ADMIN), "POST", "/api/patients/" + c + "/duplicate-flags", "{\"otherPatientId\":" + d + "}").getResponse().getStatus());
        String sub = newStaffSub("RECEPTION");

        MvcResult r = send(staffAs(sub), "GET", "/api/patients/" + a + "/duplicate-flags", null);
        assertEquals(200, r.getResponse().getStatus(), raw(r));
        JsonNode list = json(r);
        assertEquals(1, list.size());
        assertEquals(a, list.get(0).get("a").get("id").asLong());
        assertEquals(b, list.get(0).get("b").get("id").asLong());
        assertEquals(1, searched(a, "list=duplicates; of=file"));
        assertEquals(1, searched(b, "list=duplicates; of=file"));
        assertEquals(0, jdbc.queryForObject("select count(*) from audit_events where patient_id in (?, ?) and action = 'PATIENT_SEARCHED' and actor_sub = ?",
                Long.class, c, d, sub));
        assertEquals(404, send(staffAs(sub), "GET", "/api/patients/987654321/duplicate-flags", null).getResponse().getStatus());
        assertEquals(400, send(staffAs(sub), "GET", "/api/patients/" + a + "/duplicate-flags?status=X", null).getResponse().getStatus());
    }

    @Test
    void theDeskUndoNeverRemovesACardThatReplacedTheParentCard() throws Exception {
        LocalDate parentDob = LocalDate.of(1986, 6, 7);
        long parent = newPatientWith("Zzz-Test Mom", "Mom" + letters(), parentDob.toString(), null);
        String parentNam = namFor(parentDob, true);
        clinicalNumber(parent, parentNam);
        LocalDate babyDob = LocalDate.of(2026, 8, 8);
        String sub = newStaffSub("RECEPTION");
        MvcResult created = send(staffAs(sub), "POST", "/api/patients/quick", "{\"firstName\":\"Zzz-Test Baby\",\"lastName\":\"Baby" + letters()
                + "\",\"dateOfBirth\":\"" + babyDob + "\",\"healthNumber\":\"" + parentNam + "\",\"sharedCardReason\":\"PARENT_CARD_CHILD_UNDER_1\"}");
        assertEquals(201, created.getResponse().getStatus(), raw(created));
        long baby = json(created).get("patient").get("id").asLong();
        String own = namFor(babyDob, false);
        assertEquals(200, send(staffAs(sub), "PUT", "/api/patients/" + baby + "/health-card", "{\"healthNumber\":\"" + own + "\"}").getResponse().getStatus());

        MvcResult undo = send(staffAs(sub), "DELETE", "/api/patients/" + baby + "/health-card", null);
        assertEquals(409, undo.getResponse().getStatus());
        assertEquals("INVALID_STATE", json(undo).get("error").asText());
        assertEquals(own, crypto.decrypt(jdbc.queryForObject("select health_number_enc from patients where id = ?", String.class, baby), baby));
    }

    @Test
    void twoDesksAttachingTheSameNewCardAtOnceLeaveItOnOneFileOnly() throws Exception {
        LocalDate dob = LocalDate.of(1947, 9, 10);
        long one = newPatientWith("Zzz-Test RaceA", "RaceA" + letters(), dob.toString(), null);
        long two = newPatientWith("Zzz-Test RaceB", "RaceB" + letters(), "1947-09-11", null);
        String nam = namFor(dob, false);
        String subA = newStaffSub("RECEPTION");
        String subB = newStaffSub("RECEPTION");
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Integer>> calls = new ArrayList<>();
            calls.add(() -> { start.await(); return send(staffAs(subA), "PUT", "/api/patients/" + one + "/health-card", "{\"healthNumber\":\"" + nam + "\"}").getResponse().getStatus(); });
            calls.add(() -> { start.await(); return send(staffAs(subB), "PUT", "/api/patients/" + two + "/health-card", "{\"healthNumber\":\"" + nam + "\"}").getResponse().getStatus(); });
            List<Future<Integer>> results = new ArrayList<>();
            for (Callable<Integer> c : calls) results.add(pool.submit(c));
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> f : results) statuses.add(f.get());
            statuses.sort(Integer::compare);
            assertEquals(List.of(200, 409), statuses);
        } finally {
            pool.shutdownNow();
        }
        assertEquals(1L, jdbc.queryForObject("select count(*) from patients where health_number_hash = ?", Long.class, crypto.blindIndex(nam)));
    }
}
