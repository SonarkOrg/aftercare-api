package com.aftercare.aftercareapi.support;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Reads the waiver table of {@code docs/security/dependency-waivers.md} (PRIV-A-47). The table is the only way past the
 * dependency scan, so the parser is strict: every problem is reported with its line number, and a waiver can never last
 * longer than {@link #MAX_DAYS} days from its grant date.
 */
public final class DependencyWaivers {

    public static final int MAX_DAYS = 30;
    private static final int MIN_REASON = 10;
    private static final String SECTION = "## Active waivers";

    /** One accepted risk: {@code advisory} (GHSA/CVE/OSV id) in {@code pkg} until {@code expires}, inclusive. */
    public record Waiver(String advisory, String pkg, String reason, LocalDate granted, LocalDate expires, String owner) {
        public boolean activeOn(LocalDate day) {
            return !day.isAfter(expires);
        }
    }

    private DependencyWaivers() {
    }

    /** @throws IllegalArgumentException listing every malformed row (with its line number) or a missing table */
    public static List<Waiver> parse(String markdown) {
        String[] lines = markdown.split("\\R", -1);
        int start = -1;
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].trim().equalsIgnoreCase(SECTION)) {
                start = i + 1;
                break;
            }
        }
        if (start < 0) {
            throw new IllegalArgumentException("section '" + SECTION + "' not found");
        }
        List<String> problems = new ArrayList<>();
        List<Waiver> waivers = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        boolean sawHeader = false;
        for (int i = start; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.startsWith("#")) {
                break; // next section
            }
            if (!line.startsWith("|")) {
                continue;
            }
            String[] cells = cells(line);
            if (isSeparator(cells)) {
                continue;
            }
            if (!sawHeader) {
                sawHeader = true; // the first table row is the header
                continue;
            }
            int n = i + 1;
            if (cells.length != 6) {
                problems.add("line " + n + ": expected 6 columns, found " + cells.length);
                continue;
            }
            Waiver w = row(n, cells, problems);
            if (w != null && !seen.add(w.advisory() + "|" + w.pkg())) {
                problems.add("line " + n + ": duplicate waiver for " + w.advisory() + " in " + w.pkg());
            } else if (w != null) {
                waivers.add(w);
            }
        }
        if (!sawHeader) {
            problems.add("table header row not found under '" + SECTION + "'");
        }
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException(String.join("; ", problems));
        }
        return List.copyOf(waivers);
    }

    private static Waiver row(int n, String[] c, List<String> problems) {
        int before = problems.size();
        String advisory = c[0], pkg = c[1], reason = c[2], owner = c[5];
        if (advisory.isBlank()) problems.add("line " + n + ": advisory is required");
        if (pkg.isBlank()) problems.add("line " + n + ": package is required");
        if (reason.length() < MIN_REASON) problems.add("line " + n + ": reason is required (at least " + MIN_REASON + " characters)");
        if (owner.isBlank()) problems.add("line " + n + ": owner is required");
        LocalDate granted = date(n, "granted", c[3], problems);
        LocalDate expires = date(n, "expires", c[4], problems);
        if (granted != null && expires != null) {
            if (expires.isBefore(granted)) {
                problems.add("line " + n + ": expires is before granted");
            } else if (ChronoUnit.DAYS.between(granted, expires) > MAX_DAYS) {
                problems.add("line " + n + ": a waiver lasts at most " + MAX_DAYS + " days from the grant date");
            }
        }
        return problems.size() == before ? new Waiver(advisory, pkg, reason, granted, expires, owner) : null;
    }

    private static LocalDate date(int n, String name, String text, List<String> problems) {
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            problems.add("line " + n + ": " + name + " is not a date (YYYY-MM-DD): '" + text + "'");
            return null;
        }
    }

    private static String[] cells(String line) {
        String s = line;
        if (s.startsWith("|")) s = s.substring(1);
        if (s.endsWith("|")) s = s.substring(0, s.length() - 1);
        String[] parts = s.split("\\|", -1);
        for (int i = 0; i < parts.length; i++) parts[i] = parts[i].trim();
        return parts;
    }

    private static boolean isSeparator(String[] cells) {
        for (String c : cells) {
            if (!c.matches(":?-{3,}:?")) return false;
        }
        return true;
    }
}
