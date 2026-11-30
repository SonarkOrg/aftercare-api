package com.aftercare.aftercareapi.Models.Dto;

import com.aftercare.aftercareapi.Enums.CommunicationNature;
import com.aftercare.aftercareapi.Enums.CommunicationSource;
import com.aftercare.aftercareapi.Enums.RecipientKind;

import java.time.Instant;
import java.time.LocalDate;

/** One row of the privacy officer's register report: the entry plus the patient's name and birth date (PRIV-A-25). */
public record CommunicationReportRowDTO(Long id, Long patientId, String patientFirstName, String patientLastName,
                                        LocalDate patientDateOfBirth, LocalDate communicatedOn, CommunicationNature nature,
                                        String natureDetail, RecipientKind recipientKind, String recipientName, String purpose,
                                        String justification, CommunicationSource source, Long correctsId, Instant recordedAt,
                                        String recordedByName) {
}
