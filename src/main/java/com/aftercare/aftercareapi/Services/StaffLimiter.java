package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.config.StaffLimitProperties;
import com.aftercare.aftercareapi.config.security.BucketMap;
import com.aftercare.aftercareapi.config.security.TokenBucket;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.OptionalLong;

/**
 * In-memory per-staff-subject limits of sensitive staff calls (PRIV-A-05), one bucket map per kind. Per API instance.
 * A value of 0 disables a kind. Never holds anything but the staff subject.
 */
@Component
public class StaffLimiter {

    public static final String KIND_REVEAL = "reveal";
    public static final String KIND_LIST = "list";
    public static final String KIND_DENIAL = "denial";
    /** PRIV-A-11: exports of a whole patient file. */
    public static final String KIND_EXPORT = "export";
    private static final int MAX_KEYS = 10_000;

    private final BucketMap<String> reveal;
    private final BucketMap<String> list;
    private final BucketMap<String> denial;
    private final BucketMap<String> export;
    private final Clock clock;
    /** "sub|kind|hour" keys already reported (access-ordered LRU), so the first refusal of a clock hour is found once. */
    private final Map<String, Boolean> reported = new LinkedHashMap<>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
            return size() > MAX_KEYS;
        }
    };

    public StaffLimiter(StaffLimitProperties props, Clock clock) {
        this.clock = clock;
        this.reveal = buckets(props.revealsPerHour());
        this.list = buckets(props.listsPerHour());
        this.denial = buckets(props.denialsPerHour());
        this.export = buckets(props.exportsPerHour());
    }

    private BucketMap<String> buckets(int perHour) {
        if (perHour <= 0) {
            return null;
        }
        double refill = perHour / 60.0;
        return new BucketMap<>(MAX_KEYS, () -> new TokenBucket(perHour, refill, clock));
    }

    private BucketMap<String> mapOf(String kind) {
        return switch (kind) {
            case KIND_REVEAL -> reveal;
            case KIND_LIST -> list;
            case KIND_DENIAL -> denial;
            case KIND_EXPORT -> export;
            default -> throw new IllegalArgumentException("unknown staff limit kind: " + kind);
        };
    }

    /** Takes a token; empty when allowed (or the kind is disabled), else the seconds to wait. */
    public OptionalLong tryConsume(String sub, String kind) {
        BucketMap<String> map = mapOf(kind);
        if (map == null || sub == null) {
            return OptionalLong.empty();
        }
        TokenBucket.Result r = map.get(sub).tryConsume();
        return r.allowed() ? OptionalLong.empty() : OptionalLong.of(r.retryAfterSeconds());
    }

    /** True the first time a subject is refused for a kind within a clock hour (the caller then writes one audit row). */
    public boolean firstRefusalThisHour(String sub, String kind) {
        Instant hour = clock.instant().truncatedTo(ChronoUnit.HOURS);
        String key = sub + "|" + kind + "|" + hour.getEpochSecond();
        synchronized (reported) {
            return reported.put(key, Boolean.TRUE) == null;
        }
    }
}
