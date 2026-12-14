package com.aftercare.aftercareapi.config;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** PRIV-A-47: the build prerequisites and the update policy are documented where an operator looks for them. */
class DependencyDocsTests {

    private static String read(String file) throws Exception {
        Path p = Path.of(file);
        assertTrue(Files.exists(p), file + " must exist (run from the module root)");
        return Files.readString(p);
    }

    @Test
    void readmeStatesTheJavaBaselineAndTheCiBuildCommand() throws Exception {
        String readme = read("README.md");
        assertTrue(readme.contains("Java 17"), "README must name the Java baseline");
        assertTrue(readme.contains("mvn -B -ntp verify"), "README must show the CI build command");
        assertTrue(readme.contains("docs/deployment/dependency-updates.md"), "README must link the update runbook");
    }

    @Test
    void theRunbookCoversSupportLinesSlaScanAndOperatorSteps() throws Exception {
        String doc = read("docs/deployment/dependency-updates.md");
        for (String needle : new String[]{"endoflife.date", "Critical", "7 days", "High", "30 days", "dependency-waivers.md",
                "osv-scanner", "NOT DONE", "SHA"}) {
            assertTrue(doc.contains(needle), "runbook must mention: " + needle);
        }
    }
}
