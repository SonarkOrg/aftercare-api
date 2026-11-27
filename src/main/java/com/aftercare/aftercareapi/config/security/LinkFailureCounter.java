package com.aftercare.aftercareapi.config.security;

import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * In-memory count of failed patient-link lookups (404 on /api/public/**) per client key (the rate-limit key: IPv4 address
 * or IPv6 /64), drained once an hour into one {@code LINK_LOOKUP_FAILED} audit row per key (PRIV-A-02). It never sees a
 * code or a path. Bounded: past {@value #MAX_KEYS} distinct keys new keys are counted under {@link #OVERFLOW}.
 */
@Component
public class LinkFailureCounter {

    static final int MAX_KEYS = 10_000;
    public static final String OVERFLOW = "overflow";

    private final Map<String, Integer> counts = new HashMap<>();

    public void record(String clientKey) {
        if (clientKey == null) {
            return;
        }
        synchronized (counts) {
            String k = counts.containsKey(clientKey) || counts.size() < MAX_KEYS ? clientKey : OVERFLOW;
            counts.merge(k, 1, Integer::sum);
        }
    }

    /** Returns the counts and empties the counter. */
    public Map<String, Integer> drain() {
        synchronized (counts) {
            Map<String, Integer> out = new HashMap<>(counts);
            counts.clear();
            return out;
        }
    }

    /** Puts counts back (a flush that could not run), so nothing is lost. */
    public void restore(Map<String, Integer> back) {
        synchronized (counts) {
            back.forEach((k, v) -> counts.merge(k, v, Integer::sum));
        }
    }
}
