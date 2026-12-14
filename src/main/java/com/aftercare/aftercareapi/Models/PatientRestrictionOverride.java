package com.aftercare.aftercareapi.Models;

import com.aftercare.aftercareapi.Enums.RestrictionOverrideReason;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * An art. 7 al. 2 emergency override (PRIV-A-07): one staff member may reach one patient's file until {@code expiresAt}.
 * Append-only; the audit row and the security signal written with it are what the designated person reviews.
 */
@Getter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@Entity
@Table(name = "patient_restriction_overrides", indexes = @Index(name = "idx_pro_staff", columnList = "staff_id, expires_at"))
public class PatientRestrictionOverride {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long patientId;
    @Column(nullable = false)
    private Long staffId;
    @Column(nullable = false)
    private Long restrictionId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private RestrictionOverrideReason reason;
    @Column(nullable = false)
    private Instant startedAt;
    @Column(nullable = false)
    private Instant expiresAt;

    public PatientRestrictionOverride(Long patientId, Long staffId, Long restrictionId, RestrictionOverrideReason reason,
                                      Instant startedAt, Instant expiresAt) {
        this.patientId = patientId;
        this.staffId = staffId;
        this.restrictionId = restrictionId;
        this.reason = reason;
        this.startedAt = startedAt;
        this.expiresAt = expiresAt;
    }
}
