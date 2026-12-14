package com.aftercare.aftercareapi.security;

import com.aftercare.aftercareapi.support.DependencyGate;
import com.aftercare.aftercareapi.support.DependencyWaivers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * PRIV-A-47 acceptance 5, proven with fixtures because no scanner binary or CI runs in this container: a Critical with
 * no waiver fails, the same with a waiver passes, an expired waiver fails again, a Medium passes.
 */
class DependencyGateTests {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 5);

    private static JsonNode scan(String name) throws Exception {
        return new ObjectMapper().readTree(Path.of("src/test/resources/dependency-scan/" + name).toFile());
    }

    private static java.util.List<DependencyWaivers.Waiver> waivers(String... rows) {
        return DependencyWaivers.parse("""
                ## Active waivers

                | Advisory | Package | Reason | Granted | Expires | Owner |
                |---|---|---|---|---|---|
                """ + String.join("\n", rows) + "\n");
    }

    @Test
    void aCriticalAdvisoryWithoutAWaiverFails() throws Exception {
        DependencyGate.Report r = DependencyGate.evaluate(scan("osv-critical.json"), waivers(), TODAY);
        assertFalse(r.passed());
        assertTrue(r.failures().get(0).contains("GHSA-zzzz-zzzz-zzzz"), r.failures().toString());
        assertTrue(r.failures().get(0).contains("org.example:vulnerable-lib"));
        assertTrue(r.failures().get(0).contains("CRITICAL"));
    }

    @Test
    void theSameAdvisoryWithAValidWaiverPasses() throws Exception {
        DependencyGate.Report r = DependencyGate.evaluate(scan("osv-critical.json"), waivers(
                "| GHSA-zzzz-zzzz-zzzz | org.example:vulnerable-lib | Not reachable, fix released next week | 2026-12-01 | 2026-12-20 | Owner A |"), TODAY);
        assertTrue(r.passed(), r.failures().toString());
        assertTrue(r.notes().stream().anyMatch(n -> n.contains("waived") && n.contains("2026-12-20")));
    }

    @Test
    void aWaiverMatchesThroughAnAlias() throws Exception {
        DependencyGate.Report r = DependencyGate.evaluate(scan("osv-critical.json"), waivers(
                "| CVE-2099-0001 | org.example:vulnerable-lib | Alias spelling of the advisory id | 2026-12-01 | 2026-12-20 | Owner A |"), TODAY);
        assertTrue(r.passed(), r.failures().toString());
    }

    @Test
    void anExpiredWaiverFailsAgain() throws Exception {
        DependencyGate.Report r = DependencyGate.evaluate(scan("osv-critical.json"), waivers(
                "| GHSA-zzzz-zzzz-zzzz | org.example:vulnerable-lib | Not reachable, fix released next week | 2026-11-01 | 2026-11-30 | Owner A |"), TODAY);
        assertFalse(r.passed());
        assertTrue(r.failures().stream().anyMatch(f -> f.contains("expired") && f.contains("2026-11-30")), r.failures().toString());
    }

    @Test
    void aWaiverForAnotherPackageDoesNotCover() throws Exception {
        DependencyGate.Report r = DependencyGate.evaluate(scan("osv-critical.json"), waivers(
                "| GHSA-zzzz-zzzz-zzzz | org.example:other-lib | Wrong package on purpose for this test | 2026-12-01 | 2026-12-20 | Owner A |"), TODAY);
        assertFalse(r.passed());
    }

    @Test
    void aMediumAdvisoryDoesNotFailTheBuild() throws Exception {
        DependencyGate.Report r = DependencyGate.evaluate(scan("osv-medium.json"), waivers(), TODAY);
        assertTrue(r.passed(), r.failures().toString());
    }

    @Test
    void aTextSeverityOfHighFails() throws Exception {
        assertFalse(DependencyGate.evaluate(scan("osv-high-text-severity.json"), waivers(), TODAY).passed());
    }

    @Test
    void anAdvisoryWithNoSeverityAtAllFailsSafe() throws Exception {
        DependencyGate.Report r = DependencyGate.evaluate(scan("osv-unknown-severity.json"), waivers(), TODAY);
        assertFalse(r.passed());
        assertTrue(r.failures().get(0).contains("UNKNOWN"));
    }

    @Test
    void aCleanScanPasses() throws Exception {
        assertTrue(DependencyGate.evaluate(scan("osv-clean.json"), waivers(), TODAY).passed());
    }

    @Test
    void aWaiverForAnAdvisoryThatIsNoLongerReportedIsStaleAndFails() throws Exception {
        DependencyGate.Report r = DependencyGate.evaluate(scan("osv-clean.json"), waivers(
                "| GHSA-gone-gone-gone | org.example:fixed-lib | Fixed since, row left behind on purpose | 2026-12-01 | 2026-12-20 | Owner A |"), TODAY);
        assertFalse(r.passed());
        assertTrue(r.failures().get(0).contains("stale"), r.failures().toString());
    }

    @Test
    void theCommandLineExitCodeFollowsTheReport(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        Path md = dir.resolve("waivers.md");
        Files.writeString(md, "## Active waivers\n\n| Advisory | Package | Reason | Granted | Expires | Owner |\n|---|---|---|---|---|---|\n");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int failing = DependencyGate.run(Path.of("src/test/resources/dependency-scan/osv-critical.json"), md, TODAY, new PrintStream(out));
        assertEquals(1, failing);
        assertTrue(out.toString().contains("GHSA-zzzz-zzzz-zzzz"));
        assertEquals(0, DependencyGate.run(Path.of("src/test/resources/dependency-scan/osv-clean.json"), md, TODAY, new PrintStream(out)));
        assertEquals(2, DependencyGate.run(dir.resolve("missing.json"), md, TODAY, new PrintStream(out)), "unreadable input is an error, not a pass");
    }
}
