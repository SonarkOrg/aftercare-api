package com.aftercare.aftercareapi.Models.Dto;

import java.time.Instant;
import java.util.Map;

public record DestructionResultDTO(Long destructionId, Instant destroyedAt, Map<String, Long> counts) {
}
