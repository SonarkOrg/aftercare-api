package com.aftercare.aftercareapi.Models.Dto;

import com.aftercare.aftercareapi.Enums.SecuritySignalKind;
import com.aftercare.aftercareapi.Models.SecuritySignal;

import java.time.Instant;
import java.time.LocalDate;

/** A daily security signal (PRIV-A-05). Carries the actor's display name only, never the subject, and no patient. */
public record SecuritySignalDTO(Long id, LocalDate signalDay, SecuritySignalKind kind, String actorName, long observed,
                                Long threshold, boolean acknowledged, Instant acknowledgedAt, String acknowledgedByName) {

    public static SecuritySignalDTO of(SecuritySignal s) {
        return new SecuritySignalDTO(s.getId(), s.getSignalDay(), s.getKind(), s.getActorName(), s.getObserved(),
                s.getThreshold(), s.isAcknowledged(), s.getAcknowledgedAt(), s.getAcknowledgedByName());
    }
}
