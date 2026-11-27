package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Models.Dto.CardDTO;
import com.aftercare.aftercareapi.Models.Dto.DeskPatientDTO;
import com.aftercare.aftercareapi.Models.Patient;

import java.time.LocalDate;
import java.time.Period;

/**
 * Pure helper, the only place that builds {@link DeskPatientDTO}. It never reads a health number (there is no stored mask since PRIV-A-01), never
 * decrypts anything and only null-checks {@code healthNumberEnc} (for {@code card.onFile}), so a desk shape cannot leak a
 * health number.
 */
public final class DeskPatients {

    private DeskPatients() {
    }

    public static DeskPatientDTO toDto(Patient p, LocalDate today) {
        return toDto(p, today, false);
    }

    public static DeskPatientDTO toDto(Patient p, LocalDate today, boolean possibleDuplicate) {
        Integer age = p.getDateOfBirth() == null ? null : Period.between(p.getDateOfBirth(), today).getYears();
        boolean contactMissing = blank(p.getEmail()) && blank(p.getPhone());
        boolean onFile = !blank(p.getHealthNumberEnc());
        CardDTO card = new CardDTO(onFile, HealthCards.formatExpiry(p.getHealthCardExpiryYear(), p.getHealthCardExpiryMonth()),
                HealthCards.status(onFile, p.getHealthCardExpiryYear(), p.getHealthCardExpiryMonth(), today),
                p.getHealthCardSeenAt(), p.getHealthCardExpirySource());
        return new DeskPatientDTO(p.getId(), p.getFirstName(), p.getLastName(), p.getDateOfBirth(), age,
                contactMissing, p.getContactConsent(), p.getPreferredChannel(), p.getPreferredLanguage(), card,
                possibleDuplicate);
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
