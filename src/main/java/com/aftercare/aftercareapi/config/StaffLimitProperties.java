package com.aftercare.aftercareapi.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * {@code aftercare.staff-limits.*} (PRIV-A-05): per-staff-subject limits on sensitive staff calls, in memory per API
 * instance (the effective limit is the value times the number of instances). {@code 0} disables a limit. The refill is
 * the value divided by 60 per minute, as a fraction (so 20 per hour is one token every 3 minutes: a true hourly limit).
 */
@ConfigurationProperties("aftercare.staff-limits")
public record StaffLimitProperties(
        @DefaultValue("20") int revealsPerHour,
        @DefaultValue("600") int listsPerHour,
        @DefaultValue("30") int denialsPerHour,
        @DefaultValue("10") int exportsPerHour) {
}
