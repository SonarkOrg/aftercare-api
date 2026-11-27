package com.aftercare.aftercareapi.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DeploymentProfileCheckTests {

    private static final String PG = "jdbc:postgresql://db.invalid/x?password=zz-secret";

    private static StandardEnvironment env(String url, String... profiles) {
        StandardEnvironment e = new StandardEnvironment();
        e.setActiveProfiles(profiles);
        if (url != null) {
            e.getPropertySources().addFirst(new MapPropertySource("t", Map.of("spring.datasource.url", url)));
        }
        return e;
    }

    @Test
    void noProfileFails() {
        assertThatThrownBy(() -> DeploymentProfileCheck.verify(env(PG)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Set SPRING_PROFILES_ACTIVE to exactly one of local, test, dev, qa, staging, prod");
    }

    @Test
    void oneEnvironmentProfileIsAccepted() {
        assertThatCode(() -> DeploymentProfileCheck.verify(env(PG, "local"))).doesNotThrowAnyException();
        assertThatCode(() -> DeploymentProfileCheck.verify(env(PG, "prod"))).doesNotThrowAnyException();
        assertThatCode(() -> DeploymentProfileCheck.verify(env(PG, "prod", "deployed"))).doesNotThrowAnyException();
    }

    @Test
    void severalEnvironmentProfilesFail() {
        assertThatThrownBy(() -> DeploymentProfileCheck.verify(env(PG, "local", "prod")))
                .hasMessage("Profiles local, test, dev, qa, staging and prod are mutually exclusive");
    }

    @Test
    void testProfileNeedsH2UnlessPgtest() {
        assertThatThrownBy(() -> DeploymentProfileCheck.verify(env(PG, "test")))
                .hasMessage("Profile 'test' is only for the H2 test database")
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain("zz-secret").doesNotContain("jdbc:"));
        assertThatCode(() -> DeploymentProfileCheck.verify(env("jdbc:h2:mem:x", "test"))).doesNotThrowAnyException();
        assertThatCode(() -> DeploymentProfileCheck.verify(env(LOOPBACK_PG, "test", "pgtest"))).doesNotThrowAnyException();
    }

    private static final String LOOPBACK_PG = "jdbc:postgresql://localhost:5432/zz_test?password=zz-secret";

    private static StandardEnvironment with(StandardEnvironment e, String key, String value) {
        e.getPropertySources().addFirst(new MapPropertySource("t-" + key, Map.of(key, value)));
        return e;
    }

    /** Review S7: test,pgtest switches every deployed guard off, so it is held to a loopback database or a CI runner. */
    @Test
    void pgtestNeedsALoopbackDatabaseOrACiMarker() {
        for (String ok : new String[]{LOOPBACK_PG, "jdbc:postgresql://127.0.0.1/x", "jdbc:postgresql://[::1]:5432/x"}) {
            assertThatCode(() -> DeploymentProfileCheck.verify(env(ok, "test", "pgtest"))).doesNotThrowAnyException();
        }
        for (String bad : new String[]{PG, "jdbc:postgresql://db.example.ca:5432/x", "jdbc:postgresql://127.0.0.1,db.invalid/x",
                "jdbc:postgresql://localhost.example.ca/x"}) {
            assertThatThrownBy(() -> DeploymentProfileCheck.verify(env(bad, "test", "pgtest")))
                    .hasMessage("Profile 'pgtest' needs a loopback database host, or AFTERCARE_CI=true on a CI runner")
                    .satisfies(e -> assertThat(e.getMessage()).doesNotContain("zz-secret").doesNotContain("jdbc:"));
        }
        assertThatCode(() -> DeploymentProfileCheck.verify(with(env(PG, "test", "pgtest"), "AFTERCARE_CI", "true")))
                .doesNotThrowAnyException();
    }

    @Test
    void testRefusesARealTokenIssuer() {
        String key = "spring.security.oauth2.resourceserver.jwt.issuer-uri";
        assertThatCode(() -> DeploymentProfileCheck.verify(with(env("jdbc:h2:mem:x", "test"), key, "https://test-issuer.invalid/")))
                .doesNotThrowAnyException();
        assertThatCode(() -> DeploymentProfileCheck.verify(with(env("jdbc:h2:mem:x", "test"), key, " ")))
                .doesNotThrowAnyException();
        for (String real : new String[]{"https://zz-tenant.ca.auth0.com/", "https://invalid.example.ca/", "not a uri"}) {
            assertThatThrownBy(() -> DeploymentProfileCheck.verify(with(env("jdbc:h2:mem:x", "test"), key, real)))
                    .hasMessageContaining("Profile 'test' must not use a real token issuer")
                    .satisfies(e -> assertThat(e.getMessage()).doesNotContain("zz-tenant"));
            assertThatThrownBy(() -> DeploymentProfileCheck.verify(with(env(LOOPBACK_PG, "test", "pgtest"), key, real)))
                    .hasMessageContaining("must not use a real token issuer");
        }
        // other profiles are untouched by this rule
        assertThatCode(() -> DeploymentProfileCheck.verify(with(env(PG, "prod"), key, "https://zz-tenant.ca.auth0.com/")))
                .doesNotThrowAnyException();
    }

    @Test
    void pgtestAloneFails() {
        assertThatThrownBy(() -> DeploymentProfileCheck.verify(env(PG, "pgtest")))
                .hasMessage("Profile 'pgtest' must be combined with 'test'");
        assertThatThrownBy(() -> DeploymentProfileCheck.verify(env(PG, "prod", "pgtest")))
                .hasMessage("Profile 'pgtest' must be combined with 'test'");
    }

    @Test
    void helperAnswers() {
        assertThat(DeploymentProfiles.isDeployed(env(null, "prod"))).isTrue();
        assertThat(DeploymentProfiles.isDeployed(env(null, "dev"))).isTrue();
        assertThat(DeploymentProfiles.isDeployed(env(null, "local"))).isFalse();
        assertThat(DeploymentProfiles.isDeployed(env(null, "test"))).isFalse();
        assertThat(DeploymentProfiles.allowsLogProviders(env(null, "dev"))).isTrue();
        assertThat(DeploymentProfiles.allowsLogProviders(env(null, "test"))).isTrue();
        assertThat(DeploymentProfiles.allowsLogProviders(env(null, "qa"))).isFalse();
        assertThat(DeploymentProfiles.allowsLogProviders(env(null, "prod"))).isFalse();
        assertThat(DeploymentProfiles.environmentOf(env(null, "staging", "deployed"))).isEqualTo("staging");
    }
}
