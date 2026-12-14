package com.aftercare.aftercareapi.Models.Dto;

import java.time.Instant;

/** An open art. 7 al. 2 override: until when the caller may reach the file. */
public record RestrictionOverrideDTO(Long patientId, Instant startedAt, Instant expiresAt, int minutes) {
}
