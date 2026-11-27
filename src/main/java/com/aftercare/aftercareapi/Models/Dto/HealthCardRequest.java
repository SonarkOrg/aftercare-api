package com.aftercare.aftercareapi.Models.Dto;

import com.aftercare.aftercareapi.Enums.SharedCardReason;

/** At least one of {@code healthNumber}, {@code cardExpiry} ("YYYY-MM"), {@code seen}. */
public record HealthCardRequest(String healthNumber, String cardExpiry, Boolean seen, SharedCardReason sharedCardReason) {

    @Override
    public String toString() {
        return "HealthCardRequest[***]";
    }
}
