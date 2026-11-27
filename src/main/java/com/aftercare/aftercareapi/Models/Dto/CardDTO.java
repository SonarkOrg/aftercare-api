package com.aftercare.aftercareapi.Models.Dto;

import com.aftercare.aftercareapi.Enums.CardStatus;

import java.time.Instant;

/** Desk view of a patient's health card. Never the number and never the mask (D10). {@code expiry} is "YYYY-MM" or null. */
public record CardDTO(boolean onFile, String expiry, CardStatus status, Instant seenAt, String expirySource) {
}
