package com.aftercare.aftercareapi.Models.Dto;

import com.aftercare.aftercareapi.Enums.Language;
import com.aftercare.aftercareapi.Enums.SharedCardReason;

import java.time.LocalDate;

/**
 * Front-desk quick create. {@code contactConsent} is a plain string on purpose (GRANTED, WITHDRAWN or null = not asked; any
 * other word answers the same field error). {@code copyContactFrom} is a patient id.
 */
public record QuickPatientRequest(String firstName, String lastName, LocalDate dateOfBirth, String phone, String email,
                                  Language preferredLanguage, String contactConsent, Long copyContactFrom,
                                  String healthNumber, String cardExpiry, SharedCardReason sharedCardReason,
                                  Boolean confirmNew) {

    @Override
    public String toString() {
        return "QuickPatientRequest[***]";
    }
}
