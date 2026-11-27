package com.aftercare.aftercareapi.Models.Dto;

import com.aftercare.aftercareapi.Enums.CardNote;

import java.time.Instant;

public record CardNoteDTO(CardNote note, Instant at, String byName) {
}
