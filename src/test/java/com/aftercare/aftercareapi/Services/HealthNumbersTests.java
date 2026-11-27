package com.aftercare.aftercareapi.Services;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HealthNumbersTests {

    @Test
    void normalizeUppercasesAndStripsSeparators() {
        assertEquals("TREM68541212", HealthNumbers.normalize("trem 6854-1212"));
        assertEquals("", HealthNumbers.normalize(null));
    }

    @Test
    void validAndInvalidFormats() {
        assertTrue(HealthNumbers.isValid("TREM68541212"));
        assertFalse(HealthNumbers.isValid("TRE68541212"), "3 letters");
        assertFalse(HealthNumbers.isValid("TREM685412123"), "9 digits");
        assertFalse(HealthNumbers.isValid("TREM68131212"), "month 13");
        assertFalse(HealthNumbers.isValid("TREM68631212"), "month 63");
        assertFalse(HealthNumbers.isValid("TREM68540012"), "day 00");
        assertFalse(HealthNumbers.isValid("TREM68543212"), "day 32");
        assertFalse(HealthNumbers.isValid(null));
    }

    @Test
    void femaleMonthRangeIsAccepted() {
        assertTrue(HealthNumbers.isValid("TREM68511212"));
        assertTrue(HealthNumbers.isValid("TREM68621212"));
        assertTrue(HealthNumbers.isValid("TREM68011212"));
        assertFalse(HealthNumbers.isValid("TREM68001212"));
        assertFalse(HealthNumbers.isValid("TREM68501212"));
    }

    @Test
    void mask() {
        assertEquals("•••• •••• ••12", HealthNumbers.mask("TREM68541212"));
        assertEquals(14, HealthNumbers.mask("TREM68541212").length());
        assertFalse(HealthNumbers.mask("TREM68541212").matches(".*[A-Z].*"), "no letter of the number survives in the mask");
    }

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 26);

    @Test
    void birthDatesFromTheDigits() {
        assertEquals(List.of(LocalDate.of(1968, 4, 12)), HealthNumbers.birthDates("TREM68541212", TODAY), "month 54 = April + 50");
        assertEquals(List.of(LocalDate.of(1968, 4, 12)), HealthNumbers.birthDates("TREM68041212", TODAY));
        assertEquals(List.of(LocalDate.of(2020, 4, 12), LocalDate.of(1920, 4, 12)), HealthNumbers.birthDates("TREM20041212", TODAY),
                "YY 20 gives two dates, newest first");
        assertEquals(List.of(LocalDate.of(1927, 3, 4)), HealthNumbers.birthDates("TREM27030412", TODAY), "2027 is after today");
        assertEquals(List.of(), HealthNumbers.birthDates("BAD", TODAY));
        assertEquals(List.of(), HealthNumbers.birthDates(null, TODAY));
        assertEquals(List.of(), HealthNumbers.birthDates("TREM68131212", TODAY), "month 13 is not a valid number");
    }

    @Test
    void feb30IsNotARealDate() {
        assertEquals(List.of(), HealthNumbers.birthDates("TREM68023012", TODAY));
        assertEquals(List.of(LocalDate.of(1968, 2, 29)), HealthNumbers.birthDates("TREM68022912", TODAY), "1968 is a leap year");
        assertEquals(List.of(LocalDate.of(2000, 2, 29)), HealthNumbers.birthDates("TREM00022912", TODAY), "1900 was not a leap year");
    }

    @Test
    void consistencyWithABirthDate() {
        assertTrue(HealthNumbers.consistentWithBirthDate("TREM68541212", LocalDate.of(1968, 4, 12)));
        assertTrue(HealthNumbers.consistentWithBirthDate("TREM68041212", LocalDate.of(1968, 4, 12)));
        assertTrue(HealthNumbers.consistentWithBirthDate("TREM68541212", LocalDate.of(2068, 4, 12)), "only the two-digit year is compared");
        assertFalse(HealthNumbers.consistentWithBirthDate("TREM68541212", LocalDate.of(1968, 4, 13)));
        assertFalse(HealthNumbers.consistentWithBirthDate("TREM68541212", LocalDate.of(1968, 5, 12)));
        assertFalse(HealthNumbers.consistentWithBirthDate("TREM68541212", LocalDate.of(1969, 4, 12)));
        assertFalse(HealthNumbers.consistentWithBirthDate("TREM68541212", null));
    }

    @Test
    void looksLikeHealthNumber() {
        assertTrue(HealthNumbers.looksLikeHealthNumber("TREM68541212"));
        assertTrue(HealthNumbers.looksLikeHealthNumber("trem 6854 1212"));
        assertTrue(HealthNumbers.looksLikeHealthNumber("Jean TREM68541212"));
        assertFalse(HealthNumbers.looksLikeHealthNumber("Jean-François"));
        assertFalse(HealthNumbers.looksLikeHealthNumber("Dr Bouchard"));
        assertFalse(HealthNumbers.looksLikeHealthNumber("Salle 2"));
        assertFalse(HealthNumbers.looksLikeHealthNumber(null));
    }
}
