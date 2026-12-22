package com.aftercare.aftercareapi.Models.Dto;

/**
 * POST body of {@code /api/patients/{id}/export} (PRIV-A-11). Everything is a String or a nullable box so a bad word becomes a
 * field error (400) instead of "Malformed request body". {@code format}: FHIR | PDF. {@code destination}: INTERNAL | PATIENT |
 * THIRD_PARTY. {@code register} is required for THIRD_PARTY and refused otherwise (same fields as the register POST).
 */
public record PatientExportRequest(String format, String destination, Boolean includeDocuments, Boolean includeHealthNumber,
                                   CommunicationRequest register) {
}
