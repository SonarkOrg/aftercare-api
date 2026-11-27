package com.aftercare.aftercareapi.Models.Dto;

import com.aftercare.aftercareapi.Enums.ContactConsent;
import com.aftercare.aftercareapi.Enums.Language;
import com.aftercare.aftercareapi.Enums.NotificationChannel;

import java.time.LocalDate;

/**
 * The only patient shape on desk endpoints. Never a health number and never its mask (D10).
 * Phase 1B appends {@code card} and {@code possibleDuplicate}; later phases append components; clients must accept members they do not know. Built only by {@code DeskPatients.toDto}.
 */
public record DeskPatientDTO(Long id, String firstName, String lastName, LocalDate dateOfBirth, Integer ageYears,
                             boolean contactMissing, ContactConsent contactConsent,
                             NotificationChannel preferredChannel, Language language,
                             CardDTO card, boolean possibleDuplicate) {
}
