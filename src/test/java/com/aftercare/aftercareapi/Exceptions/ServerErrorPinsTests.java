package com.aftercare.aftercareapi.Exceptions;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.web.ErrorProperties;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.FileSystemResource;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * PRIV-A-48 (review N3): the {@code server.error.include-*} pins live in the MAIN application.yml, which the test
 * resources shadow, so they are bound from that file explicitly (run from the module root, like SmtpTlsTests).
 */
class ServerErrorPinsTests {

    @Test
    void bootsErrorBodyNeverCarriesMessageTraceBindingErrorsOrException() throws Exception {
        Path yml = Path.of("src/main/resources/application.yml");
        assertTrue(Files.exists(yml), "run from the module root: " + yml.toAbsolutePath());
        StandardEnvironment env = new StandardEnvironment();
        new YamlPropertySourceLoader().load("main-application-yml", new FileSystemResource(yml))
                .forEach(s -> env.getPropertySources().addLast(s));
        // Boot 4 moved the server.error.* block out of ServerProperties; ErrorProperties is bound on its own prefix.
        ErrorProperties error = new Binder(ConfigurationPropertySources.get(env))
                .bind("server.error", ErrorProperties.class).orElseThrow(() -> new AssertionError("server.error not bound"));
        assertEquals(ErrorProperties.IncludeAttribute.NEVER, error.getIncludeMessage());
        assertEquals(ErrorProperties.IncludeAttribute.NEVER, error.getIncludeStacktrace());
        assertEquals(ErrorProperties.IncludeAttribute.NEVER, error.getIncludeBindingErrors());
        assertFalse(error.isIncludeException());
    }
}
