package com.aftercare.aftercareapi.Services;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PhoneKeysTests {

    @Test
    void reversesTheLastTenDigits() {
        assertEquals("9910555415", PhoneKeys.rev("514-555-0199"));
        assertEquals("9910555415", PhoneKeys.rev("+1 (514) 555-0199"), "the country code is dropped");
        assertEquals("9910555415", PhoneKeys.rev("15145550199"));
        assertEquals("9910555", PhoneKeys.rev("555-0199"), "seven digits are enough");
    }

    @Test
    void tooShortOrMissingIsNull() {
        assertNull(PhoneKeys.rev(null));
        assertNull(PhoneKeys.rev(""));
        assertNull(PhoneKeys.rev("555-019"));
        assertNull(PhoneKeys.rev("abc"));
    }

    @Test
    void theLastFourDigitsAreAPrefixOfTheKey() {
        String key = PhoneKeys.rev("418-555-0102");
        assertTrue(key.startsWith(new StringBuilder("0102").reverse().toString()));
    }
}
