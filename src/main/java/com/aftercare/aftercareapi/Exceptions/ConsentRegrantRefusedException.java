package com.aftercare.aftercareapi.Exceptions;

import com.aftercare.aftercareapi.Enums.ContactConsent;
import org.springframework.http.HttpStatus;

/**
 * EFVP A-45: the staff member who changed a patient's e-mail or phone tried to record GRANTED for it within the
 * re-grant window. Carries what the controller needs to audit the refusal AFTER the service transaction rolled back
 * (never in it: a REQUIRES_NEW audit inside would hold a second connection). The body sent to the client is the plain
 * 409 below; {@code patientId} and {@code from} are never serialised.
 */
public class ConsentRegrantRefusedException extends ApiException {

    public static final String CODE = "SECOND_PERSON_REQUIRED";
    public static final String MESSAGE = "Another staff member must record this consent after a contact change";

    private final Long patientId;
    private final ContactConsent from;

    public ConsentRegrantRefusedException(Long patientId, ContactConsent from) {
        super(HttpStatus.CONFLICT, CODE, MESSAGE);
        this.patientId = patientId;
        this.from = from;
    }

    public Long patientId() {
        return patientId;
    }

    public ContactConsent from() {
        return from;
    }

    /** Closed tokens only. */
    public String auditDetail() {
        return "contactConsent; refused=same-person-after-contact-change; from=" + from.name();
    }
}
