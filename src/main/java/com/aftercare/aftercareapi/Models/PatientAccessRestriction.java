package com.aftercare.aftercareapi.Models;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.Enums.RestrictedSection;
import com.aftercare.aftercareapi.Enums.RestrictionTargetKind;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * An art. 7 LRSSS restriction requested by a patient (PRIV-A-07): one staff member or one category may not reach the named
 * sections of the file. Never deleted (r.2 art. 11: the information is kept so the restriction can be respected); a revoke
 * stamps {@code revokedAt}. {@code noticeReference} says where the paper notice is kept (no scan is stored).
 */
@Getter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@Entity
@Table(name = "patient_access_restrictions", indexes = {
        @Index(name = "idx_par_patient", columnList = "patient_id, revoked_at"),
        @Index(name = "idx_par_staff", columnList = "target_staff_id, revoked_at")})
public class PatientAccessRestriction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long patientId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    private RestrictionTargetKind targetKind;
    private Long targetStaffId;
    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private AccessRole targetRole;
    /** Comma list of {@link RestrictedSection} names, in declaration order; {@code ALL} alone when the whole file. */
    @Column(nullable = false, length = 255)
    private String sections;
    @Column(nullable = false)
    private LocalDate noticeReceivedOn;
    @Column(length = 120)
    private String noticeReference;
    @Column(nullable = false)
    private boolean consequencesExplained;
    @Column(nullable = false)
    private Instant recordedAt;
    @Column(nullable = false, length = 255)
    private String recordedBySub;
    @Column(length = 255)
    private String recordedByName;
    private Instant revokedAt;
    @Column(length = 255)
    private String revokedBySub;
    @Column(length = 255)
    private String revokedByName;

    public PatientAccessRestriction(Long patientId, RestrictionTargetKind kind, Long targetStaffId, AccessRole targetRole,
                                    Set<RestrictedSection> sections, LocalDate noticeReceivedOn, String noticeReference,
                                    boolean consequencesExplained, Instant recordedAt, String recordedBySub, String recordedByName) {
        this.patientId = patientId;
        this.targetKind = kind;
        this.targetStaffId = targetStaffId;
        this.targetRole = targetRole;
        this.sections = join(sections);
        this.noticeReceivedOn = noticeReceivedOn;
        this.noticeReference = noticeReference;
        this.consequencesExplained = consequencesExplained;
        this.recordedAt = recordedAt;
        this.recordedBySub = recordedBySub;
        this.recordedByName = recordedByName;
    }

    public boolean isActive() {
        return revokedAt == null;
    }

    /** Idempotent: a restriction that was already revoked keeps its first revocation. True when this call revoked it. */
    public boolean revoke(Instant at, String bySub, String byName) {
        if (revokedAt != null) {
            return false;
        }
        this.revokedAt = at;
        this.revokedBySub = bySub;
        this.revokedByName = byName;
        return true;
    }

    public List<RestrictedSection> sectionList() {
        List<RestrictedSection> out = new ArrayList<>();
        for (String s : sections.split(",")) {
            out.add(RestrictedSection.valueOf(s.trim()));
        }
        return out;
    }

    /** True when this restriction forbids {@code section} (it names it, or it names ALL). */
    public boolean covers(RestrictedSection section) {
        List<RestrictedSection> list = sectionList();
        return list.contains(RestrictedSection.ALL) || list.contains(section);
    }

    /** The sections in declaration order, ALL alone when present. */
    public static String join(Set<RestrictedSection> sections) {
        EnumSet<RestrictedSection> set = sections.contains(RestrictedSection.ALL)
                ? EnumSet.of(RestrictedSection.ALL) : EnumSet.copyOf(sections);
        StringBuilder sb = new StringBuilder();
        for (RestrictedSection s : set) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(s.name());
        }
        return sb.toString();
    }
}
