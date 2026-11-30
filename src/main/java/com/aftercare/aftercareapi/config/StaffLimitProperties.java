package com.aftercare.aftercareapi.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * {@code aftercare.staff-limits.*} (PRIV-A-05): per-staff-subject limits on sensitive staff calls, in memory per API
 * instance (the effective limit is the value times the number of instances). {@code 0} disables a limit. The refill is
 * the value divided by 60 per minute, at least 1 (so 20 per hour refills 1 per minute).
 */
@ConfigurationProperties("aftercare.staff-limits")
public record StaffLimitProperties(
        @DefaultValue("20") int revealsPerHour,
        @DefaultValue("600") int listsPerHour,
        @DefaultValue("30") int denialsPerHour) {
}
