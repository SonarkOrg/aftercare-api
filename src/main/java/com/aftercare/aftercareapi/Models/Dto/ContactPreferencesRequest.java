package com.aftercare.aftercareapi.Models.Dto;

import com.aftercare.aftercareapi.Enums.ContactConsent;
import com.aftercare.aftercareapi.Enums.Language;
import com.aftercare.aftercareapi.Enums.NotificationChannel;
import jakarta.validation.constraints.NotNull;

public record ContactPreferencesRequest(@NotNull NotificationChannel preferredChannel, Language language,
                                        @NotNull ContactConsent contactConsent,
                                        String regrantBasis, Boolean confirmed) {
    // regrantBasis is a String on purpose: an unknown word must answer a field error, not "malformed body" (PRIV-A-45)
}
