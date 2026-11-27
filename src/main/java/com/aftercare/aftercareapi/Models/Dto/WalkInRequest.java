package com.aftercare.aftercareapi.Models.Dto;

import com.aftercare.aftercareapi.Enums.AppointmentType;
import com.aftercare.aftercareapi.Enums.Specialty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** {@code POST /api/appointments/walk-in}. {@code durationMinutes} is optional (default 30); {@code clinician} must not look like a health number. */
public record WalkInRequest(@NotNull Long patientId, @NotNull AppointmentType type, @NotNull Specialty specialty,
                            @Size(max = 255) String clinician, @Min(5) @Max(480) Integer durationMinutes) {
}
