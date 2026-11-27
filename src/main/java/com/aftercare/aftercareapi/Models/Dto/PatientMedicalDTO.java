package com.aftercare.aftercareapi.Models.Dto;

import com.aftercare.aftercareapi.Enums.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Phase 1B appends {@code cardExpiry} ("YYYY-MM" or null), {@code cardStatus} and {@code cardSeenAt}. */
public record PatientMedicalDTO(Long patientId, LocalDate dateOfBirth, boolean healthNumberOnFile, List<AllergyDTO> allergies, List<MedicationDTO> medications, List<ProcedureDTO> procedures, List<DiagnosisDTO> diagnoses,
                                String cardExpiry, CardStatus cardStatus, Instant cardSeenAt) {
}
