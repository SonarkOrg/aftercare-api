package com.aftercare.aftercareapi.Models.Dto;

import com.aftercare.aftercareapi.Enums.AppointmentStatus;
import com.aftercare.aftercareapi.Enums.AppointmentType;
import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDateTime;

/**
 * One row of the reception arrivals list. Never carries specialty, intake answers, flag texts or a health number.
 * {@code questionnaire}: RECEIVED | MISSING. {@code previsit} and {@code portal} are null until phases 1C and 2.
 * Phase 1B appends {@code cardNote} and {@code relatedAppointmentIds} at the end.
 */
public record ArrivalRowDTO(Long appointmentId,
                            @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss") LocalDateTime scheduledAt,
                            int durationMinutes, AppointmentType type, String clinician, String location,
                            AppointmentStatus status, boolean walkIn, DeskPatientDTO patient,
                            String questionnaire, boolean linkUsable, ArrivalInfoDTO arrival, DeskStateDTO desk,
                            Object previsit, Object portal) {
}
