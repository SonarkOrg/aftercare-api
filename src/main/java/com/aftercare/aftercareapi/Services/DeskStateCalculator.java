package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.AppointmentStatus;
import com.aftercare.aftercareapi.Models.Appointment;
import com.aftercare.aftercareapi.Models.Dto.DeskPatientDTO;
import com.aftercare.aftercareapi.Models.Dto.DeskStateDTO;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure class (no Spring, no I/O) so every screen agrees on the desk state of an appointment. The reasons and notices of
 * each phase are added here. Spec section 5.1.
 */
public final class DeskStateCalculator {

    public static final String CLOSED = "CLOSED";
    public static final String ARRIVED = "ARRIVED";
    public static final String CHECK = "CHECK";
    public static final String GO = "GO";

    public static final String QUESTIONNAIRE_MISSING = "QUESTIONNAIRE_MISSING";
    public static final String CONTACT_MISSING = "CONTACT_MISSING";
    public static final String DOB_MISSING = "DOB_MISSING";
    public static final String CONSENT_UNKNOWN = "CONSENT_UNKNOWN";

    private DeskStateCalculator() {
    }

    public static DeskStateDTO compute(Appointment a, boolean hasIntake, DeskPatientDTO patient) {
        AppointmentStatus status = a.getStatus();
        boolean open = AppointmentService.isOpen(status);
        if (!open) {
            return new DeskStateDTO(CLOSED, List.of(), List.of());
        }
        List<String> reasons = new ArrayList<>();
        if (status == AppointmentStatus.SCHEDULED && !hasIntake && !a.isWalkIn()) {
            reasons.add(QUESTIONNAIRE_MISSING);
        }
        if (patient.contactMissing()) {
            reasons.add(CONTACT_MISSING);
        }
        if (patient.dateOfBirth() == null) {
            reasons.add(DOB_MISSING);
        }
        List<String> notices = new ArrayList<>();
        if (patient.contactConsent() == com.aftercare.aftercareapi.Enums.ContactConsent.UNKNOWN && !patient.contactMissing()) {
            notices.add(CONSENT_UNKNOWN);
        }
        String state = a.getArrivedAt() != null ? ARRIVED : (reasons.isEmpty() ? GO : CHECK);
        return new DeskStateDTO(state, List.copyOf(reasons), List.copyOf(notices));
    }
}
