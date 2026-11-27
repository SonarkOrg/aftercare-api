package com.aftercare.aftercareapi.Models;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * A flagged pair of files that may be the same person. Flag only, never a merge. {@code patientId} is always the smaller
 * id of the pair. No foreign keys: the service deletes a patient's flags with the patient.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "patient_duplicate_flags")
public class PatientDuplicateFlag {

    public enum Status { OPEN, CLEARED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long patientId;
    @Column(nullable = false)
    private Long otherPatientId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    private Status status;
    @Column(nullable = false)
    private Instant flaggedAt;
    @Column(nullable = false, length = 255)
    private String flaggedBySub;
    @Column(length = 255)
    private String flaggedByName;
    private Instant clearedAt;
    @Column(length = 255)
    private String clearedBySub;
    @Column(length = 255)
    private String clearedByName;
}
