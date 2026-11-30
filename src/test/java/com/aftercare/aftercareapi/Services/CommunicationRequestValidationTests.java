package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.CommunicationNature;
import com.aftercare.aftercareapi.Enums.RecipientKind;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Models.Dto.CommunicationRequest;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CommunicationRequestValidationTests {

    private static final LocalDate TODAY = LocalDate.parse("2026-10-14");

    private static CommunicationRequest ok() {
        return new CommunicationRequest("2026-10-01", "WHOLE_FILE", null, "INSURER", "Zzz-Test Assureur", "Zzz purpose", "Zzz basis", null);
    }

    private static Map<String, String> errors(CommunicationRequest r) {
        ApiException e = assertThrows(ApiException.class, () -> CommunicationRequestValidator.validate(r, TODAY));
        assertEquals("VALIDATION_FAILED", e.getError());
        return e.getFieldErrors();
    }

    @Test
    void aValidBodyIsParsedAndTrimmed() {
        var v = CommunicationRequestValidator.validate(new CommunicationRequest(" 2026-10-14 ", "OTHER", " detail ", "LAWYER", "  Zzz-Test  ", " abc ", " def ", 5L), TODAY);
        assertEquals(TODAY, v.communicatedOn());
        assertEquals(CommunicationNature.OTHER, v.nature());
        assertEquals("detail", v.natureDetail());
        assertEquals(RecipientKind.LAWYER, v.recipientKind());
        assertEquals("Zzz-Test", v.recipientName());
        assertEquals("abc", v.purpose());
        assertEquals(5L, v.correctsId());
    }

    @Test
    void everyBadFieldIsListedTogether() {
        var r = new CommunicationRequest("2026-10-15", "OTHER", null, "BOGUS", "   ", "ab", "x".repeat(501), null);
        Map<String, String> e = errors(r);
        assertEquals(java.util.Set.of("communicatedOn", "natureDetail", "recipientKind", "recipientName", "purpose", "justification"), e.keySet());
    }

    @Test
    void dateRules() {
        assertTrue(errors(new CommunicationRequest("1899-12-31", "WHOLE_FILE", null, "INSURER", "n", "abc", "abc", null)).containsKey("communicatedOn"));
        assertTrue(errors(new CommunicationRequest("not-a-date", "WHOLE_FILE", null, "INSURER", "n", "abc", "abc", null)).containsKey("communicatedOn"));
        assertTrue(errors(new CommunicationRequest(null, "WHOLE_FILE", null, "INSURER", "n", "abc", "abc", null)).containsKey("communicatedOn"));
        assertDoesNotThrow(() -> CommunicationRequestValidator.validate(new CommunicationRequest("1900-01-01", "WHOLE_FILE", null, "INSURER", "n", "abc", "abc", null), TODAY));
    }

    @Test
    void lengthLimits() {
        var r = new CommunicationRequest("2026-10-01", "OTHER", "d".repeat(256), "INSURER", "n".repeat(256), "abc", "abc", null);
        assertEquals(java.util.Set.of("natureDetail", "recipientName"), errors(r).keySet());
        assertDoesNotThrow(() -> CommunicationRequestValidator.validate(new CommunicationRequest("2026-10-01", "OTHER", "d".repeat(255), "INSURER", "n".repeat(255), "p".repeat(500), "j".repeat(500), null), TODAY));
    }

    @Test
    void anUnknownNatureIsAFieldErrorNotAMalformedBody() {
        assertEquals(java.util.Set.of("nature"), errors(new CommunicationRequest("2026-10-01", "bogus", null, "INSURER", "n", "abc", "abc", null)).keySet());
    }

    @Test
    void aHealthNumberInAnyFreeTextFieldIsRefused() {
        var r = new CommunicationRequest("2026-10-01", "OTHER", "TREM 6854 1212", "INSURER", "Zzz TREM68541212", "TREM-6854-1212 x", "re TREM 68 54 12 12", null);
        // 4 letters + 8 digits with a single optional separator before each digit is the NAM shape; the spaced pairs are not
        Map<String, String> e = errors(r);
        assertTrue(e.containsKey("recipientName"));
        assertTrue(e.containsKey("purpose"));
    }

    @Test
    void aNullBodyIsRefusedNotANullPointer() {
        assertEquals(java.util.Set.of("communicatedOn", "nature", "recipientKind", "recipientName", "purpose", "justification"), errors(null).keySet());
    }
}
