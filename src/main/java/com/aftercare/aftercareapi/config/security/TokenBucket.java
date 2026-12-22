package com.aftercare.aftercareapi.config.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/** A continuously refilling token bucket. Thread-safe. */
public final class TokenBucket {

    /** The outcome of {@link #tryConsume()}: when not allowed, how long to wait for the next token. */
    public record Result(boolean allowed, long retryAfterSeconds) {
    }

    /** Floating-point slack: 10 tokens per hour must allow the next one exactly at 6 minutes, not a nanosecond later. */
    private static final double EPSILON = 1e-9;

    private final int capacity;
    private final double refillPerMinute;
    private final Clock clock;
    private double tokens;
    private Instant last;

    /** Whole tokens per minute (the public limiter: at least 1). */
    public TokenBucket(int capacity, int refillPerMinute, Clock clock) {
        this(capacity, (double) refillPerMinute, clock, 1);
    }

    /** Fractional refill (staff and desk limits: perHour / 60.0 is a true hourly limit); must be above 0. */
    public TokenBucket(int capacity, double refillPerMinute, Clock clock) {
        this(capacity, refillPerMinute, clock, 0);
    }

    private TokenBucket(int capacity, double refillPerMinute, Clock clock, double minimum) {
        if (capacity < 1 || !(refillPerMinute > 0) || refillPerMinute < minimum) {
            throw new IllegalArgumentException(minimum >= 1 ? "capacity and refillPerMinute must be at least 1"
                    : "capacity must be at least 1 and refillPerMinute above 0");
        }
        this.capacity = capacity;
        this.refillPerMinute = refillPerMinute;
        this.clock = clock;
        this.tokens = capacity;
        this.last = clock.instant();
    }

    /** Takes one token if there is one. */
    public synchronized Result tryConsume() {
        refill();
        if (tokens >= 1 - EPSILON) {
            tokens = Math.max(0, tokens - 1);
            return new Result(true, 0);
        }
        return new Result(false, retryAfter());
    }

    /** True when less than one token is available (does not consume). */
    public synchronized boolean peekEmpty() {
        refill();
        return tokens < 1 - EPSILON;
    }

    /** Takes one token without ever blocking (the failure bucket): the level never goes below zero. */
    public synchronized void consume() {
        refill();
        tokens = Math.max(0, tokens - 1);
    }

    public synchronized long retryAfterSeconds() {
        refill();
        return retryAfter();
    }

    private long retryAfter() {
        return Math.max(1, (long) Math.ceil((1 - tokens) * 60.0 / refillPerMinute));
    }

    private void refill() {
        Instant now = clock.instant();
        long elapsedNanos = Duration.between(last, now).toNanos();
        if (elapsedNanos > 0) {
            tokens = Math.min(capacity, tokens + elapsedNanos * refillPerMinute / 60e9);
            last = now;
        } else if (elapsedNanos < 0) {
            last = now;
        }
    }
}
