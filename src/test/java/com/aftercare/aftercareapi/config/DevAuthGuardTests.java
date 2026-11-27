package com.aftercare.aftercareapi.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.mock.env.MockEnvironment;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DevAuthGuardTests {

    private static final String SECRET = "local-dev-only-hs256-secret-0123456789abcdef";

    private static MockEnvironment env() {
        return new MockEnvironment().withProperty(DevAuthGuard.SECRET_PROPERTY, SECRET).withProperty("server.address", "127.0.0.1");
    }

    @Test
    void okCase() {
        MockEnvironment e = env();
        e.setActiveProfiles("local");
        assertDoesNotThrow(() -> DevAuthGuard.verify(e));
    }

    @Test
    void auth0IssuerSetFails() {
        assertThrows(IllegalStateException.class, () -> DevAuthGuard.verify(env().withProperty("AUTH0_ISSUER_URI", "https://x.auth0.com/")));
    }

    @Test
    void blankIssuerIsFine() {
        assertDoesNotThrow(() -> DevAuthGuard.verify(env().withProperty("AUTH0_ISSUER_URI", " ")));
    }

    @Test
    void deployedProfilesFail() {
        for (String p : new String[]{"prod", "staging", "qa", "dev"}) {
            MockEnvironment e = env();
            e.setActiveProfiles("local", p);
            assertThrows(IllegalStateException.class, () -> DevAuthGuard.verify(e));
        }
    }

    @Test
    void localCombinedWithAnEnvironmentProfileHasADedicatedMessage() {
        MockEnvironment e = env();
        e.setActiveProfiles("local", "dev");
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> DevAuthGuard.verify(e));
        assertEquals("Profile 'local' must not be combined with dev, qa, staging or prod", ex.getMessage());
    }

    private static void assertLoopbackRefused(MockEnvironment e) {
        e.setActiveProfiles("local");
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> DevAuthGuard.verify(e));
        assertEquals("Profile 'local' must bind to 127.0.0.1 or ::1 (server.address)", ex.getMessage());
    }

    @Test
    void theBindAddressMustBeALoopbackLiteral() {
        assertLoopbackRefused(new MockEnvironment().withProperty(DevAuthGuard.SECRET_PROPERTY, SECRET)); // missing
        for (String bad : new String[]{"", " ", "0.0.0.0", "::", "localhost", "example.com", "192.168.1.10", "10.0.0.1",
                "::ffff:192.168.0.1", "127.0.0.1.evil.com", "999.0.0.1"}) {
            assertLoopbackRefused(env().withProperty("server.address", bad));
        }
        for (String good : new String[]{"127.0.0.1", "127.1.2.3", "::1", "[::1]", "0:0:0:0:0:0:0:1"}) {
            MockEnvironment e = env().withProperty("server.address", good);
            e.setActiveProfiles("local");
            assertDoesNotThrow(() -> DevAuthGuard.verify(e), good);
        }
    }

    @Test
    void anEnvironmentVariableOverrideIsSeen() {
        // SERVER_ADDRESS=0.0.0.0 in the process environment wins over application-local.yml through relaxed binding
        StandardEnvironment e = new StandardEnvironment();
        e.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        e.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        e.getPropertySources().addFirst(new SystemEnvironmentPropertySource(
                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, Map.of("SERVER_ADDRESS", "0.0.0.0")));
        e.getPropertySources().addLast(new MapPropertySource("local-yml", Map.of(
                "server.address", "127.0.0.1", DevAuthGuard.SECRET_PROPERTY, SECRET)));
        e.setActiveProfiles("local");
        assertEquals("0.0.0.0", e.getProperty("server.address"));
        assertThrows(IllegalStateException.class, () -> DevAuthGuard.verify(e));
    }

    @Test
    void shortSecretFails() {
        assertThrows(IllegalStateException.class,
                () -> DevAuthGuard.verify(new MockEnvironment().withProperty(DevAuthGuard.SECRET_PROPERTY, "short")));
    }
}
