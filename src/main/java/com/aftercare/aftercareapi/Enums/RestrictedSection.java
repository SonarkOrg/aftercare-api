package com.aftercare.aftercareapi.Enums;

/** The parts of a patient's file an art. 7 restriction can name (PRIV-A-07). {@code ALL} covers every other value. */
public enum RestrictedSection {
    ALL, DEMOGRAPHICS, MEDICAL, TIMELINE_NOTES, DOCUMENTS, MESSAGES, FOLLOW_UPS_CHECKINS_ALERTS, APPOINTMENTS
}
