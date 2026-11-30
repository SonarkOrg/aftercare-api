package com.aftercare.aftercareapi.Models.Dto;

import com.aftercare.aftercareapi.Enums.ContactConsent;

import java.time.LocalDate;

/**
 * One row of {@code GET /api/patients} (PRIV-A-03): enough to pick the right person (name and birth date), never a contact
 * value, gender or address. {@code activeFollowUp} and {@code unresolvedAlertCount} are null without CLINICAL_READ.
 */
public record PatientRowDTO(Long id, String firstName, String lastName, LocalDate dateOfBirth, ContactConsent contactConsent,
                            boolean hasEmail, boolean hasPhone, FollowUpDTO activeFollowUp, Integer unresolvedAlertCount) {
}
