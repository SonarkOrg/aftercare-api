package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.CardStatus;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.YearMonth;

import static org.junit.jupiter.api.Assertions.*;

class HealthCardsTests {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 26);

    @Test
    void noExpiryIsUnknownOrNone() {
        assertEquals(CardStatus.UNKNOWN, HealthCards.status(true, null, null, TODAY));
        assertEquals(CardStatus.NONE, HealthCards.status(false, null, null, TODAY));
    }

    @Test
    void expiryWithoutANumberStillGetsADateStatus() {
        assertEquals(CardStatus.OK, HealthCards.status(false, 2030, 1, TODAY));
        assertEquals(CardStatus.EXPIRED, HealthCards.status(false, 2020, 1, TODAY));
    }

    @Test
    void theLastDayOfTheExpiryMonthIsExpiringTheDayAfterIsExpired() {
        assertEquals(CardStatus.EXPIRING, HealthCards.status(true, 2026, 11, LocalDate.of(2026, 11, 30)));
        assertEquals(CardStatus.EXPIRING, HealthCards.status(true, 2026, 11, LocalDate.of(2026, 11, 1)));
        assertEquals(CardStatus.EXPIRED, HealthCards.status(true, 2026, 11, LocalDate.of(2026, 12, 1)));
    }

    @Test
    void sixtyDayWindow() {
        // today 2026-11-26: last day of the month 60 days ahead is 2027-01-25 -> January ends 2027-01-31 (66 days) = OK
        assertEquals(CardStatus.EXPIRING, HealthCards.status(true, 2026, 12, TODAY), "ends 2026-12-31, 35 days");
        assertEquals(CardStatus.OK, HealthCards.status(true, 2027, 1, TODAY), "ends 2027-01-31, 66 days");
        assertEquals(CardStatus.EXPIRING, HealthCards.status(true, 2027, 1, LocalDate.of(2026, 12, 2)), "exactly 60 days");
        assertEquals(CardStatus.OK, HealthCards.status(true, 2027, 1, LocalDate.of(2026, 12, 1)), "61 days");
    }

    @Test
    void parseExpiryAcceptsOnlyYyyyMm() {
        assertEquals(YearMonth.of(2027, 3), HealthCards.parseExpiry("2027-03"));
        assertEquals(YearMonth.of(2000, 1), HealthCards.parseExpiry("2000-01"));
        assertEquals(YearMonth.of(2100, 12), HealthCards.parseExpiry("2100-12"));
        for (String bad : new String[]{null, "", "2027-3", "27-03", "2027/03", "2027-13", "2027-00", "1999-12", "2101-01", " 2027-03", "2027-03-01", "0327"}) {
            ApiException e = assertThrows(ApiException.class, () -> HealthCards.parseExpiry(bad), String.valueOf(bad));
            assertEquals(400, e.getStatus().value());
            assertEquals("must be YYYY-MM", e.getFieldErrors().get("cardExpiry"));
        }
    }

    @Test
    void formatExpiry() {
        assertEquals("2027-03", HealthCards.formatExpiry(2027, 3));
        assertNull(HealthCards.formatExpiry(null, 3));
        assertNull(HealthCards.formatExpiry(2027, null));
    }
}
