package com.aftercare.aftercareapi.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * PRIV-A-50: the schema and code have no tenant model, so the only safe deployment is one instance per clinic.
 * This guard fails when shared tenancy sneaks in without the EFVP change control.
 * <p>
 * The snake_case terms match as plain substrings, so a legitimate name such as {@code preferred_clinic_id}, or a
 * comment containing {@code clinic_id}, also fails (over-flagging is the safe direction). To resolve a false
 * positive, update the EFVP and docs/deployment/per-clinic-model.md first, then narrow the pattern.
 */
class TenancyModelTests {

    private static final String MESSAGE = "Shared tenancy is an EFVP change-control item (efvp-produit.md \u00a712.2 point 12); "
            + "update the EFVP and the deployment model first";

    private static final int CI = Pattern.CASE_INSENSITIVE;
    private static final List<Pattern> COMMON = List.of(
            Pattern.compile("clinic_id", CI),
            Pattern.compile("tenant_id", CI),
            Pattern.compile("create\\s+table\\s+(if\\s+not\\s+exists\\s+)?([\\w\"]+\\.)?\"?clinics\\b", CI));

    /** Addition to the ticket: camelCase Java names, which the snake_case terms above would miss. */
    private static final Pattern JAVA_ONLY = Pattern.compile("\\b(clinicId|tenantId)\\b", CI);

    /** Returns {@code relative/file:line} for every migration or Java line that introduces shared tenancy. */
    static List<String> violations(Path root) throws IOException {
        List<String> found = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(root)) {
            for (Path file : (Iterable<Path>) walk.filter(Files::isRegularFile)::iterator) {
                String rel = root.relativize(file).toString().replace('\\', '/');
                if (excluded(rel)) {
                    continue;
                }
                boolean sql = rel.endsWith(".sql") && rel.contains("db/migration/");
                boolean java = rel.endsWith(".java") && rel.startsWith("src/main/java/");
                if (!sql && !java) {
                    continue;
                }
                List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
                for (int i = 0; i < lines.size(); i++) {
                    if (matches(lines.get(i), java)) {
                        found.add(rel + ":" + (i + 1));
                    }
                }
            }
        }
        return found;
    }

    static void assertNoSharedTenancy(Path root) throws IOException {
        List<String> found = violations(root);
        if (!found.isEmpty()) {
            fail(MESSAGE + ": " + String.join(", ", found));
        }
    }

    private static boolean excluded(String rel) {
        for (String part : rel.split("/")) {
            if (List.of("target", "node_modules", ".git", ".idea", ".mvn").contains(part)) {
                return true;
            }
        }
        return rel.startsWith("src/test/");
    }

    private static boolean matches(String line, boolean java) {
        for (Pattern p : COMMON) {
            if (p.matcher(line).find()) {
                return true;
            }
        }
        return java && JAVA_ONLY.matcher(line).find();
    }

    @Test
    void flagsAClinicIdColumnInAMigration(@TempDir Path tmp) throws IOException {
        Path dir = tmp.resolve("db/migration/common");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("V99__x.sql"), "ALTER TABLE patients ADD COLUMN clinic_id BIGINT;\n");
        assertEquals(List.of("db/migration/common/V99__x.sql:1"), violations(tmp));
    }

    private static void write(Path root, String rel, String text) throws IOException {
        Path f = root.resolve(rel);
        Files.createDirectories(f.getParent());
        Files.writeString(f, text);
    }

    @Test
    void createTableClinicsIsFlaggedInAnyCase(@TempDir Path tmp) throws IOException {
        write(tmp, "db/migration/common/V90__a.sql", "CREATE TABLE Clinics (id BIGINT);\n");
        write(tmp, "db/migration/common/V91__b.sql", "create table if not exists clinics (id bigint);\n");
        write(tmp, "db/migration/common/V92__c.sql", "-- ok\nCreate  Table public.clinics (id bigint);\n");
        assertEquals(List.of("db/migration/common/V90__a.sql:1", "db/migration/common/V91__b.sql:1",
                "db/migration/common/V92__c.sql:2"), violations(tmp).stream().sorted().toList());
    }

    @Test
    void everyMigrationFolderAndJavaAreScanned(@TempDir Path tmp) throws IOException {
        write(tmp, "db/migration/h2/V1__x.sql", "ALTER TABLE t ADD COLUMN Tenant_Id BIGINT;\n");
        write(tmp, "db/migration/postgresql/V1__x.sql", "ALTER TABLE t ADD COLUMN clinic_id BIGINT;\n");
        write(tmp, "src/main/java/X.java", "class X { Long clinicId; Long tenant_id; }\n");
        write(tmp, "src/main/java/Y.java", "class Y { Long tenantId; }\n");
        assertEquals(List.of("db/migration/h2/V1__x.sql:1", "db/migration/postgresql/V1__x.sql:1",
                "src/main/java/X.java:1", "src/main/java/Y.java:1"), violations(tmp).stream().sorted().toList());
    }

    @Test
    void clinicSettingsAndClinicNameAreNotShared(@TempDir Path tmp) throws IOException {
        write(tmp, "db/migration/common/V5__x.sql", "ALTER TABLE clinic_settings ADD COLUMN clinic_name TEXT;\n"
                + "CREATE TABLE clinic_hours (id BIGINT);\n");
        write(tmp, "src/main/java/Z.java", "class Z { String clinicName; }\n");
        assertEquals(List.of(), violations(tmp));
    }

    @Test
    void testsTargetAndOtherFilesAreIgnored(@TempDir Path tmp) throws IOException {
        write(tmp, "src/test/java/T.java", "class T { Long clinicId; }\n");
        write(tmp, "target/classes/db/migration/common/V1.sql", "clinic_id\n");
        write(tmp, "docs/a.md", "clinic_id\n");
        assertEquals(List.of(), violations(tmp));
    }

    @Test
    void failureMessageNamesTheChangeControlItemAndTheLocation(@TempDir Path tmp) throws IOException {
        write(tmp, "db/migration/common/V99__x.sql", "ALTER TABLE patients ADD COLUMN clinic_id BIGINT;\n");
        AssertionError e = assertThrows(AssertionError.class, () -> assertNoSharedTenancy(tmp));
        assertTrue(e.getMessage().contains(MESSAGE), e.getMessage());
        assertTrue(e.getMessage().contains("db/migration/common/V99__x.sql:1"), e.getMessage());
    }

    @Test
    void cleanTreePassesTheAssertion(@TempDir Path tmp) throws IOException {
        write(tmp, "db/migration/common/V1__x.sql", "CREATE TABLE clinic_settings (id BIGINT);\n");
        assertNoSharedTenancy(tmp);
    }

    @Test
    void headOfTreeHasNoSharedTenancy() throws IOException {
        Path root = Path.of("").toAbsolutePath();
        assertTrue(Files.exists(root.resolve("pom.xml")), "tests must run from the module root: " + root);
        assertTrue(Files.isDirectory(root.resolve("src/main/resources/db/migration/common")), "migrations not found");
        assertNoSharedTenancy(root);
    }

    @Test
    void deploymentModelDocumentNamesTheRequiredTerms() throws IOException {
        Path doc = Path.of("").toAbsolutePath().resolve("docs/deployment/per-clinic-model.md");
        assertTrue(Files.exists(doc), "docs/deployment/per-clinic-model.md is missing");
        String text = Files.readString(doc, StandardCharsets.UTF_8);
        for (String term : List.of("tenant", "Organization", "PHI_ENCRYPTION_KEY", "backup", "12.2")) {
            assertTrue(text.contains(term), "per-clinic-model.md must mention: " + term);
        }
    }
}
