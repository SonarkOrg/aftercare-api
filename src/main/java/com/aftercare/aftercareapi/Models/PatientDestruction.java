package com.aftercare.aftercareapi.Models;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Proof that a whole patient file was destroyed (LRSSS r.2 art. 14): id, counts, reason and actor, never a name. No FK: the patient row is gone. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "patient_destructions")
public class PatientDestruction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long patientId;
    @Column(nullable = false)
    private Instant destroyedAt;
    @Column(nullable = false, length = 255)
    private String destroyedBySub;
    @Column(length = 255)
    private String destroyedByName;
    @Column(nullable = false, length = 32)
    private String reason;
    @Column(nullable = false, length = 1000)
    private String counts;
}
