package com.aftercare.aftercareapi.config;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.env.MockEnvironment;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AccessLogStartupCheckTests {

    private static MockEnvironment env(String profile, String... props) {
        MockEnvironment e = new MockEnvironment();
        e.setActiveProfiles(profile);
        for (String p : props) {
            e.setProperty(p.substring(0, p.indexOf('=')), p.substring(p.indexOf('=') + 1));
        }
        return e;
    }

    private static List<ILoggingEvent> warnings(MockEnvironment e) {
        Logger logger = (Logger) LoggerFactory.getLogger(AccessLogStartupCheck.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            AccessLogStartupCheck.check(e);
            return appender.list.stream().filter(x -> x.getLevel() == Level.WARN).toList();
        } finally {
            logger.detachAppender(appender);
        }
    }

    private static final String ON = "server.tomcat.accesslog.enabled=true";

    @Test
    void silentWhenTheAccessLogIsOffOrHasNoPath() {
        assertEquals(0, warnings(env("prod")).size());
        assertEquals(0, warnings(env("prod", "server.tomcat.accesslog.enabled=false", "server.tomcat.accesslog.pattern=%r")).size());
        assertEquals(0, warnings(env("prod", ON, "server.tomcat.accesslog.pattern=%h %t %s %b")).size());
    }

    @Test
    void deployedProfilesRefuseAPathRecordingLogUnlessAcknowledged() {
        for (String profile : new String[]{"prod", "qa", "staging", "dev"}) {
            for (String pattern : new String[]{"%r", "%h %U", "%h %q", "common", "combined", "%h %{Referer}i", "%h %{referer}i"}) {
                IllegalStateException ex = assertThrows(IllegalStateException.class,
                        () -> AccessLogStartupCheck.check(env(profile, ON, "server.tomcat.accesslog.pattern=" + pattern)), profile + " " + pattern);
                assertFalse(ex.getMessage().contains(pattern + " "), "no configured value in the message");
            }
            assertThrows(IllegalStateException.class, () -> AccessLogStartupCheck.check(env(profile, ON)), "default pattern is common");
            MockEnvironment ack = env(profile, ON, "server.tomcat.accesslog.pattern=%r", "aftercare.security.allow-path-access-log=true");
            assertEquals(1, warnings(ack).size(), "acknowledged: starts with one WARN");
        }
    }

    @Test
    void localAndTestOnlyWarn() {
        assertEquals(1, warnings(env("local", ON, "server.tomcat.accesslog.pattern=%r")).size());
        assertEquals(1, warnings(env("test", ON)).size());
    }
}
