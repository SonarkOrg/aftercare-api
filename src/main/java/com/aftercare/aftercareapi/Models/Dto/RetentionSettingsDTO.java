package com.aftercare.aftercareapi.Models.Dto;

import java.time.Instant;

public record RetentionSettingsDTO(Integer closedFollowUpMonths, Integer deletedDocumentMonths, Integer messageMonths,
                                   Integer notificationMonths, Integer auditMonths, Integer deletedNoteMonths,
                                   Integer deletedMedicalItemMonths, Integer closedAppointmentMonths,
                                   Integer communicationRegisterMonths, boolean purgeEnabled, boolean dryRun,
                                   Instant updatedAt, String updatedByName) {
}
