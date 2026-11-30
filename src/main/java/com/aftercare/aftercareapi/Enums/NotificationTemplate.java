package com.aftercare.aftercareapi.Enums;

public enum NotificationTemplate {
    FOLLOW_UP_LINK, CHECKIN_REMINDER, APPOINTMENT_LINK, APPOINTMENT_REMINDER,
    /** PRIV-A-45: sent to the OLD contact after a change; no link, no first name (see {@code NotificationTemplates.contactChangedNotice}). */
    CONTACT_CHANGED_NOTICE
}
