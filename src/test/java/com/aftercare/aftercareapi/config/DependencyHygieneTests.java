package com.aftercare.aftercareapi.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * PRIV-A-47: the build must not carry unused framework starters or plugins (every extra dependency is extra attack
 * surface to patch) and the Spring Boot parent must be pinned to an exact version, never a range.
 */
class DependencyHygieneTests {

    private static String pom() throws IOException {
        return Files.readString(Path.of("pom.xml"), StandardCharsets.UTF_8);
    }

    @Test
    void unusedWebServicesStarterIsNotDeclared() throws IOException {
        assertFalse(pom().contains("spring-boot-starter-web-services"),
                "spring-boot-starter-web-services is unused (no springframework.ws code) and must be removed");
    }

    @Test
    void nativeMavenPluginIsNotDeclared() throws IOException {
        assertFalse(pom().contains("native-maven-plugin"), "no native build is documented; remove the plugin");
    }

    @Test
    void parentVersionIsAnExactReleaseNumber() throws IOException {
        Matcher m = Pattern.compile("<parent>.*?<artifactId>spring-boot-starter-parent</artifactId>\\s*<version>([^<]+)</version>",
                Pattern.DOTALL).matcher(pom());
        assertTrue(m.find(), "parent spring-boot-starter-parent not found");
        assertTrue(m.group(1).matches("\\d+\\.\\d+\\.\\d+"), "parent version must be exact x.y.z, was " + m.group(1));
    }

    @Test
    void h2IsPinnedToTheVersionFlywayHasBeenVerifiedWith() throws IOException {
        assertTrue(pom().contains("<h2.version>2.3.232</h2.version>"),
                "H2 2.4.x breaks Flyway-created CHECK constraints; keep the test database on 2.3.232 until Flyway verifies 2.4");
    }
}
