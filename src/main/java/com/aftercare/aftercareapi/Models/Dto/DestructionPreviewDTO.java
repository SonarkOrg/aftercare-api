package com.aftercare.aftercareapi.Models.Dto;

import java.util.Map;

/** What destroying a file would delete (counts only, no name) and what still blocks it. */
public record DestructionPreviewDTO(Long patientId, Map<String, Long> counts, OpenItems openItems) {

    public record OpenItems(long activeFollowUps, long futureAppointments) {
    }
}
