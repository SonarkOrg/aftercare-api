package com.aftercare.aftercareapi.config;

import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * Refuses to start dev auth next to a real Auth0 configuration, a deployed-environment profile, a short secret or a
 * bind address that is not a loopback literal (PRIV-A-19).
 */
public final class DevAuthGuard {

    public static final String SECRET_PROPERTY = "aftercare.dev-auth.secret";
    public static final String LOOPBACK_MESSAGE = "Profile 'local' must bind to 127.0.0.1 or ::1 (server.address)";

    private static final Pattern IPV4 = Pattern.compile("^(25[0-5]|2[0-4]\\d|1?\\d?\\d)(\\.(25[0-5]|2[0-4]\\d|1?\\d?\\d)){3}$");
    private static final Pattern IPV6 = Pattern.compile("^[0-9a-fA-F:]{2,39}$");

    private DevAuthGuard() {
    }

    public static void verify(Environment env) {
        String issuer = env.getProperty("AUTH0_ISSUER_URI");
        if (issuer != null && !issuer.isBlank()) {
            throw new IllegalStateException("Profile 'local' must not be used with AUTH0_ISSUER_URI set");
        }
        if (env.acceptsProfiles(Profiles.of("dev", "qa", "staging", "prod"))) {
            throw new IllegalStateException("Profile 'local' must not be combined with dev, qa, staging or prod");
        }
        String secret = env.getProperty(SECRET_PROPERTY);
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("aftercare.dev-auth.secret must be at least 32 bytes");
        }
        if (!isLoopbackLiteral(env.getProperty("server.address"))) {
            throw new IllegalStateException(LOOPBACK_MESSAGE);
        }
    }

    /** True only for an IP literal in 127.0.0.0/8 or ::1. A host name (even localhost), blank, 0.0.0.0 and :: are not. */
    public static boolean isLoopbackLiteral(String address) {
        if (address == null) {
            return false;
        }
        String a = address.trim();
        if (a.startsWith("[") && a.endsWith("]")) {
            a = a.substring(1, a.length() - 1);
        }
        if (!IPV4.matcher(a).matches() && !(a.contains(":") && IPV6.matcher(a).matches())) {
            return false; // never resolve a host name
        }
        try {
            return InetAddress.getByName(a).isLoopbackAddress();
        } catch (UnknownHostException e) {
            return false;
        }
    }
}
