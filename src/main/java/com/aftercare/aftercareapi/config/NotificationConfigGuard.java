package com.aftercare.aftercareapi.config;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Fails startup (with a message that never contains a secret) when a real provider is selected without what it needs,
 * so a misconfiguration is caught at boot rather than at 18:00 when reminders go out.
 */
@Component
public class NotificationConfigGuard implements InitializingBean {

    private static final Pattern E164 = Pattern.compile("^\\+[1-9]\\d{7,14}$");

    private final NotificationProperties props;
    private final Environment env;
    private final String frontendBaseUrl;

    public NotificationConfigGuard(NotificationProperties props, Environment env,
                                   @Value("${aftercare.frontend-base-url:}") String frontendBaseUrl) {
        this.props = props;
        this.env = env;
        this.frontendBaseUrl = frontendBaseUrl == null ? "" : frontendBaseUrl.trim();
    }

    @Override
    public void afterPropertiesSet() {
        String email = lower(props.email().provider());
        String sms = lower(props.sms().provider());
        if (!email.equals("log") && !email.equals("smtp") && !email.equals("off")) {
            throw new IllegalStateException("Unknown aftercare.notifications.email.provider (expected log, smtp or off)");
        }
        if (!sms.equals("log") && !sms.equals("twilio") && !sms.equals("off")) {
            throw new IllegalStateException("Unknown aftercare.notifications.sms.provider (expected log, twilio or off)");
        }
        // PRIV-A-49: the log providers mark a message SENT while nothing leaves the server.
        if (!DeploymentProfiles.allowsLogProviders(env)) {
            if (email.equals("log")) {
                throw new IllegalStateException(
                        "EMAIL_PROVIDER=log only pretends to send; outside local, test and dev use smtp or off");
            }
            if (sms.equals("log")) {
                throw new IllegalStateException(
                        "SMS_PROVIDER=log only pretends to send; outside local, test and dev use twilio or off");
            }
        }
        if (email.equals("smtp")) {
            if (blank(env.getProperty("spring.mail.host"))) {
                throw new IllegalStateException("EMAIL_PROVIDER=smtp requires SMTP_HOST (spring.mail.host)");
            }
            if (blank(props.email().from())) {
                throw new IllegalStateException("EMAIL_PROVIDER=smtp requires EMAIL_FROM");
            }
            verifySmtpTls();
        }
        if (sms.equals("twilio")) {
            NotificationProperties.Twilio t = props.sms().twilio();
            if (blank(t.accountSid()) || blank(t.authToken()) || blank(t.fromNumber())) {
                throw new IllegalStateException(
                        "SMS_PROVIDER=twilio requires TWILIO_ACCOUNT_SID, TWILIO_AUTH_TOKEN and TWILIO_FROM_NUMBER");
            }
            if (!E164.matcher(t.fromNumber().trim()).matches()) {
                throw new IllegalStateException("TWILIO_FROM_NUMBER must be in E.164 format (for example +15145550100)");
            }
        }
        if (email.equals("smtp") || sms.equals("twilio")) {
            boolean localhost = env.acceptsProfiles(Profiles.of("local")) && frontendBaseUrl.startsWith("http://localhost");
            if (blank(frontendBaseUrl) || (!frontendBaseUrl.startsWith("https://") && !localhost)) {
                throw new IllegalStateException(
                        "A real notification provider requires FRONTEND_BASE_URL starting with https://");
            }
        }
    }

    /**
     * PRIV-A-46: outside local and test the SMTP connection must be encrypted and the server identity checked.
     * Reads {@code spring.mail.properties} through the Binder, exactly as {@code MailProperties} receives it, so a
     * bracket key ({@code spring.mail.properties[mail.smtp.starttls.required]=false}) cannot hide behind the yml value.
     */
    private void verifySmtpTls() {
        if (!DeploymentProfiles.isDeployed(env)) {
            return;
        }
        Binder binder = Binder.get(env);
        String protocol = lower(binder.bind("spring.mail.protocol", String.class).orElse("smtp"));
        if (!protocol.equals("smtp") && !protocol.equals("smtps")) {
            throw new IllegalStateException("spring.mail.protocol must be smtp or smtps outside local and test");
        }
        Map<String, String> mail = binder.bind("spring.mail.properties", Bindable.mapOf(String.class, String.class))
                .orElse(Map.of());
        for (Map.Entry<String, String> e : mail.entrySet()) {
            String key = e.getKey().toLowerCase(Locale.ROOT);
            if ((key.startsWith("mail.smtp.") || key.startsWith("mail.smtps.")) && key.contains("socketfactory")) {
                throw new IllegalStateException("A custom SMTP socket factory is not allowed outside local and test");
            }
        }
        for (String p : new String[]{"mail.smtp.", "mail.smtps."}) {
            String trust = mail.get(p + "ssl.trust");
            if (trust != null && java.util.Arrays.asList(trust.trim().split("\\s+")).contains("*")) {
                throw new IllegalStateException("SMTP must not trust every certificate (ssl.trust=*)");
            }
        }
        String prefix = "mail." + protocol + ".";
        boolean implicitTls = protocol.equals("smtps") || bool(mail, prefix + "ssl.enable");
        if (!implicitTls && !(bool(mail, prefix + "starttls.enable") && bool(mail, prefix + "starttls.required"))) {
            throw new IllegalStateException("SMTP must use TLS outside local and test: keep SMTP_STARTTLS=true (port 587) "
                    + "or set SMTP_IMPLICIT_TLS=true (port 465)");
        }
        if (!bool(mail, prefix + "ssl.checkserveridentity")) {
            throw new IllegalStateException("SMTP server identity checking must stay on");
        }
    }

    private static boolean bool(Map<String, String> mail, String key) {
        return "true".equalsIgnoreCase(lower(mail.get(key)));
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private static String lower(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }
}
