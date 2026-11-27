package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Models.Patient;

/** Keeps the search keys of a patient (name keys, token column, reversed phone) in step with its name and phone. Pure. */
public final class PatientKeys {

    private PatientKeys() {
    }

    public static void apply(Patient p) {
        p.setFirstNameKey(NameKeys.of(p.getFirstName()));
        p.setLastNameKey(NameKeys.of(p.getLastName()));
        p.setNameTokens(NameKeys.tokensColumn(p.getFirstName(), p.getLastName()));
        p.setPhoneRev(PhoneKeys.rev(p.getPhone()));
    }
}
