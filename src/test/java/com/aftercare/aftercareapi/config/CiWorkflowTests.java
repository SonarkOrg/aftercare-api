package com.aftercare.aftercareapi.config;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * PRIV-A-47: the first CI pipeline. GitHub is not reachable from the build, so the workflow's shape is pinned here:
 * Java 17 (the baseline, not the container's newer JDK), the full {@code mvn -B -ntp verify}, a scan that needs no API
 * key, a gate that runs after the scan, exact action versions, and least privilege.
 */
class CiWorkflowTests {

    private static final Path FILE = Path.of(".github/workflows/ci.yml");

    @SuppressWarnings("unchecked")
    private static Map<String, Object> workflow() throws Exception {
        assertTrue(Files.exists(FILE), "run from the module root: " + FILE.toAbsolutePath());
        return (Map<String, Object>) new Yaml().load(Files.readString(FILE));
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> steps(String job) throws Exception {
        Map<String, Object> jobs = (Map<String, Object>) workflow().get("jobs");
        return (List<Map<String, Object>>) ((Map<String, Object>) jobs.get(job)).get("steps");
    }

    private static String run(Map<String, Object> step) {
        return String.valueOf(step.getOrDefault("run", ""));
    }

    private static int indexOfRun(List<Map<String, Object>> steps, String needle) {
        for (int i = 0; i < steps.size(); i++) {
            if (run(steps.get(i)).contains(needle)) {
                return i;
            }
        }
        return -1;
    }

    @Test
    void theBuildJobRunsTheFullSuiteOnJava17() throws Exception {
        List<Map<String, Object>> steps = steps("build");
        assertTrue(indexOfRun(steps, "mvn -B -ntp verify") >= 0, "build job must run mvn -B -ntp verify");
        boolean java17 = steps.stream().anyMatch(s -> String.valueOf(s.get("uses")).startsWith("actions/setup-java@")
                && "17".equals(String.valueOf(((Map<?, ?>) s.get("with")).get("java-version"))));
        assertTrue(java17, "setup-java must pin Java 17 (pom java.version)");
    }

    @Test
    void theScanJobScansWithoutAnApiKeyAndTheGateRunsAfterTheScan() throws Exception {
        List<Map<String, Object>> steps = steps("dependency-scan");
        int scan = indexOfRun(steps, "osv-scanner");
        int gate = indexOfRun(steps, "support.DependencyGate");
        assertTrue(scan >= 0, "scan step missing");
        assertTrue(gate > scan, "the gate must run after the scan");
        assertTrue(run(steps.get(gate)).contains("docs/security/dependency-waivers.md"), "the gate reads the waiver file");
        assertTrue(indexOfRun(steps, "cyclonedx") >= 0 && indexOfRun(steps, "cyclonedx") < scan,
                "the resolved dependency tree (SBOM) is produced before the scan");
    }

    @Test
    void noSecretIsUsedAnywhere() throws Exception {
        assertFalse(Files.readString(FILE).contains("secrets."), "the pipeline must work without any secret (no NVD or scanner key)");
    }

    @Test
    void everyActionAndToolVersionIsExact() throws Exception {
        String text = Files.readString(FILE);
        List<String> floating = new ArrayList<>();
        var m = Pattern.compile("uses:\\s*([^\\s]+)").matcher(text);
        while (m.find()) {
            if (!m.group(1).matches("[\\w.-]+/[\\w.-]+@v\\d+\\.\\d+\\.\\d+")) {
                floating.add(m.group(1));
            }
        }
        assertTrue(floating.isEmpty(), "actions must be pinned to an exact version tag: " + floating);
        assertTrue(text.matches("(?s).*osv-scanner/v2/cmd/osv-scanner@v\\d+\\.\\d+\\.\\d+.*"), "osv-scanner must be pinned");
        assertTrue(text.matches("(?s).*cyclonedx-maven-plugin:\\d+\\.\\d+\\.\\d+:makeBom.*"), "the SBOM plugin must be pinned");
    }

    @Test
    @SuppressWarnings("unchecked")
    void permissionsAreReadOnlyAndTheTriggerIsNotPullRequestTarget() throws Exception {
        Map<String, Object> wf = workflow();
        assertEquals(Map.of("contents", "read"), wf.get("permissions"));
        assertFalse(Files.readString(FILE).contains("pull_request_target"), "forks must not run with the repository token");
    }
}
