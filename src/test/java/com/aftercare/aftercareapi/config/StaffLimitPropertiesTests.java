package com.aftercare.aftercareapi.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class StaffLimitPropertiesTests {

    private StaffLimitProperties bind(Map<String, String> values) {
        return new Binder(new MapConfigurationPropertySource(values))
                .bindOrCreate("aftercare.staff-limits", StaffLimitProperties.class);
    }

    @Test
    void defaultsAre20And600And30() {
        StaffLimitProperties p = bind(Map.of());
        assertThat(p.revealsPerHour()).isEqualTo(20);
        assertThat(p.listsPerHour()).isEqualTo(600);
        assertThat(p.denialsPerHour()).isEqualTo(30);
        assertThat(p.exportsPerHour()).isEqualTo(10);
    }

    @Test
    void zeroStaysZero() {
        StaffLimitProperties p = bind(Map.of("aftercare.staff-limits.reveals-per-hour", "0",
                "aftercare.staff-limits.lists-per-hour", "0", "aftercare.staff-limits.denials-per-hour", "0",
                "aftercare.staff-limits.exports-per-hour", "0"));
        assertThat(p.revealsPerHour()).isZero();
        assertThat(p.listsPerHour()).isZero();
        assertThat(p.denialsPerHour()).isZero();
        assertThat(p.exportsPerHour()).isZero();
    }
}
