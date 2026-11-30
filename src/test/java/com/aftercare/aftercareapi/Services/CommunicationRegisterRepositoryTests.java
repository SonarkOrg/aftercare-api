package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.CommunicationNature;
import com.aftercare.aftercareapi.Enums.CommunicationSource;
import com.aftercare.aftercareapi.Enums.RecipientKind;
import com.aftercare.aftercareapi.Models.CommunicationRegisterEntry;
import com.aftercare.aftercareapi.Repositories.CommunicationRegisterRepository;
import com.aftercare.aftercareapi.support.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CommunicationRegisterRepositoryTests extends IntegrationTest {

    private static final long P1 = 990_001L;
    private static final long P2 = 990_002L;

    @Autowired
    CommunicationRegisterRepository repo;

    @AfterEach
    void cleanup() {
        jdbc.update("delete from communication_register where patient_id in (?, ?)", P1, P2);
    }

    private CommunicationRegisterEntry entry(long patient, String day) {
        return repo.save(new CommunicationRegisterEntry(patient, LocalDate.parse(day), CommunicationNature.DOCUMENT, null,
                RecipientKind.INSURER, "Zzz-Test Destinataire", "zzz purpose", "zzz basis", CommunicationSource.MANUAL, null,
                Instant.parse("2026-10-14T16:00:00Z"), "zzz|actor", "Zzz-Test Actor"));
    }

    @Test
    void listsNewestFirstForOnePatientOnly() {
        var a = entry(P1, "2026-10-01");
        var b = entry(P1, "2026-10-03");
        entry(P2, "2026-10-05");
        List<CommunicationRegisterEntry> list = repo.findTop200ByPatientIdOrderByCommunicatedOnDescIdDesc(P1);
        assertEquals(List.of(b.getId(), a.getId()), list.stream().map(CommunicationRegisterEntry::getId).toList());
    }

    @Test
    void capsTheListAt200() {
        for (int i = 0; i < 205; i++) {
            jdbc.update("insert into communication_register (patient_id, communicated_on, nature, recipient_kind, recipient_name, purpose, "
                    + "justification, source, recorded_at, recorded_by_sub) values (?, date '2026-10-01', 'OTHER', 'OTHER', 'z', 'zzz', 'zzz', 'MANUAL', timestamp '2026-10-14 12:00:00', 'zzz|actor')", P1);
        }
        assertEquals(200, repo.findTop200ByPatientIdOrderByCommunicatedOnDescIdDesc(P1).size());
    }

    @Test
    void findByIdAndPatientIdMatchesOnlyTheSamePatient() {
        var a = entry(P1, "2026-10-01");
        assertTrue(repo.findByIdAndPatientId(a.getId(), P1).isPresent());
        assertTrue(repo.findByIdAndPatientId(a.getId(), P2).isEmpty());
    }

    @Test
    void theRepositorySurfaceIsSaveFindersAndTheOnePurge() {
        java.util.Set<String> names = new java.util.TreeSet<>();
        for (Method m : CommunicationRegisterRepository.class.getMethods()) names.add(m.getName());
        assertEquals(java.util.Set.of("save", "findTop200ByPatientIdOrderByCommunicatedOnDescIdDesc", "findByIdAndPatientId",
                "report", "purgeByPatientId"), names);
        for (String n : names) {
            assertFalse(n.startsWith("delete") || n.startsWith("remove") || n.startsWith("update"), n);
        }
    }

    @Test
    void theEntityHasNoSetters() {
        for (Method m : CommunicationRegisterEntry.class.getMethods()) {
            assertFalse(m.getName().startsWith("set") && Modifier.isPublic(m.getModifiers()), m.getName());
        }
    }

    @Test
    void purgeRemovesOnlyOnePatientsRows() {
        entry(P1, "2026-10-01");
        entry(P2, "2026-10-01");
        assertEquals(1, repo.purgeByPatientId(P1));
        assertEquals(0, repo.findTop200ByPatientIdOrderByCommunicatedOnDescIdDesc(P1).size());
        assertEquals(1, repo.findTop200ByPatientIdOrderByCommunicatedOnDescIdDesc(P2).size());
    }
}
