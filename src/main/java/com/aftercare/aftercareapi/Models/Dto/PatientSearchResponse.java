package com.aftercare.aftercareapi.Models.Dto;

import java.util.List;

/** {@code mode}: HEALTH_NUMBER | NAME | PHONE. {@code warnings}: CARD_BIRTH_DATE_MISMATCH, SHARED_CARD. */
public record PatientSearchResponse(String mode, List<PatientMatchDTO> matches, List<PatientMatchDTO> candidates,
                                    List<String> warnings) {
}
