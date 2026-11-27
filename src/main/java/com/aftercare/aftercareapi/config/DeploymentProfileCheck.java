package com.aftercare.aftercareapi.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;

/**
 * Refuses to start with no, several or an inconsistent set of environment profiles. Registered in
 * META-INF/spring.factories; runs after the config files are loaded and before any bean exists.
 * Messages never contain a property value.
 */
public class DeploymentProfileCheck implements EnvironmentPostProcessor, Ordered {

    static final String PGTEST = "pgtest";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment env, SpringApplication application) {
        verify(env);
    }

    public static void verify(ConfigurableEnvironment env) {
        boolean pgtest = env.acceptsProfiles(org.springframework.core.env.Profiles.of(PGTEST));
        if (pgtest && !env.acceptsProfiles(org.springframework.core.env.Profiles.of(DeploymentProfiles.TEST))) {
            throw new IllegalStateException("Profile 'pgtest' must be combined with 'test'");
        }
        String environment = DeploymentProfiles.environmentOf(env);
        if (!DeploymentProfiles.TEST.equals(environment)) {
            return;
        }
        String url = env.getProperty("spring.datasource.url");
        if (!pgtest && (url == null || !url.startsWith("jdbc:h2:"))) {
            throw new IllegalStateException("Profile 'test' is only for the H2 test database");
        }
        // review S7: 'test' turns every deployed guard off, so it must not be able to serve real staff or a real database
        if (!reservedIssuer(env)) {
            throw new IllegalStateException("Profile 'test' must not use a real token issuer "
                    + "(spring.security.oauth2.resourceserver.jwt.issuer-uri must be blank or a .invalid host)");
        }
        if (pgtest && !loopbackDatabase(url) && !"true".equalsIgnoreCase(env.getProperty("AFTERCARE_CI", "").trim())) {
            throw new IllegalStateException("Profile 'pgtest' needs a loopback database host, or AFTERCARE_CI=true on a CI runner");
        }
    }

    private static boolean reservedIssuer(ConfigurableEnvironment env) {
        String issuer;
        try {
            issuer = env.getProperty("spring.security.oauth2.resourceserver.jwt.issuer-uri");
        } catch (IllegalArgumentException unresolvable) {
            return false;
        }
        if (issuer == null || issuer.isBlank()) {
            return true;
        }
        try {
            String host = java.net.URI.create(issuer.trim()).getHost();
            return host != null && host.toLowerCase(java.util.Locale.ROOT).endsWith(".invalid");
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** jdbc:postgresql://host[:port]/db with host localhost, 127.x or ::1; a multi-host or unparsable URL is not loopback. */
    static boolean loopbackDatabase(String url) {
        if (url == null || !url.startsWith("jdbc:")) {
            return false;
        }
        try {
            String host = java.net.URI.create(url.substring("jdbc:".length())).getHost();
            if (host == null) {
                return false;
            }
            String h = host.toLowerCase(java.util.Locale.ROOT);
            return h.equals("localhost") || h.equals("[::1]") || h.equals("::1") || h.matches("127(\\.\\d{1,3}){3}");
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
