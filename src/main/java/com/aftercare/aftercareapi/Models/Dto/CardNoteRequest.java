package com.aftercare.aftercareapi.Models.Dto;

import com.aftercare.aftercareapi.Enums.CardNote;

/** {@code PUT /api/appointments/{id}/card-note}: {@code note} null clears the marker. */
public record CardNoteRequest(CardNote note) {
}
