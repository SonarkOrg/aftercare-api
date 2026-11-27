package com.aftercare.aftercareapi.Models;

import com.aftercare.aftercareapi.Enums.PrivacyGateKey;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** One privacy switch (PRIV-A-40). The rows are created by the migration; the clinic only flips them. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "privacy_gates")
public class PrivacyGate {

    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "gate", length = 40)
    private PrivacyGateKey gate;
    @Column(nullable = false)
    private boolean enabled = false;
    @Column(length = 200)
    private String decisionRef;
    private Instant decidedAt;
    @Column(length = 255)
    private String decidedBySub;
    @Column(length = 255)
    private String decidedByName;
}
