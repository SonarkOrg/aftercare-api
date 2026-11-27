package com.aftercare.aftercareapi.Models.Dto;

import com.aftercare.aftercareapi.Enums.AppointmentStatus;
import com.aftercare.aftercareapi.Enums.AppointmentType;
import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDateTime;

/** One open appointment of today in a search result. */
public record TodayAppointmentDTO(Long appointmentId,
                                  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss") LocalDateTime scheduledAt,
                                  AppointmentType type, AppointmentStatus status, boolean arrived) {
}
