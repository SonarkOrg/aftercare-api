package com.aftercare.aftercareapi.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * {@code aftercare.security-signals.*} (PRIV-A-05): vendor defaults for a small clinic; the clinic sets its own in the
 * annex (privacy officer decision). Distinct patients: the signal fires above {@code max(this value, 3 x the median of
 * the actor's previous 30 days)}.
 */
@ConfigurationProperties("aftercare.security-signals")
public record SecuritySignalProperties(
        @DefaultValue("80") int distinctPatientsPerDay,
        @DefaultValue("10") int revealsPerDay) {
}
