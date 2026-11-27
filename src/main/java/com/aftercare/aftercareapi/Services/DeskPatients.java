package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Models.Dto.DeskPatientDTO;
import com.aftercare.aftercareapi.Models.Patient;

import java.time.LocalDate;
import java.time.Period;

/**
 * Pure helper, the only place that builds {@link DeskPatientDTO}. It never reads {@code healthNumberEnc} or
 * {@code healthNumberMasked} and never decrypts anything, so a desk shape cannot leak a health number.
 */
public final class DeskPatients {

    private DeskPatients() {
    }

    public static DeskPatientDTO toDto(Patient p, LocalDate today) {
        Integer age = p.getDateOfBirth() == null ? null : Period.between(p.getDateOfBirth(), today).getYears();
        boolean contactMissing = blank(p.getEmail()) && blank(p.getPhone());
        return new DeskPatientDTO(p.getId(), p.getFirstName(), p.getLastName(), p.getDateOfBirth(), age,
                contactMissing, p.getContactConsent(), p.getPreferredChannel(), p.getPreferredLanguage());
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
