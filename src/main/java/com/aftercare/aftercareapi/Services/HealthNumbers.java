package com.aftercare.aftercareapi.Services;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Pure RAMQ helpers: normalize, validate, mask. Never logs and never stores anything. */
public final class HealthNumbers {

    private static final Pattern SHAPE = Pattern.compile("^[A-Z]{4}\\d{8}$");
    /**
     * 4 letters then 8 digits, each digit optionally preceded by ONE separator (space, dot, hyphen, slash, underscore): the
     * same rule as the web's {@code looksLikeNam}/{@code extractNam}, so "TREM-6854-1212" and "TREM 68 54 12 12" are caught.
     */
    private static final Pattern NAM_SHAPED = Pattern.compile("(?i)[A-Z]{4}(?:[\\s.\\-/_]?\\d){8}");

    private HealthNumbers() {
    }

    /** Upper-case, without spaces and hyphens. */
    public static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.toUpperCase(Locale.ROOT).replace(" ", "").replace("-", "");
    }

    /** Four letters, eight digits; digits 3-4 in 01-12 or 51-62 (month), digits 5-6 in 01-31 (day). */
    public static boolean isValid(String normalized) {
        if (normalized == null || !SHAPE.matcher(normalized).matches()) {
            return false;
        }
        String digits = normalized.substring(4);
        int month = Integer.parseInt(digits.substring(2, 4));
        int day = Integer.parseInt(digits.substring(4, 6));
        boolean monthOk = (month >= 1 && month <= 12) || (month >= 51 && month <= 62);
        return monthOk && day >= 1 && day <= 31;
    }

    /**
     * The birth dates a valid number can stand for: YY, MM % 50 and DD from the digits; 1900+YY and 2000+YY are kept when
     * they are real dates not after {@code today}, newest first. Empty for an invalid number or an impossible date.
     */
    public static List<LocalDate> birthDates(String normalized, LocalDate today) {
        List<LocalDate> out = new ArrayList<>();
        if (!isValid(normalized)) {
            return out;
        }
        int yy = Integer.parseInt(normalized.substring(4, 6));
        int month = Integer.parseInt(normalized.substring(6, 8)) % 50;
        int day = Integer.parseInt(normalized.substring(8, 10));
        for (int century : new int[]{2000, 1900}) {
            try {
                LocalDate d = LocalDate.of(century + yy, month, day);
                if (!d.isAfter(today)) {
                    out.add(d);
                }
            } catch (java.time.DateTimeException e) {
                // not a real date in this century
            }
        }
        return out;
    }

    /** Soft cross-check: YY, MM % 50 and DD equal those of {@code dob}. False when {@code dob} is null or the number is invalid. */
    public static boolean consistentWithBirthDate(String normalized, LocalDate dob) {
        if (dob == null || !isValid(normalized)) {
            return false;
        }
        int yy = Integer.parseInt(normalized.substring(4, 6));
        int month = Integer.parseInt(normalized.substring(6, 8)) % 50;
        int day = Integer.parseInt(normalized.substring(8, 10));
        return yy == dob.getYear() % 100 && month == dob.getMonthValue() && day == dob.getDayOfMonth();
    }

    /**
     * True when {@code s} holds a STRUCTURALLY VALID number somewhere in its raw text (4 letters, 8 digits with optional single
     * separators, month 01-12/51-62, day 01-31). Every overlapping candidate is tried, so "Décision 2026-11-27" (month 20) passes
     * while "vérif TREM 6854 1212" does not. For free text that reaches audit or settings rows; false for null.
     */
    public static boolean containsValidHealthNumber(String s) {
        if (s == null) {
            return false;
        }
        java.util.regex.Matcher m = NAM_SHAPED.matcher(s);
        int from = 0;
        while (from < s.length() && m.find(from)) {
            String candidate = m.group().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
            if (isValid(candidate)) {
                return true;
            }
            from = m.start() + 1;
        }
        return false;
    }

    /** True when {@code s} contains something shaped like a number (4 letters, 8 digits, optional single separators); false for null. */
    public static boolean looksLikeHealthNumber(String s) {
        return s != null && NAM_SHAPED.matcher(s).find();
    }
}
