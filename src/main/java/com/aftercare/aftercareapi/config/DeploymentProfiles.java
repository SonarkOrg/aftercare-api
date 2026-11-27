package com.aftercare.aftercareapi.config;

import org.springframework.core.env.Environment;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * Single place that answers "which kind of environment is this?". Every guard that must fail startup (or
 * behave differently) outside {@code local} and the test suite asks this class instead of testing profile
 * names itself.
 *
 * <p>Exactly one environment profile is active: local, test, dev, qa, staging or prod
 * ({@link DeploymentProfileCheck} enforces it at startup). Extra non-environment profiles (pgtest, deployed)
 * are allowed and ignored here.
 */
public final class DeploymentProfiles {

    public static final String LOCAL = "local";
    public static final String TEST = "test";
    public static final String DEV = "dev";
    public static final String QA = "qa";
    public static final String STAGING = "staging";
    public static final String PROD = "prod";

    public static final List<String> ENVIRONMENT_PROFILES = List.of(LOCAL, TEST, DEV, QA, STAGING, PROD);

    private static final Set<String> DEPLOYED = Set.of(DEV, QA, STAGING, PROD);
    private static final Set<String> LOG_PROVIDER_OK = Set.of(LOCAL, TEST, DEV);

    private DeploymentProfiles() {
    }

    /** The single active environment profile; throws IllegalStateException when there is none or several. */
    public static String environmentOf(Environment env) {
        List<String> active = Arrays.stream(env.getActiveProfiles())
                .filter(ENVIRONMENT_PROFILES::contains)
                .distinct()
                .toList();
        if (active.isEmpty()) {
            throw new IllegalStateException(
                    "Set SPRING_PROFILES_ACTIVE to exactly one of local, test, dev, qa, staging, prod");
        }
        if (active.size() > 1) {
            throw new IllegalStateException(
                    "Profiles local, test, dev, qa, staging and prod are mutually exclusive");
        }
        return active.get(0);
    }

    /** True for dev, qa, staging and prod: the profiles that must refuse unsafe defaults. */
    public static boolean isDeployed(Environment env) {
        return DEPLOYED.contains(environmentOf(env));
    }

    /** True for local, test and dev: the profiles where the "log" notification providers are acceptable. */
    public static boolean allowsLogProviders(Environment env) {
        return LOG_PROVIDER_OK.contains(environmentOf(env));
    }

    public static boolean isLocal(Environment env) {
        return LOCAL.equals(environmentOf(env));
    }

    public static boolean isTest(Environment env) {
        return TEST.equals(environmentOf(env));
    }
}
