package com.aftercare.aftercareapi.support;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** PRIV-A-48: a logger call may not take an exception as its last argument or read an exception message. */
class LoggingHygieneTests {

    private static final Pattern LAST_ARG_THROWABLE =
            Pattern.compile("\\blog(ger)?\\.(error|warn|info|debug|trace)\\(.*,\\s*(e|ex|exception|t|th|err)\\)\\s*;");
    private static final Pattern GET_MESSAGE = Pattern.compile("\\blog(ger)?\\.(error|warn|info|debug|trace)\\(.*getMessage\\(\\)");

    static List<String> scan(Path root) throws IOException {
        List<String> out = new ArrayList<>();
        try (Stream<Path> files = Files.walk(root)) {
            for (Path f : (Iterable<Path>) files.filter(p -> p.toString().endsWith(".java"))::iterator) {
                List<String> lines = Files.readAllLines(f);
                for (int i = 0; i < lines.size(); i++) {
                    String l = lines.get(i);
                    if (LAST_ARG_THROWABLE.matcher(l).find() || GET_MESSAGE.matcher(l).find()) {
                        out.add(root.relativize(f) + ":" + (i + 1) + " " + l.trim());
                    }
                }
            }
        }
        return out;
    }

    @Test
    void mainSourcesHaveNoThrowableOrMessageInALogCall() throws IOException {
        List<String> bad = scan(Path.of("src/main/java"));
        assertTrue(bad.isEmpty(), "logger call with an exception or its message:\n" + String.join("\n", bad));
    }

    @Test
    void theScannerReportsViolationsWithFileAndLine(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("Bad.java"), "class Bad {\n  void f() {\n    log.error(\"x\", e);\n    log.warn(\"y {}\", ex.getMessage());\n    log.info(\"ok {}\", 1);\n  }\n}\n");
        List<String> bad = scan(dir);
        assertEquals(2, bad.size(), bad.toString());
        assertTrue(bad.get(0).startsWith("Bad.java:3"));
        assertTrue(bad.get(1).startsWith("Bad.java:4"));
    }
}
