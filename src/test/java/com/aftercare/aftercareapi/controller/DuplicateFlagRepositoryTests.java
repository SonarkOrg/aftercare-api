package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Models.PatientDuplicateFlag;
import com.aftercare.aftercareapi.Repositories.PatientDuplicateFlagRepository;
import com.aftercare.aftercareapi.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The contract of the flag repository (BE-C builds the service and endpoints on it). Test ids are far above any real file. */
class DuplicateFlagRepositoryTests extends IntegrationTest {

    @Autowired
    PatientDuplicateFlagRepository flags;

    private PatientDuplicateFlag flag(long a, long b, PatientDuplicateFlag.Status status) {
        return flags.saveAndFlush(PatientDuplicateFlag.builder().patientId(a).otherPatientId(b).status(status)
                .flaggedAt(Instant.parse("2026-10-14T16:00:00Z")).flaggedBySub("test|reception").build());
    }

    @Test
    void openPairIsFoundInEitherOrderAndOnlyWhenOpen() {
        long a = 910_000_001L, b = 910_000_002L, c = 910_000_003L;
        PatientDuplicateFlag open = flag(a, b, PatientDuplicateFlag.Status.OPEN);
        flag(a, c, PatientDuplicateFlag.Status.CLEARED);
        assertEquals(open.getId(), flags.findOpenPair(a, b).orElseThrow().getId());
        assertEquals(open.getId(), flags.findOpenPair(b, a).orElseThrow().getId());
        assertTrue(flags.findOpenPair(a, c).isEmpty(), "a cleared flag is not an open pair");
        flags.deleteByPatient(a);
        assertTrue(flags.findOpenPair(a, b).isEmpty());
    }

    @Test
    void patientIdsWithAnOpenFlagLookAtBothColumns() {
        long a = 920_000_001L, b = 920_000_002L, c = 920_000_003L, d = 920_000_004L;
        flag(a, b, PatientDuplicateFlag.Status.OPEN);
        flag(c, d, PatientDuplicateFlag.Status.CLEARED);
        List<Long> out = flags.findPatientIdsWithOpenFlag(List.of(a, b, c, d, 920_000_099L));
        assertEquals(java.util.Set.of(a, b), new java.util.HashSet<>(out));
        assertEquals(2, out.size());
        assertEquals(List.of(), flags.findPatientIdsWithOpenFlag(List.of()));
        flags.deleteByPatient(b);
        assertEquals(List.of(), flags.findPatientIdsWithOpenFlag(List.of(a, b)));
    }

    @Test
    void listByStatusNewestFirst() {
        long a = 930_000_001L, b = 930_000_002L;
        PatientDuplicateFlag f = flag(a, b, PatientDuplicateFlag.Status.OPEN);
        var page = flags.findByStatusOrderByFlaggedAtDesc(PatientDuplicateFlag.Status.OPEN, PageRequest.of(0, 200));
        assertTrue(page.stream().anyMatch(x -> x.getId().equals(f.getId())));
        flags.deleteByPatient(a);
    }
}
