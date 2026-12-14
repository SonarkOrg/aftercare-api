package com.aftercare.aftercareapi.Models;

import com.aftercare.aftercareapi.Enums.SecuritySignalKind;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;

/**
 * One row per (day, kind, actor) when a daily value of a staff member passes its threshold (PRIV-A-05). Holds no patient
 * id and no free text: only counts. Only the acknowledgement fields are ever updated.
 */
@Getter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@Entity
@Table(name = "security_signals", indexes = @Index(name = "idx_security_signals_day", columnList = "signalDay"))
public class SecuritySignal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private LocalDate signalDay;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private SecuritySignalKind kind;
    @Column(length = 255)
    private String actorSub;
    @Column(length = 255)
    private String actorName;
    @Column(nullable = false)
    private long observed;
    private Long threshold;
    @Column(nullable = false)
    private Instant createdAt;
    private Instant acknowledgedAt;
    @Column(length = 255)
    private String acknowledgedBySub;
    @Column(length = 255)
    private String acknowledgedByName;

    public SecuritySignal(LocalDate signalDay, SecuritySignalKind kind, String actorSub, String actorName, long observed,
                          Long threshold, Instant createdAt) {
        this.signalDay = signalDay;
        this.kind = kind;
        this.actorSub = actorSub;
        this.actorName = actorName;
        this.observed = observed;
        this.threshold = threshold;
        this.createdAt = createdAt;
    }

    public boolean isAcknowledged() {
        return acknowledgedAt != null;
    }

    /** Idempotent: a signal that was already acknowledged keeps its first acknowledgement. Returns true when this call set it. */
    public boolean acknowledge(Instant at, String bySub, String byName) {
        if (acknowledgedAt != null) {
            return false;
        }
        this.acknowledgedAt = at;
        this.acknowledgedBySub = bySub;
        this.acknowledgedByName = byName;
        return true;
    }

    /**
     * PRIV-A-07: another event of the same (day, kind, actor). Counts it and puts the signal back in the unreviewed list, so the
     * designated person sees that something happened after an earlier acknowledgement.
     */
    public void another() {
        this.observed++;
        this.acknowledgedAt = null;
        this.acknowledgedBySub = null;
        this.acknowledgedByName = null;
    }
}
