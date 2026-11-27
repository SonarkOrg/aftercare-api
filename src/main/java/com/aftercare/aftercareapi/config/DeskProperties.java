package com.aftercare.aftercareapi.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * {@code aftercare.desk.*}: per-staff-subject limits of the front-desk search, in memory per API instance (the effective
 * limit is the value times the number of instances). {@code 0} disables a limit. Refill is the value divided by 60 per
 * minute (120 per hour refills 2 per minute).
 */
@ConfigurationProperties("aftercare.desk")
public record DeskProperties(
        @DefaultValue("120") int cardLookupsPerHour,
        @DefaultValue("300") int searchesPerHour) {
}
