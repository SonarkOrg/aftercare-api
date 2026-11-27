package com.aftercare.aftercareapi.Models.Dto;

/** Answer of {@code PUT /api/patients/{id}/health-number}: whether a number is on file. Never the number or any part of it (PRIV-A-01). */
public record HealthNumberStatusDTO(boolean healthNumberOnFile) {
}
