package com.aftercare.aftercareapi.Models.Dto;

import com.aftercare.aftercareapi.Enums.SharedCardReason;

/** {@code sharedCardReason} is optional: only to override {@code HEALTH_NUMBER_IN_USE} (clinical roles). */
public record HealthNumberRequest(String healthNumber, SharedCardReason sharedCardReason) {

    public HealthNumberRequest(String healthNumber) {
        this(healthNumber, null);
    }

    @Override
    public String toString() {
        return "HealthNumberRequest[***]";
    }
}
