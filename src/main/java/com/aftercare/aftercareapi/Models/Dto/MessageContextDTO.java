package com.aftercare.aftercareapi.Models.Dto;

import com.aftercare.aftercareapi.Enums.Specialty;

import java.time.Instant;

/**
 * A follow-up or appointment a message can belong to. {@code open} = a staff message sent in it reaches the patient now
 * (a usable link that opens the thread exists). {@code specialty} is set for a follow-up, {@code scheduledAt} for an appointment.
 */
public record MessageContextDTO(String kind, Long id, Specialty specialty, Instant scheduledAt, boolean open) {
}
