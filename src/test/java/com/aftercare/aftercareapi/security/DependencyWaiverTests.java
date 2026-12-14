package com.aftercare.aftercareapi.security;

import com.aftercare.aftercareapi.support.DependencyWaivers;
import com.aftercare.aftercareapi.support.DependencyWaivers.Waiver;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** PRIV-A-47: the waiver table is the only way past the dependency scan, so its format and its 30-day limit are tested. */
class DependencyWaiverTests {

    private static final String HEAD = """
            # Waivers

            ## Active waivers

            | Advisory | Package | Reason | Granted | Expires | Owner |
            |---|---|---|---|---|---|
            """;

    private static String doc(String... rows) {
        return HEAD + String.join("\n", rows) + "\n";
    }

    private static IllegalArgumentException rejected(String... rows) {
        return assertThrows(IllegalArgumentException.class, () -> DependencyWaivers.parse(doc(rows)));
    }

    @Test
    void anEmptyTableMeansNoWaivers() {
        assertTrue(DependencyWaivers.parse(doc()).isEmpty());
    }

    @Test
    void aCompleteRowIsParsed() {
        List<Waiver> w = DependencyWaivers.parse(doc(
                "| GHSA-aaaa-bbbb-cccc | org.example:lib | Not reachable, upgrade planned in sprint 4 | 2026-12-01 | 2026-12-31 | Owner A |"));
        assertEquals(1, w.size());
        assertEquals("GHSA-aaaa-bbbb-cccc", w.get(0).advisory());
        assertEquals("org.example:lib", w.get(0).pkg());
        assertEquals(LocalDate.of(2026, 12, 31), w.get(0).expires());
        assertEquals("Owner A", w.get(0).owner());
    }

    @Test
    void expiryMoreThanThirtyDaysAfterTheGrantIsRejected() {
        assertTrue(rejected("| GHSA-a | org.example:lib | Long enough reason here | 2026-12-01 | 2027-01-01 | Owner A |")
                .getMessage().contains("30 days"));
    }

    @Test
    void exactlyThirtyDaysIsAccepted() {
        assertEquals(1, DependencyWaivers.parse(doc(
                "| GHSA-a | org.example:lib | Long enough reason here | 2026-12-01 | 2026-12-31 | Owner A |")).size());
    }

    @Test
    void expiryBeforeTheGrantIsRejected() {
        assertTrue(rejected("| GHSA-a | org.example:lib | Long enough reason here | 2026-12-10 | 2026-12-01 | Owner A |")
                .getMessage().contains("before"));
    }

    @Test
    void aMissingOrShortReasonOrOwnerIsRejected() {
        assertTrue(rejected("| GHSA-a | org.example:lib |  | 2026-12-01 | 2026-12-10 | Owner A |").getMessage().contains("reason"));
        assertTrue(rejected("| GHSA-a | org.example:lib | too short | 2026-12-01 | 2026-12-10 | Owner A |").getMessage().contains("reason"));
        assertTrue(rejected("| GHSA-a | org.example:lib | Long enough reason here | 2026-12-01 | 2026-12-10 |  |").getMessage().contains("owner"));
    }

    @Test
    void aBadDateOrWrongColumnCountIsRejectedWithItsLineNumber() {
        assertTrue(rejected("| GHSA-a | org.example:lib | Long enough reason here | 1 Dec 2026 | 2026-12-10 | Owner A |").getMessage().contains("date"));
        IllegalArgumentException e = rejected("| GHSA-a | org.example:lib | Long enough reason here | 2026-12-01 | 2026-12-10 |");
        assertTrue(e.getMessage().contains("6 columns"), e.getMessage());
        assertTrue(e.getMessage().matches("(?s).*line \\d+.*"), e.getMessage());
    }

    @Test
    void theSameAdvisoryAndPackageTwiceIsRejected() {
        String row = "| GHSA-a | org.example:lib | Long enough reason here | 2026-12-01 | 2026-12-10 | Owner A |";
        assertTrue(rejected(row, row).getMessage().contains("duplicate"));
    }

    @Test
    void aWaiverIsActiveThroughItsExpiryDayOnly() {
        Waiver w = DependencyWaivers.parse(doc(
                "| GHSA-a | org.example:lib | Long enough reason here | 2026-12-01 | 2026-12-10 | Owner A |")).get(0);
        assertTrue(w.activeOn(LocalDate.of(2026, 12, 10)));
        assertFalse(w.activeOn(LocalDate.of(2026, 12, 11)));
    }

    @Test
    void aDocumentWithoutTheTableIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> DependencyWaivers.parse("# nothing here\n"));
    }

    @Test
    void theRepositoryWaiverFileIsWellFormed() throws Exception {
        String md = Files.readString(Path.of("docs/security/dependency-waivers.md"));
        assertDoesNotThrow(() -> DependencyWaivers.parse(md));
    }
}
