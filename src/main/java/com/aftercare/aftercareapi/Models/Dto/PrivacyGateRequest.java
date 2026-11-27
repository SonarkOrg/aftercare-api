package com.aftercare.aftercareapi.Models.Dto;

import jakarta.validation.constraints.NotNull;

/** Turning a gate on needs a non-blank {@code decisionRef} (at most 200 characters, not NAM-shaped). */
public record PrivacyGateRequest(@NotNull Boolean enabled, String decisionRef) {
}
