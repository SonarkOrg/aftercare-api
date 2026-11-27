package com.aftercare.aftercareapi.Models.Dto;

import java.time.LocalDate;

/** Exactly one form: {@code healthNumber}, or {@code query} and/or {@code dateOfBirth}, or {@code phoneDigits}. */
public record PatientSearchRequest(String healthNumber, String query, LocalDate dateOfBirth, String phoneDigits) {

    @Override
    public String toString() {
        return "PatientSearchRequest[***]";
    }
}
