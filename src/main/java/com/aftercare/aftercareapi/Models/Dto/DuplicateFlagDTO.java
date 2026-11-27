package com.aftercare.aftercareapi.Models.Dto;

import java.time.Instant;

/**
 * A flagged pair as the desk list shows it: two {@link DeskPatientDTO} (names and birth dates, never contact values, a
 * health number or its mask) and who flagged it. {@link Created} is the answer to the flag request (ids only).
 */
public record DuplicateFlagDTO(Long id, DeskPatientDTO a, DeskPatientDTO b, Instant flaggedAt, String flaggedByName) {

    /** {@code patientId} is always the smaller id of the pair. */
    public record Created(Long id, Long patientId, Long otherPatientId, Instant flaggedAt) {
    }
}
