package com.aftercare.aftercareapi.Models.Dto;

/**
 * POST body of a register entry (PRIV-A-25). Everything is a String so a bad date or enum word becomes a field error
 * instead of a "Malformed request body"; {@code correctsId} is optional.
 */
public record CommunicationRequest(String communicatedOn, String nature, String natureDetail, String recipientKind,
                                   String recipientName, String purpose, String justification, Long correctsId) {
}
