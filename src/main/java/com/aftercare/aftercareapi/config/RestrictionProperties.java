package com.aftercare.aftercareapi.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * {@code aftercare.restrictions.*} (PRIV-A-07). {@code overrideMinutes}: length of an art. 7 al. 2 emergency override; the
 * window is a vendor default (60) that the privacy officer may change. Values below 1 are read as 1.
 */
@ConfigurationProperties("aftercare.restrictions")
public record RestrictionProperties(@DefaultValue("60") int overrideMinutes) {

    public int effectiveOverrideMinutes() {
        return Math.max(1, overrideMinutes);
    }
}
