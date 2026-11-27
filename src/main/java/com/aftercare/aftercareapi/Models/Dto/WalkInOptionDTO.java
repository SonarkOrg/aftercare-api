package com.aftercare.aftercareapi.Models.Dto;

import com.aftercare.aftercareapi.Enums.AppointmentType;
import com.aftercare.aftercareapi.Enums.Specialty;

/** A (type, specialty) pair that has an active questionnaire. */
public record WalkInOptionDTO(AppointmentType type, Specialty specialty) {
}
