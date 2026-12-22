package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.config.StaffLimitProperties;
import com.aftercare.aftercareapi.support.MutableClock;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.ZoneId;
import java.util.OptionalLong;

import static org.assertj.core.api.Assertions.assertThat;

class StaffLimiterTests {

    private final MutableClock clock = new MutableClock(ZoneId.of("America/Toronto"));

    private StaffLimiter limiter(int reveals, int lists, int denials) {
        return new StaffLimiter(new StaffLimitProperties(reveals, lists, denials, 0), clock);
    }

    @Test
    void twentyRevealsAllowedThe21stRefusedWithRetryAfter() {
        StaffLimiter l = limiter(20, 600, 30);
        for (int i = 0; i < 20; i++) {
            assertThat(l.tryConsume("test|a", StaffLimiter.KIND_REVEAL)).isEmpty();
        }
        OptionalLong wait = l.tryConsume("test|a", StaffLimiter.KIND_REVEAL);
        assertThat(wait).isPresent();
        assertThat(wait.getAsLong()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void refillGivesOneMoreAfterThreeMinutes() {
        StaffLimiter l = limiter(20, 600, 30);
        for (int i = 0; i < 20; i++) l.tryConsume("test|a", StaffLimiter.KIND_REVEAL);
        assertThat(l.tryConsume("test|a", StaffLimiter.KIND_REVEAL)).isPresent();
        clock.plus(Duration.ofMinutes(3));
        assertThat(l.tryConsume("test|a", StaffLimiter.KIND_REVEAL)).isEmpty();
    }

    @Test
    void anotherSubjectIsNotAffected() {
        StaffLimiter l = limiter(2, 600, 30);
        l.tryConsume("test|a", StaffLimiter.KIND_REVEAL);
        l.tryConsume("test|a", StaffLimiter.KIND_REVEAL);
        assertThat(l.tryConsume("test|a", StaffLimiter.KIND_REVEAL)).isPresent();
        assertThat(l.tryConsume("test|b", StaffLimiter.KIND_REVEAL)).isEmpty();
    }

    @Test
    void kindsAreIndependent() {
        StaffLimiter l = limiter(1, 1, 1);
        assertThat(l.tryConsume("test|a", StaffLimiter.KIND_REVEAL)).isEmpty();
        assertThat(l.tryConsume("test|a", StaffLimiter.KIND_LIST)).isEmpty();
        assertThat(l.tryConsume("test|a", StaffLimiter.KIND_DENIAL)).isEmpty();
        assertThat(l.tryConsume("test|a", StaffLimiter.KIND_REVEAL)).isPresent();
        assertThat(l.tryConsume("test|a", StaffLimiter.KIND_LIST)).isPresent();
        assertThat(l.tryConsume("test|a", StaffLimiter.KIND_DENIAL)).isPresent();
    }

    @Test
    void zeroDisablesTheKind() {
        StaffLimiter l = limiter(0, 0, 0);
        for (int i = 0; i < 100; i++) {
            assertThat(l.tryConsume("test|a", StaffLimiter.KIND_REVEAL)).isEmpty();
            assertThat(l.tryConsume("test|a", StaffLimiter.KIND_LIST)).isEmpty();
            assertThat(l.tryConsume("test|a", StaffLimiter.KIND_DENIAL)).isEmpty();
        }
    }

    @Test
    void firstRefusalIsReportedOncePerClockHourPerSubjectAndKind() {
        StaffLimiter l = limiter(1, 1, 1);
        assertThat(l.firstRefusalThisHour("test|a", StaffLimiter.KIND_REVEAL)).isTrue();
        assertThat(l.firstRefusalThisHour("test|a", StaffLimiter.KIND_REVEAL)).isFalse();
        assertThat(l.firstRefusalThisHour("test|a", StaffLimiter.KIND_LIST)).isTrue();
        assertThat(l.firstRefusalThisHour("test|b", StaffLimiter.KIND_REVEAL)).isTrue();
        clock.plus(Duration.ofHours(1));
        assertThat(l.firstRefusalThisHour("test|a", StaffLimiter.KIND_REVEAL)).isTrue();
    }
}
