package com.aftercare.aftercareapi.Models.Dto;

/**
 * Body of {@code PUT /api/patients/{id}/contact-consent}. The value is a plain string on purpose: a missing, {@code UNKNOWN}
 * or unrecognised value must all answer the same field error (the controller parses it), not a generic malformed-body error.
 */
public record ContactConsentRequest(String contactConsent) {
}
