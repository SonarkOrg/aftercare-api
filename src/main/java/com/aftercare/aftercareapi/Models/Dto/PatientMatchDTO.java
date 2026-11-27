package com.aftercare.aftercareapi.Models.Dto;

import java.util.List;

/** A search hit. {@code matchedBy}: HEALTH_NUMBER | NAME | DOB | PHONE | CARD_BIRTH_DATE. */
public record PatientMatchDTO(DeskPatientDTO patient, String matchedBy, List<TodayAppointmentDTO> todayAppointments) {
}
