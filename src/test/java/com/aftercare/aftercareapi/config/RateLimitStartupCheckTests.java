package com.aftercare.aftercareapi.config;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.aftercare.aftercareapi.config.security.RateLimitStartupCheck;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.env.MockEnvironment;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RateLimitStartupCheckTests {

    private static RateLimitProperties props(boolean enabled, List<String> proxies) {
        return props(enabled, proxies, false);
    }

    private static RateLimitProperties props(boolean enabled, List<String> proxies, boolean directExposure) {
        return new RateLimitProperties(enabled, proxies, directExposure, 10000, null, null, null);
    }

    private static MockEnvironment in(String profile) {
        MockEnvironment e = new MockEnvironment();
        e.setActiveProfiles(profile);
        return e;
    }

    private static void refuses(String expected, RateLimitProperties p, MockEnvironment env) {
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> RateLimitStartupCheck.check(p, env));
        assertEquals(expected, ex.getMessage());
    }

    private static final String NO_PROXY = "RATE_LIMIT_TRUSTED_PROXIES is empty: list the reverse proxy addresses, or set "
            + "RATE_LIMIT_DIRECT_EXPOSURE=true if clients reach the API directly";

    private static List<ILoggingEvent> warnings(RateLimitProperties p, MockEnvironment env) {
        Logger logger = (Logger) LoggerFactory.getLogger(RateLimitStartupCheck.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            RateLimitStartupCheck.check(p, env);
            return appender.list.stream().filter(e -> e.getLevel() == Level.WARN).toList();
        } finally {
            logger.detachAppender(appender);
        }
    }

    @Test
    void warnsWhenEnabledOutsideLocalWithoutTrustedProxies() {
        assertEquals(1, warnings(props(true, List.of()), in("test")).size());
        assertEquals(1, warnings(props(true, List.of()), new MockEnvironment()).size(), "no profile at all");
    }

    @Test
    void deployedProfilesRefuseAnEmptyProxyListUnlessDirectExposureIsDeclared() {
        for (String profile : new String[]{"prod", "qa", "staging", "dev"}) {
            refuses(NO_PROXY, props(true, List.of()), in(profile));
            assertDoesNotThrow(() -> RateLimitStartupCheck.check(props(true, List.of(), true), in(profile)));
            assertDoesNotThrow(() -> RateLimitStartupCheck.check(props(true, List.of("10.0.0.0/8")), in(profile)));
            assertDoesNotThrow(() -> RateLimitStartupCheck.check(props(true, List.of("10.0.0.5", "fd00:1234::/32", "::1")), in(profile)));
        }
    }

    @Test
    void deployedProfilesRefuseDisabledLimits() {
        for (String profile : new String[]{"prod", "qa", "staging", "dev"}) {
            refuses("Public endpoints must be rate-limited outside local and test (RATE_LIMIT_ENABLED=false)",
                    props(false, List.of("10.0.0.0/8")), in(profile));
        }
    }

    @Test
    void deployedProfilesRefuseAnInvalidProxyEntryWithoutEchoingIt() {
        for (String bad : new String[]{"not-an-ip", "10.0.0.0/99", "999.1.1.1", "abcd", "example.com", "10.0.0.0/"}) {
            IllegalStateException ex = assertThrows(IllegalStateException.class,
                    () -> RateLimitStartupCheck.check(props(true, List.of("10.0.0.1", bad)), in("prod")), bad);
            assertEquals("RATE_LIMIT_TRUSTED_PROXIES contains an invalid address or CIDR", ex.getMessage());
            assertFalse(ex.getMessage().contains(bad));
        }
    }

    @Test
    void trustingEveryAddressIsRefusedEverywhereAndWideRangesInDeployedProfiles() {
        for (String profile : new String[]{"prod", "dev", "local", "test"}) {
            for (String all : new String[]{"0.0.0.0/0", "::/0"}) {
                IllegalStateException ex = assertThrows(IllegalStateException.class,
                        () -> RateLimitStartupCheck.check(props(true, List.of("10.0.0.1", all)), in(profile)), profile + all);
                assertEquals("RATE_LIMIT_TRUSTED_PROXIES must not trust every address (/0)", ex.getMessage());
            }
        }
        for (String wide : new String[]{"0.0.0.0/1", "10.0.0.0/7", "2000::/3", "fd00::/8", "2001:db8::/31"}) {
            IllegalStateException ex = assertThrows(IllegalStateException.class,
                    () -> RateLimitStartupCheck.check(props(true, List.of(wide)), in("prod")), wide);
            assertTrue(ex.getMessage().contains("wider than /8"), ex.getMessage());
            assertFalse(ex.getMessage().contains(wide));
        }
        assertDoesNotThrow(() -> RateLimitStartupCheck.check(props(true, List.of("10.0.0.0/8", "2001:db8::/32")), in("prod")));
        assertDoesNotThrow(() -> RateLimitStartupCheck.check(props(true, List.of("10.0.0.0/7")), in("local")));
    }

    @Test
    void deployedProfilesRefuseMoreThanOneInstance() {
        MockEnvironment prod = in("prod").withProperty("aftercare.deployment.instances", "2");
        refuses("Rate limits are kept in memory per instance: run one instance per clinic (docs/deployment/per-clinic-model.md)",
                props(true, List.of("10.0.0.0/8")), prod);
        assertDoesNotThrow(() -> RateLimitStartupCheck.check(props(true, List.of("10.0.0.0/8")),
                in("prod").withProperty("aftercare.deployment.instances", "1")));
        // a declaration only matters when deployed
        assertDoesNotThrow(() -> RateLimitStartupCheck.check(props(true, List.of()), in("local").withProperty("aftercare.deployment.instances", "3")));
    }

    @Test
    void localAndTestKeepTheirBehaviour() {
        assertTrue(warnings(props(false, List.of()), in("test")).isEmpty());
        assertDoesNotThrow(() -> RateLimitStartupCheck.check(props(false, List.of()), in("test")));
        assertDoesNotThrow(() -> RateLimitStartupCheck.check(props(true, List.of()), in("local")));
        assertTrue(warnings(props(true, List.of()), in("local")).isEmpty(), "no WARN in local");
    }

    @Test
    void quietForLocalDisabledOrConfiguredProxies() {
        assertTrue(warnings(props(true, List.of()), in("local")).isEmpty());
        assertTrue(warnings(props(false, List.of()), in("test")).isEmpty());
        assertTrue(warnings(props(true, List.of("10.0.0.0/8")), in("prod")).isEmpty());
    }
}
