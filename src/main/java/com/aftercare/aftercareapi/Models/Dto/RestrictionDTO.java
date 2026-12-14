package com.aftercare.aftercareapi.Models.Dto;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.Enums.RestrictedSection;
import com.aftercare.aftercareapi.Enums.RestrictionTargetKind;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** One restriction of a patient file as the person who manages restrictions sees it. Login subjects are never returned. */
public record RestrictionDTO(Long id, Long patientId, RestrictionTargetKind targetKind, Long targetStaffId, String targetStaffName,
                             AccessRole targetRole, List<RestrictedSection> sections, LocalDate noticeReceivedOn,
                             String noticeReference, boolean consequencesExplained, Instant recordedAt, String recordedByName,
                             Instant revokedAt, String revokedByName) {
}
