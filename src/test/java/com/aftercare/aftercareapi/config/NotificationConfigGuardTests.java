package com.aftercare.aftercareapi.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.junit.jupiter.api.Assertions.*;

class NotificationConfigGuardTests {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(PropertiesConfig.class, NotificationConfigGuard.class)
            .withInitializer(ctx -> ctx.getEnvironment().setActiveProfiles("test"));

    private ApplicationContextRunner in(String profile) {
        return runner.withInitializer(ctx -> ctx.getEnvironment().setActiveProfiles(profile));
    }

    private static Throwable root(Throwable t) {
        while (t.getCause() != null) {
            t = t.getCause();
        }
        return t;
    }

    private void fails(String expected, String... props) {
        runner.withPropertyValues(props).run(ctx -> {
            assertNotNull(ctx.getStartupFailure(), "expected startup to fail: " + String.join(",", props));
            String msg = root(ctx.getStartupFailure()).getMessage();
            assertTrue(msg.contains(expected), msg);
            for (String p : props) {
                String value = p.substring(p.indexOf('=') + 1);
                if (value.length() > 6 && !value.startsWith("http") && !value.equals("twilio")) {
                    assertFalse(msg.contains(value), "message must not echo configuration values: " + msg);
                }
            }
        });
    }

    private void starts(String... props) {
        runner.withPropertyValues(props).run(ctx -> assertNull(ctx.getStartupFailure(),
                ctx.getStartupFailure() == null ? "" : root(ctx.getStartupFailure()).getMessage()));
    }

    @Test
    void logProvidersNeedNothing() {
        starts();
        starts("aftercare.frontend-base-url=");
        starts("aftercare.notifications.email.provider=log", "aftercare.notifications.sms.provider=log", "aftercare.frontend-base-url=http://whatever");
    }

    @Test
    void smtpNeedsAHostAndAFromAddress() {
        fails("SMTP_HOST", "aftercare.notifications.email.provider=smtp", "aftercare.notifications.email.from=Clinic <a@b.ca>",
                "aftercare.frontend-base-url=https://app.example.ca");
        fails("SMTP_HOST", "aftercare.notifications.email.provider=smtp", "spring.mail.host=", "aftercare.notifications.email.from=a@b.ca",
                "aftercare.frontend-base-url=https://app.example.ca");
        fails("EMAIL_FROM", "aftercare.notifications.email.provider=smtp", "spring.mail.host=smtp.example.ca",
                "aftercare.frontend-base-url=https://app.example.ca");
        starts("aftercare.notifications.email.provider=smtp", "spring.mail.host=smtp.example.ca",
                "aftercare.notifications.email.from=Clinic <a@b.ca>", "aftercare.frontend-base-url=https://app.example.ca");
    }

    @Test
    void twilioNeedsAllCredentialsAndAnE164Number() {
        String https = "aftercare.frontend-base-url=https://app.example.ca";
        fails("TWILIO", "aftercare.notifications.sms.provider=twilio", "aftercare.notifications.sms.twilio.account-sid=ACabc",
                "aftercare.notifications.sms.twilio.from-number=+15145550100", https);
        fails("TWILIO", "aftercare.notifications.sms.provider=twilio", "aftercare.notifications.sms.twilio.auth-token=tok",
                "aftercare.notifications.sms.twilio.from-number=+15145550100", https);
        fails("E.164", "aftercare.notifications.sms.provider=twilio", "aftercare.notifications.sms.twilio.account-sid=ACabc",
                "aftercare.notifications.sms.twilio.auth-token=tok", "aftercare.notifications.sms.twilio.from-number=514-555-0100", https);
        fails("E.164", "aftercare.notifications.sms.provider=twilio", "aftercare.notifications.sms.twilio.account-sid=ACabc",
                "aftercare.notifications.sms.twilio.auth-token=tok", "aftercare.notifications.sms.twilio.from-number=+0123456789", https);
        starts("aftercare.notifications.sms.provider=twilio", "aftercare.notifications.sms.twilio.account-sid=ACabc",
                "aftercare.notifications.sms.twilio.auth-token=tok", "aftercare.notifications.sms.twilio.from-number=+15145550100", https);
    }

    @Test
    void aRealProviderNeedsAnHttpsFrontendUrl() {
        String smtp = "aftercare.notifications.email.provider=smtp";
        String host = "spring.mail.host=smtp.example.ca";
        String from = "aftercare.notifications.email.from=a@b.ca";
        fails("FRONTEND_BASE_URL", smtp, host, from);
        fails("FRONTEND_BASE_URL", smtp, host, from, "aftercare.frontend-base-url=");
        fails("FRONTEND_BASE_URL", smtp, host, from, "aftercare.frontend-base-url=http://app.example.ca");
        fails("FRONTEND_BASE_URL", smtp, host, from, "aftercare.frontend-base-url=http://localhost:4200");
    }

    @Test
    void localhostIsAllowedInTheLocalProfileOnly() {
        runner.withInitializer(ctx -> ctx.getEnvironment().setActiveProfiles("local"))
                .withPropertyValues("aftercare.notifications.email.provider=smtp", "spring.mail.host=localhost",
                        "aftercare.notifications.email.from=a@b.ca", "aftercare.frontend-base-url=http://localhost:4200")
                .run(ctx -> assertNull(ctx.getStartupFailure()));
        runner.withInitializer(ctx -> ctx.getEnvironment().setActiveProfiles("local"))
                .withPropertyValues("aftercare.notifications.email.provider=smtp", "spring.mail.host=localhost",
                        "aftercare.notifications.email.from=a@b.ca", "aftercare.frontend-base-url=http://app.example.ca")
                .run(ctx -> assertNotNull(ctx.getStartupFailure()));
    }

    @Test
    void unknownProvidersAreRejected() {
        fails("email.provider", "aftercare.notifications.email.provider=sendgrid");
        fails("sms.provider", "aftercare.notifications.sms.provider=vonage");
    }

    private static final String SMTP = "aftercare.notifications.email.provider=smtp";
    private static final String HOST = "spring.mail.host=smtp.example.ca";
    private static final String FROM = "aftercare.notifications.email.from=a@b.ca";
    private static final String HTTPS = "aftercare.frontend-base-url=https://app.example.ca";
    private static final String SMS_OFF = "aftercare.notifications.sms.provider=off";
    private static final String P = "spring.mail.properties.mail.smtp.";

    private void failsIn(String profile, String expected, String... props) {
        in(profile).withPropertyValues(props).run(ctx -> {
            assertNotNull(ctx.getStartupFailure(), profile + " " + String.join(",", props));
            String msg = root(ctx.getStartupFailure()).getMessage();
            assertTrue(msg.contains(expected), msg);
            assertFalse(msg.contains("smtp.example.ca") || msg.contains("a@b.ca"), "no host or address in: " + msg);
        });
    }

    private void startsIn(String profile, String... props) {
        in(profile).withPropertyValues(props).run(ctx -> assertNull(ctx.getStartupFailure(),
                ctx.getStartupFailure() == null ? "" : root(ctx.getStartupFailure()).getMessage()));
    }

    // ---- PRIV-A-46

    @Test
    void smtpMustUseTlsInDeployedProfiles() {
        for (String profile : new String[]{"prod", "qa", "staging", "dev"}) {
            failsIn(profile, "SMTP must use TLS outside local and test", SMTP, HOST, FROM, HTTPS, SMS_OFF, P + "starttls.enable=false",
                    P + "starttls.required=false", P + "ssl.checkserveridentity=true");
            failsIn(profile, "SMTP must use TLS outside local and test", SMTP, HOST, FROM, HTTPS, SMS_OFF, P + "starttls.enable=true",
                    P + "starttls.required=false", P + "ssl.checkserveridentity=true");
            failsIn(profile, "SMTP must use TLS outside local and test", SMTP, HOST, FROM, HTTPS, SMS_OFF, P + "starttls.enable=false",
                    P + "starttls.required=true", P + "ssl.checkserveridentity=true");
        }
        // what an unset SMTP_STARTTLS=false gives through application.yml
        failsIn("prod", "SMTP_STARTTLS=true", SMTP, HOST, FROM, HTTPS, SMS_OFF, P + "starttls.enable=false", P + "starttls.required=false");
        startsIn("prod", SMTP, HOST, FROM, HTTPS, SMS_OFF, P + "starttls.enable=true", P + "starttls.required=true", P + "ssl.checkserveridentity=true");
    }

    @Test
    void implicitTlsReplacesStarttls() {
        startsIn("prod", SMTP, HOST, FROM, HTTPS, SMS_OFF, P + "starttls.enable=false", P + "starttls.required=false", P + "ssl.enable=true",
                P + "ssl.checkserveridentity=true");
    }

    @Test
    void serverIdentityCheckingMustStayOn() {
        failsIn("prod", "SMTP server identity checking must stay on", SMTP, HOST, FROM, HTTPS, SMS_OFF, P + "starttls.enable=true",
                P + "starttls.required=true", P + "ssl.checkserveridentity=false");
        failsIn("prod", "SMTP server identity checking must stay on", SMTP, HOST, FROM, HTTPS, SMS_OFF, P + "starttls.enable=true",
                P + "starttls.required=true");
        failsIn("staging", "SMTP server identity checking must stay on", SMTP, HOST, FROM, HTTPS, SMS_OFF, P + "ssl.enable=true",
                P + "ssl.checkserveridentity=false");
    }

    /** Review S1: a higher-priority bracket key binds into MailProperties although getProperty still sees the yml value. */
    private void failsWithOverride(String expected, String key, String value) {
        in("prod").withPropertyValues(SMTP, HOST, FROM, HTTPS, SMS_OFF, P + "starttls.enable=true", P + "starttls.required=true",
                        P + "ssl.checkserveridentity=true")
                .withInitializer(ctx -> ctx.getEnvironment().getPropertySources().addFirst(
                        new org.springframework.core.env.MapPropertySource("zz-override", java.util.Map.of(key, value))))
                .run(ctx -> {
                    assertNotNull(ctx.getStartupFailure(), key);
                    assertTrue(root(ctx.getStartupFailure()).getMessage().contains(expected), root(ctx.getStartupFailure()).getMessage());
                });
    }

    @Test
    void aBracketKeyCannotTurnTlsOffBehindTheYmlValue() {
        failsWithOverride("SMTP must use TLS", "spring.mail.properties[mail.smtp.starttls.required]", "false");
        failsWithOverride("server identity checking", "spring.mail.properties[mail.smtp.ssl.checkserveridentity]", "false");
    }

    @Test
    void trustAllCustomSocketFactoriesAndOtherProtocolsAreRefused() {
        String[] ok = {SMTP, HOST, FROM, HTTPS, SMS_OFF, P + "starttls.enable=true", P + "starttls.required=true",
                P + "ssl.checkserveridentity=true"};
        failsWithOverride("ssl.trust=*", "spring.mail.properties[mail.smtp.ssl.trust]", "*");
        failsWithOverride("ssl.trust=*", "spring.mail.properties[mail.smtps.ssl.trust]", "smtp.example.ca *");
        failsWithOverride("socket factory", "spring.mail.properties[mail.smtp.ssl.socketFactory.class]", "zz.Fake");
        failsWithOverride("smtp or smtps", "spring.mail.protocol", "lmtp");
        startsIn("prod", concat(ok, P + "ssl.trust=smtp.example.ca"));
        // smtps is implicit TLS but reads mail.smtps.*: its identity check must be on too
        failsIn("prod", "server identity checking", concat(ok, "spring.mail.protocol=smtps"));
        startsIn("prod", concat(ok, "spring.mail.protocol=smtps", "spring.mail.properties.mail.smtps.ssl.checkserveridentity=true"));
    }

    private static String[] concat(String[] a, String... b) {
        String[] out = java.util.Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    @Test
    void localAndTestMayTurnSmtpTlsOff() {
        startsIn("local", SMTP, HOST, FROM, "aftercare.frontend-base-url=http://localhost:4200", SMS_OFF, P + "starttls.enable=false",
                P + "starttls.required=false", P + "ssl.checkserveridentity=false");
        startsIn("test", SMTP, HOST, FROM, HTTPS, SMS_OFF, P + "starttls.enable=false", P + "starttls.required=false");
    }

    @Test
    void theTlsRuleDoesNotFireForOtherProviders() {
        startsIn("prod", "aftercare.notifications.email.provider=off", "aftercare.notifications.sms.provider=off");
    }

    // ---- PRIV-A-49

    @Test
    void logProvidersAreRefusedInQaStagingAndProd() {
        for (String profile : new String[]{"prod", "qa", "staging"}) {
            failsIn(profile, "EMAIL_PROVIDER=log only pretends to send; outside local, test and dev use smtp or off");
            failsIn(profile, "SMS_PROVIDER=log only pretends to send; outside local, test and dev use twilio or off",
                    SMTP, HOST, FROM, HTTPS, P + "starttls.enable=true", P + "starttls.required=true", P + "ssl.checkserveridentity=true");
            failsIn(profile, "EMAIL_PROVIDER=log only pretends to send", "aftercare.notifications.sms.provider=off");
            failsIn(profile, "SMS_PROVIDER=log only pretends to send", "aftercare.notifications.email.provider=off");
        }
    }

    @Test
    void logProvidersStayAcceptableInLocalTestAndDev() {
        startsIn("dev");
        startsIn("local");
        startsIn("test");
    }

    @Test
    void offNeedsNoFrontendUrlAndIsAccepted() {
        startsIn("prod", "aftercare.notifications.email.provider=off", "aftercare.notifications.sms.provider=off",
                "aftercare.frontend-base-url=");
        startsIn("prod", "aftercare.notifications.email.provider=OFF", "aftercare.notifications.sms.provider=off");
    }

    @Test
    void aRealProviderBesideAnOffChannelStillNeedsHttpsAndItsCredentials() {
        failsIn("prod", "FRONTEND_BASE_URL", SMTP, HOST, FROM, "aftercare.notifications.sms.provider=off", P + "starttls.enable=true",
                P + "starttls.required=true", P + "ssl.checkserveridentity=true");
    }

    @Test
    void unknownValuesNameOff() {
        fails("(expected log, smtp or off)", "aftercare.notifications.email.provider=sendgrid");
        fails("(expected log, twilio or off)", "aftercare.notifications.sms.provider=vonage");
    }

    @Test
    void propertyRecordsNeverPrintCredentials() {
        runner.withPropertyValues("aftercare.notifications.sms.twilio.auth-token=SuperSecretToken",
                "aftercare.notifications.sms.twilio.account-sid=ACsecretsid", "aftercare.notifications.email.from=boss@clinic.example")
                .run(ctx -> {
                    String shown = ctx.getBean(NotificationProperties.class).toString();
                    assertFalse(shown.contains("SuperSecretToken"));
                    assertFalse(shown.contains("ACsecretsid"));
                    assertFalse(shown.contains("boss@clinic.example"));
                });
    }
}
