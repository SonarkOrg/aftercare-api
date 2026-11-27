package com.aftercare.aftercareapi.Models.Dto;

import com.aftercare.aftercareapi.Enums.PrivacyGateKey;

import java.time.Instant;

/** One privacy switch as the settings screen shows it. The decider's login subject is never returned. */
public record PrivacyGateDTO(PrivacyGateKey gate, boolean enabled, String decisionRef, Instant decidedAt, String decidedByName) {
}
