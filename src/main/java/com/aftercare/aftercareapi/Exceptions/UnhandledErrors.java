package com.aftercare.aftercareapi.Exceptions;

import org.slf4j.Logger;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Shared logic of the catch-all handler and the safety-net filter (PRIV-A-48). The single log line carries only class
 * names, a route pattern and a reference: never an exception message, never a throwable, never a request value.
 */
public final class UnhandledErrors {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int MAX_CAUSES = 5;
    private static final String CODE_PREFIX = "/api/public/q/";

    private UnhandledErrors() {
    }

    /** True for a client that went away mid-response (not a server fault). */
    public static boolean isClientAbort(Throwable ex) {
        int depth = 0;
        for (Throwable t = ex; t != null && depth < 10; t = t.getCause(), depth++) {
            String n = t.getClass().getName();
            if (n.equals("org.apache.catalina.connector.ClientAbortException")
                    || n.equals("org.springframework.web.context.request.async.AsyncRequestNotUsableException")) {
                return true;
            }
        }
        return false;
    }

    public static String newReference() {
        byte[] b = new byte[4];
        RANDOM.nextBytes(b);
        StringBuilder sb = new StringBuilder(8);
        for (byte x : b) {
            sb.append(Character.forDigit((x >> 4) & 0xF, 16)).append(Character.forDigit(x & 0xF, 16));
        }
        return sb.toString();
    }

    /** A route label that never holds an identifier: the public link prefix, else the first two segments plus an ellipsis. */
    public static String safePath(String uri) {
        if (uri == null || uri.isEmpty()) {
            return "/";
        }
        if (uri.startsWith(CODE_PREFIX)) {
            return CODE_PREFIX + "{code}";
        }
        String[] parts = uri.split("/", 4);
        // parts[0] is "" for a leading slash
        if (parts.length <= 2) {
            return uri.length() > 40 ? "/…" : uri;
        }
        return "/" + parts[1] + "/" + parts[2] + (parts.length > 3 ? "/…" : "");
    }

    /** Writes the one log line and returns its reference. */
    public static String logUnhandled(Logger log, Throwable ex, String method, String pattern) {
        String ref = newReference();
        log.error("Unhandled {} ref={} {} {} causes={} at={}", ex.getClass().getName(), ref, method, pattern,
                causeClasses(ex), firstAppFrame(ex));
        return ref;
    }

    static List<String> causeClasses(Throwable ex) {
        List<String> out = new ArrayList<>();
        Throwable t = ex.getCause();
        while (t != null && t != ex && out.size() < MAX_CAUSES) {
            out.add(t.getClass().getName());
            t = t.getCause();
        }
        return out;
    }

    static String firstAppFrame(Throwable ex) {
        int depth = 0;
        for (Throwable t = ex; t != null && depth < 10; t = t.getCause(), depth++) {
            for (StackTraceElement e : t.getStackTrace()) {
                if (e.getClassName().startsWith("com.aftercare")) {
                    String cls = e.getClassName();
                    return cls.substring(cls.lastIndexOf('.') + 1) + "." + e.getMethodName() + ":" + e.getLineNumber();
                }
            }
        }
        return "none";
    }

    public static ApiError body(String reference) {
        return new ApiError(500, "INTERNAL_ERROR", "Unexpected error", Map.of(), Map.of("reference", reference));
    }
}
