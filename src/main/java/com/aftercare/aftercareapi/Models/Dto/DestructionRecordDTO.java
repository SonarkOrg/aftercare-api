package com.aftercare.aftercareapi.Models.Dto;

import java.time.Instant;
import java.util.Map;

/** One line of the clinic-wide proof list: id + counts + reason + actor. Deliberately no patient name. */
public record DestructionRecordDTO(Long id, Long patientId, Instant destroyedAt, String destroyedByName, String reason,
                                   Map<String, Long> counts) {
}
