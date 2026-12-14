package com.aftercare.aftercareapi.Models.Dto;

import jakarta.validation.constraints.NotNull;

/** {@code POST /api/patients/{id}/restriction-override}: both members are required and both must hold (PRIV-A-07). */
public record RestrictionOverrideRequest(
        @NotNull(message = "must not be null") String reason,
        @NotNull(message = "must not be null") Boolean consentNotObtainableInTime) {
}
