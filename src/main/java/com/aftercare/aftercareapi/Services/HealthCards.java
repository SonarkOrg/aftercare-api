package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.CardStatus;
import com.aftercare.aftercareapi.Exceptions.ApiException;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.regex.Pattern;

/** Pure helpers for the card expiry. There is no access to the RAMQ eligibility service: this is a date, never "valid". */
public final class HealthCards {

    private static final Pattern YYYY_MM = Pattern.compile("^(\\d{4})-(\\d{2})$");

    private HealthCards() {
    }

    /**
     * No expiry: UNKNOWN when a number is on file, else NONE. Otherwise the card is valid through the end of its month: a
     * card in its last month is EXPIRING (within 60 days), never EXPIRED; the day after the month ends it is EXPIRED.
     */
    public static CardStatus status(boolean numberOnFile, Integer year, Integer month, LocalDate today) {
        if (year == null || month == null) {
            return numberOnFile ? CardStatus.UNKNOWN : CardStatus.NONE;
        }
        LocalDate last = YearMonth.of(year, month).atEndOfMonth();
        if (last.isBefore(today)) {
            return CardStatus.EXPIRED;
        }
        if (!last.isAfter(today.plusDays(60))) {
            return CardStatus.EXPIRING;
        }
        return CardStatus.OK;
    }

    /** Exactly {@code YYYY-MM}, year 2000-2100, month 01-12; anything else is a 400 on field {@code cardExpiry}. */
    public static YearMonth parseExpiry(String s) {
        var m = s == null ? null : YYYY_MM.matcher(s);
        if (m != null && m.matches()) {
            int year = Integer.parseInt(m.group(1));
            int month = Integer.parseInt(m.group(2));
            if (year >= 2000 && year <= 2100 && month >= 1 && month <= 12) {
                return YearMonth.of(year, month);
            }
        }
        throw ApiException.validation("cardExpiry", "must be YYYY-MM");
    }

    /** {@code "2027-03"} or null. */
    public static String formatExpiry(Integer year, Integer month) {
        if (year == null || month == null) {
            return null;
        }
        return String.format("%04d-%02d", year, month);
    }
}
