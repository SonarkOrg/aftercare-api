package com.aftercare.aftercareapi.config.security;

import com.aftercare.aftercareapi.config.DeploymentProfiles;
import com.aftercare.aftercareapi.config.RateLimitProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.security.web.util.matcher.IpAddressMatcher;

import java.util.regex.Pattern;

/**
 * Startup rules for the public rate limits (PRIV-A-21). Outside local and test (dev, qa, staging, prod) the check
 * throws: limits cannot be switched off, a reverse proxy must be declared through
 * {@code aftercare.rate-limit.trusted-proxies} (or direct exposure declared), and only one instance may run because
 * the buckets live in memory. Messages never contain the configured addresses. In local and test the previous
 * behaviour is kept: a warning outside local when proxies are empty, nothing otherwise.
 */
public final class RateLimitStartupCheck {

    private static final Logger log = LoggerFactory.getLogger(RateLimitStartupCheck.class);

    /** IPv4/IPv6 literal with an optional prefix length; host names are never resolved. */
    private static final Pattern ADDRESS = Pattern.compile("^[0-9A-Fa-f:.]{2,45}(/\\d{1,3})?$");

    private RateLimitStartupCheck() {
    }

    /** Legacy rule kept for local and test: true when enabled with no trusted proxies and the profile is not local. */
    public static boolean needsWarning(RateLimitProperties p, Environment env) {
        return p.enabled() && p.trustedProxies().isEmpty() && !isLocal(env);
    }

    public static void check(RateLimitProperties p, Environment env) {
        boolean deployed = isDeployed(env);
        for (String entry : p.trustedProxies()) {
            if (prefixOf(entry) == 0) {
                // review S5: trusting every peer makes the left-most (client-written) X-Forwarded-For entry the key
                throw new IllegalStateException("RATE_LIMIT_TRUSTED_PROXIES must not trust every address (/0)");
            }
        }
        if (deployed) {
            if (!p.enabled()) {
                throw new IllegalStateException(
                        "Public endpoints must be rate-limited outside local and test (RATE_LIMIT_ENABLED=false)");
            }
            if (p.trustedProxies().isEmpty() && !p.directExposure()) {
                throw new IllegalStateException("RATE_LIMIT_TRUSTED_PROXIES is empty: list the reverse proxy addresses, "
                        + "or set RATE_LIMIT_DIRECT_EXPOSURE=true if clients reach the API directly");
            }
            for (String entry : p.trustedProxies()) {
                if (!validAddress(entry)) {
                    throw new IllegalStateException("RATE_LIMIT_TRUSTED_PROXIES contains an invalid address or CIDR");
                }
                int prefix = prefixOf(entry);
                boolean v6 = entry.contains(":");
                if (prefix >= 0 && prefix < (v6 ? 32 : 8)) {
                    throw new IllegalStateException("RATE_LIMIT_TRUSTED_PROXIES contains a range wider than /8 (IPv4) or "
                            + "/32 (IPv6): list the reverse proxy addresses");
                }
            }
            int instances = env.getProperty("aftercare.deployment.instances", Integer.class, 1);
            if (instances > 1) {
                throw new IllegalStateException("Rate limits are kept in memory per instance: run one instance per "
                        + "clinic (docs/deployment/per-clinic-model.md)");
            }
            return;
        }
        if (needsWarning(p, env)) {
            log.warn("Public rate limiting is enabled but aftercare.rate-limit.trusted-proxies is empty: behind a reverse "
                    + "proxy all clients share the proxy's address. Set RATE_LIMIT_TRUSTED_PROXIES to the proxy IPs/CIDRs.");
        }
    }

    /** The CIDR prefix length, or -1 for a single address or an unparsable entry. */
    static int prefixOf(String entry) {
        int slash = entry == null ? -1 : entry.indexOf('/');
        if (slash < 0) {
            return -1;
        }
        try {
            return Integer.parseInt(entry.substring(slash + 1).trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static boolean validAddress(String entry) {
        if (!ADDRESS.matcher(entry).matches() || !(entry.contains(".") || entry.contains(":"))) {
            return false;
        }
        try {
            new IpAddressMatcher(entry);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Never throws: with no environment profile the legacy (warning) path applies; DeploymentProfileCheck reports it. */
    private static boolean isDeployed(Environment env) {
        try {
            return DeploymentProfiles.isDeployed(env);
        } catch (IllegalStateException e) {
            return false;
        }
    }

    private static boolean isLocal(Environment env) {
        try {
            return DeploymentProfiles.isLocal(env);
        } catch (IllegalStateException e) {
            return false;
        }
    }
}
