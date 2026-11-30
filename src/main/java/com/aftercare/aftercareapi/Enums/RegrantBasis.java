package com.aftercare.aftercareapi.Enums;

/** PRIV-A-45: how the patient confirmed a consent that is re-granted after a contact change (closed list, audited). */
public enum RegrantBasis {
    PATIENT_IN_PERSON, PATIENT_PHONE_CALL_ON_FILE_NUMBER, PATIENT_WRITTEN_REQUEST;

    /** null or blank gives null; an unknown word is a field error on {@code regrantBasis}. */
    public static RegrantBasis parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return valueOf(value.trim());
        } catch (IllegalArgumentException e) {
            throw com.aftercare.aftercareapi.Exceptions.ApiException.validation("regrantBasis", "unknown value");
        }
    }
}
