package com.aftercare.aftercareapi.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.FileSystemResource;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * PRIV-A-47: Spring Boot 4 serialises HTTP bodies with Jackson 3 (tools.jackson) by default, but the code base still
 * builds responses from Jackson 2 trees (com.fasterxml JsonNode), which Jackson 3 cannot write (every such endpoint
 * answered 500). Until the follow-up migration of the 43 main files, the HTTP converters must prefer Jackson 2. The
 * test yml shadows the main one in the suite, so the main file is read directly.
 */
class JacksonCompatConfigTests {

    private static final String KEY = "spring.http.converters.preferred-json-mapper";

    private static String value(String file) throws Exception {
        Path yml = Path.of(file);
        assertTrue(Files.exists(yml), "run from the module root: " + yml.toAbsolutePath());
        StandardEnvironment env = new StandardEnvironment();
        new YamlPropertySourceLoader().load("yml", new FileSystemResource(yml)).forEach(s -> env.getPropertySources().addLast(s));
        return env.getProperty(KEY);
    }

    @Test
    void productionHttpConvertersPreferJackson2() throws Exception {
        assertEquals("jackson2", value("src/main/resources/application.yml"));
    }

    @Test
    void testHttpConvertersPreferJackson2() throws Exception {
        assertEquals("jackson2", value("src/test/resources/application.yml"));
    }
}
