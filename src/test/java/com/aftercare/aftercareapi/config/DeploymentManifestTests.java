package com.aftercare.aftercareapi.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * PRIV-A-19: no deployment manifest may enable profile {@code local} or {@code dev}. There is no CI yet, so the check
 * runs in {@code mvn test}. It reads text files under the module root and reports {@code file:line}.
 */
class DeploymentManifestTests {

    private static final Pattern SETTING = Pattern.compile(
            "(SPRING_PROFILES_ACTIVE|spring\\.profiles\\.active|spring-boot\\.run\\.profiles|spring\\.profiles\\.include)"
                    + "\\s*[:=]?\\s*[\"']?([A-Za-z0-9_,.\\- ${}:]*)");
    private static final Pattern BAD_PROFILE = Pattern.compile("(^|[,\\s:=])(local|dev)([,\\s\"']|$)");
    private static final List<String> EXCLUDED_DIRS = List.of("target", "node_modules", ".git", ".idea", ".mvn");

    /** Returns {@code relative/file:line} for every manifest line that enables local or dev. */
    static List<String> violations(Path root) throws IOException {
        List<String> found = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(root)) {
            for (Path file : (Iterable<Path>) walk.filter(Files::isRegularFile)::iterator) {
                String rel = root.relativize(file).toString().replace('\\', '/');
                if (!isManifest(rel)) {
                    continue;
                }
                List<String> lines;
                try {
                    lines = Files.readAllLines(file, StandardCharsets.UTF_8);
                } catch (IOException e) {
                    continue; // binary or unreadable
                }
                for (int i = 0; i < lines.size(); i++) {
                    Matcher m = SETTING.matcher(lines.get(i));
                    while (m.find()) {
                        String value = m.group(2).trim();
                        if (!value.isEmpty() && BAD_PROFILE.matcher(" " + value + " ").find()) {
                            found.add(rel + ":" + (i + 1));
                        }
                    }
                }
            }
        }
        return found;
    }

    private static boolean isManifest(String rel) {
        String[] parts = rel.split("/");
        for (int i = 0; i < parts.length - 1; i++) {
            if (EXCLUDED_DIRS.contains(parts[i])) {
                return false;
            }
        }
        if (rel.startsWith("src/test/") || rel.equals("src/main/resources/application-local.yml")) {
            return false;
        }
        String name = parts[parts.length - 1];
        String lower = name.toLowerCase();
        boolean byName = lower.endsWith(".yml") || lower.endsWith(".yaml") || lower.endsWith(".env") || lower.equals(".env")
                || lower.endsWith(".properties") || lower.endsWith(".json") || lower.endsWith(".tf") || lower.endsWith(".toml")
                || lower.startsWith("dockerfile") || lower.startsWith("docker-compose");
        boolean byDir = rel.startsWith(".github/workflows/") || rel.startsWith("deploy/") || rel.startsWith("docs/deployment/");
        return byName || byDir;
    }

    @Test
    void headHasNoManifestThatEnablesLocalOrDev() throws IOException {
        Path root = Path.of("").toAbsolutePath();
        assertTrue(Files.exists(root.resolve("pom.xml")), "tests must run from the module root: " + root);
        assertEquals(List.of(), violations(root));
    }

    @Test
    void reportsTheFileAndLineOfAManifestThatEnablesLocal(@TempDir Path tmp) throws IOException {
        Files.createDirectories(tmp.resolve("deploy"));
        Files.writeString(tmp.resolve("deploy/app.env"), "SPRING_PROFILES_ACTIVE=local\nOTHER=1\n");
        assertEquals(List.of("deploy/app.env:1"), violations(tmp));
    }

    @Test
    void findsEveryKindOfSettingAndIgnoresSafeOnes(@TempDir Path tmp) throws IOException {
        Files.createDirectories(tmp.resolve(".github/workflows"));
        Files.createDirectories(tmp.resolve("docs/deployment"));
        Files.createDirectories(tmp.resolve("src/test"));
        Files.createDirectories(tmp.resolve("target"));
        Files.writeString(tmp.resolve("docker-compose.prod.yml"), "services:\n  api:\n    environment:\n      SPRING_PROFILES_ACTIVE: prod,dev\n");
        Files.writeString(tmp.resolve(".github/workflows/ci.yml"), "run: mvn spring-boot:run -Dspring-boot.run.profiles=local\n");
        Files.writeString(tmp.resolve("docs/deployment/x.yaml"), "spring.profiles.active: \"dev\"\n");
        Files.writeString(tmp.resolve("Dockerfile"), "ENV SPRING_PROFILES_ACTIVE=prod\n");
        Files.writeString(tmp.resolve("ok.properties"), "spring.profiles.active=prod\nother.deviation=1\n");
        Files.writeString(tmp.resolve("src/test/ignored.yml"), "spring.profiles.active: local\n");
        Files.writeString(tmp.resolve("target/ignored.yml"), "spring.profiles.active: local\n");
        assertEquals(List.of(), violations(tmp).stream()
                .filter(v -> v.startsWith("Dockerfile") || v.startsWith("ok.properties") || v.startsWith("src/test") || v.startsWith("target"))
                .toList());
        List<String> v = violations(tmp);
        assertTrue(v.contains("docker-compose.prod.yml:4"), v.toString());
        assertTrue(v.contains(".github/workflows/ci.yml:1"), v.toString());
        assertTrue(v.contains("docs/deployment/x.yaml:1"), v.toString());
        assertEquals(3, v.size(), v.toString());
    }
}
