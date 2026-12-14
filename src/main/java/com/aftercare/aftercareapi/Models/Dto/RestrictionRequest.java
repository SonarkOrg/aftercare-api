package com.aftercare.aftercareapi.Models.Dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/**
 * {@code POST /api/patients/{id}/restrictions} (PRIV-A-07). Enum-like members are Strings so a wrong word is a field error
 * (never a body-level parse failure); the service checks the target shape and the closed lists.
 */
public record RestrictionRequest(
        @NotNull(message = "must not be null") String targetKind,
        Long targetStaffId,
        String targetRole,
        @NotNull(message = "must not be null") List<String> sections,
        @NotNull(message = "must not be null") LocalDate noticeReceivedOn,
        @Size(max = 120, message = "must be at most 120 characters") String noticeReference,
        @NotNull(message = "must not be null") Boolean consequencesExplained) {
}
