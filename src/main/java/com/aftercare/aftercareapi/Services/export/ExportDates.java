package com.aftercare.aftercareapi.Services.export;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * PRIV-A-11: the ONE date formatter of the export (PDF and FHIR text), long form in America/Toronto:
 * « 13 décembre 2026, 9 h 30 » and "December 13, 2026, 9:30 a.m.". French uses no-break spaces inside the time, « 1er » for the first.
 */
public final class ExportDates {

    private static final ZoneId ZONE = ZoneId.of("America/Toronto");
    private static final DateTimeFormatter FR_MONTH = DateTimeFormatter.ofPattern("MMMM", Locale.CANADA_FRENCH);
    private static final DateTimeFormatter EN_MONTH = DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH);
    private static final String NBSP = "\u00a0";

    private ExportDates() {
    }

    public static String date(LocalDate d, boolean fr) {
        if (d == null) {
            return "";
        }
        if (fr) {
            return (d.getDayOfMonth() == 1 ? "1er" : Integer.toString(d.getDayOfMonth())) + " " + FR_MONTH.format(d) + " " + d.getYear();
        }
        return EN_MONTH.format(d) + " " + d.getDayOfMonth() + ", " + d.getYear();
    }

    public static String dateTime(Instant t, boolean fr) {
        if (t == null) {
            return "";
        }
        ZonedDateTime z = t.atZone(ZONE);
        if (fr) {
            return date(z.toLocalDate(), true) + ", " + z.getHour() + NBSP + "h" + (z.getMinute() == 0 ? "" : NBSP + String.format("%02d", z.getMinute()));
        }
        int h = z.getHour() % 12 == 0 ? 12 : z.getHour() % 12;
        return date(z.toLocalDate(), false) + ", " + h + ":" + String.format("%02d", z.getMinute()) + " " + (z.getHour() < 12 ? "a.m." : "p.m.");
    }
}
