package com.aftercare.aftercareapi.Models.Dto;

import com.aftercare.aftercareapi.Enums.SharedCardReason;

/** {@code confirmReplace} = the desk confirmed replacing a DIFFERENT number on file (never inferred). At least one of {@code healthNumber}, {@code cardExpiry} ("YYYY-MM"), {@code seen}. */
public record HealthCardRequest(String healthNumber, String cardExpiry, Boolean seen, SharedCardReason sharedCardReason,
                              Boolean confirmReplace) {

    @Override
    public String toString() {
        return "HealthCardRequest[***]";
    }
}
