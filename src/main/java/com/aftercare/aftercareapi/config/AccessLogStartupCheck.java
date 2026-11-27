package com.aftercare.aftercareapi.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * PRIV-A-06: a link code is a bearer secret in the path of {@code /q/{code}} and {@code /api/public/q/{code}}. When the
 * embedded Tomcat access log is on and its pattern records the request path ({@code %r}, {@code %U}, {@code %q}, or the
 * {@code common}/{@code combined} aliases that contain {@code %r}), codes would be written to a file the host can read.
 * Always logs a warning once; outside local and test (dev, qa, staging, prod) it refuses to start unless
 * {@code aftercare.security.allow-path-access-log=true} says that something downstream redacts the log
 * (docs/deployment/access-log-redaction.md). The message never contains the configured pattern.
 */
@Component
public class AccessLogStartupCheck implements InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(AccessLogStartupCheck.class);

    private final Environment env;

    public AccessLogStartupCheck(Environment env) {
        this.env = env;
    }

    @Override
    public void afterPropertiesSet() {
        check(env);
    }

    /** True when the Tomcat access log is enabled and its pattern would record request paths. */
    static boolean recordsPaths(Environment env) {
        if (!Boolean.parseBoolean(env.getProperty("server.tomcat.accesslog.enabled", "false"))) {
            return false;
        }
        String pattern = env.getProperty("server.tomcat.accesslog.pattern");
        if (pattern == null || pattern.isBlank()) {
            return true; // Spring Boot's default pattern is "common", which contains %r
        }
        String p = pattern.trim();
        if (p.equals("common") || p.equals("combined")) {
            return true;
        }
        // the Referer of an API call made from the patient page carries /q/{code} when web and API share an origin
        return p.contains("%r") || p.contains("%U") || p.contains("%q") || p.toLowerCase(java.util.Locale.ROOT).contains("%{referer}i");
    }

    static void check(Environment env) {
        if (!recordsPaths(env)) {
            return;
        }
        log.warn("Tomcat access log is on and records request paths; /api/public/q/ codes would be written to it");
        boolean allowed = Boolean.parseBoolean(env.getProperty("aftercare.security.allow-path-access-log", "false"));
        boolean deployed;
        try {
            deployed = DeploymentProfiles.isDeployed(env);
        } catch (IllegalStateException noProfile) {
            deployed = true; // unknown environment: assume the strict side (DeploymentProfileCheck reports the profile itself)
        }
        if (deployed && !allowed) {
            throw new IllegalStateException("The Tomcat access log records request paths, which contain patient link codes: "
                    + "turn it off, drop %r/%U/%q/%{Referer}i from its pattern, or set aftercare.security.allow-path-access-log=true "
                    + "after redacting /q/ paths (docs/deployment/access-log-redaction.md)");
        }
    }
}
