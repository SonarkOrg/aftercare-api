package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.config.DeskProperties;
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
 * In-memory per-staff-subject limits of the desk search (one bucket map per kind). Per API instance: the effective limit
 * is the configured value times the number of instances. A value of 0 disables the limit. Never holds a query.
 */
@Component
public class DeskLimiter {

    public static final String KIND_CARD = "card";
    public static final String KIND_NAME = "name";
    private static final int MAX_KEYS = 10_000;

    private final BucketMap<String> card;
    private final BucketMap<String> name;
    private final Clock clock;
    /** "sub|kind|hour" keys already reported (access-ordered LRU), so the first refusal of a clock hour is found once. */
    private final Map<String, Boolean> reported = new LinkedHashMap<>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
            return size() > MAX_KEYS;
        }
    };

    public DeskLimiter(DeskProperties props, Clock clock) {
        this.clock = clock;
        this.card = props.cardLookupsPerHour() <= 0 ? null : buckets(props.cardLookupsPerHour());
        this.name = props.searchesPerHour() <= 0 ? null : buckets(props.searchesPerHour());
    }

    private BucketMap<String> buckets(int perHour) {
        int refill = Math.max(1, perHour / 60);
        return new BucketMap<>(MAX_KEYS, () -> new TokenBucket(perHour, refill, clock));
    }

    /** Takes a token; empty when allowed, else the seconds to wait. */
    public OptionalLong tryConsume(String sub, String kind) {
        BucketMap<String> map = KIND_CARD.equals(kind) ? card : name;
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
