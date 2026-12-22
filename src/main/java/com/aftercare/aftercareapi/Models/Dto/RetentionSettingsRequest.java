package com.aftercare.aftercareapi.Models.Dto;

/**
 * Each value is null (keep indefinitely) or an integer 1..1200, validated by the service. The last four (PRIV-A-10) may be
 * absent from an older client's body: absent means null, which keeps everything in that category.
 */
public record RetentionSettingsRequest(Integer closedFollowUpMonths, Integer deletedDocumentMonths, Integer messageMonths,
                                       Integer notificationMonths, Integer auditMonths, Integer deletedNoteMonths,
                                       Integer deletedMedicalItemMonths, Integer closedAppointmentMonths,
                                       Integer communicationRegisterMonths) {

    public RetentionSettingsRequest(Integer closedFollowUpMonths, Integer deletedDocumentMonths, Integer messageMonths,
                                    Integer notificationMonths, Integer auditMonths) {
        this(closedFollowUpMonths, deletedDocumentMonths, messageMonths, notificationMonths, auditMonths, null, null, null, null);
    }
}
