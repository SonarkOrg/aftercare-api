package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.AppointmentStatus;
import com.aftercare.aftercareapi.Enums.CardStatus;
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
    public static final String CARD_EXPIRED = "CARD_EXPIRED";
    public static final String CARD_NOT_ON_FILE = "CARD_NOT_ON_FILE";
    public static final String CARD_EXPIRY_UNKNOWN = "CARD_EXPIRY_UNKNOWN";
    public static final String CARD_EXPIRING = "CARD_EXPIRING";
    public static final String POSSIBLE_DUPLICATE = "POSSIBLE_DUPLICATE";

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
        CardStatus card = patient.card() == null ? null : patient.card().status();
        if (card == CardStatus.EXPIRED && a.getCardNote() == null) {
            reasons.add(CARD_EXPIRED); // a card note means the desk has dealt with it (spec 11.3)
        }
        List<String> notices = new ArrayList<>();
        if (patient.contactConsent() == com.aftercare.aftercareapi.Enums.ContactConsent.UNKNOWN && !patient.contactMissing()) {
            notices.add(CONSENT_UNKNOWN);
        }
        boolean numberOnFile = patient.card() != null && patient.card().onFile();
        if (card == CardStatus.NONE || (card != null && !numberOnFile)) {
            // an expiry without a number (review p1b) is still "no card on file": the hint to read the card stays
            notices.add(CARD_NOT_ON_FILE);
            if (card == CardStatus.EXPIRING) {
                notices.add(CARD_EXPIRING);
            }
        } else if (card == CardStatus.UNKNOWN) {
            notices.add(CARD_EXPIRY_UNKNOWN);
        } else if (card == CardStatus.EXPIRING) {
            notices.add(CARD_EXPIRING);
        }
        if (patient.possibleDuplicate()) {
            notices.add(POSSIBLE_DUPLICATE);
        }
        String state = a.getArrivedAt() != null ? ARRIVED : (reasons.isEmpty() ? GO : CHECK);
        return new DeskStateDTO(state, List.copyOf(reasons), List.copyOf(notices));
    }
}
