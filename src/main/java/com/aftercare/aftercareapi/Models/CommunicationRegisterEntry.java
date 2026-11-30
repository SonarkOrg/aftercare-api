package com.aftercare.aftercareapi.Models;

import com.aftercare.aftercareapi.Enums.CommunicationNature;
import com.aftercare.aftercareapi.Enums.CommunicationSource;
import com.aftercare.aftercareapi.Enums.RecipientKind;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;

/**
 * One entry of the LRSSS art. 265 communications register (PRIV-A-25). Append-only: no setters, and the repository
 * offers no update or delete. A correction is a new row whose {@code correctsId} points to the corrected row. Patient
 * information: removed only with the patient file.
 */
@Getter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@Entity
@Table(name = "communication_register", indexes = {
        @Index(name = "idx_comm_register_patient", columnList = "patientId, communicatedOn"),
        @Index(name = "idx_comm_register_day", columnList = "communicatedOn")})
public class CommunicationRegisterEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long patientId;
    @Column(nullable = false)
    private LocalDate communicatedOn;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private CommunicationNature nature;
    @Column(length = 255)
    private String natureDetail;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private RecipientKind recipientKind;
    @Column(nullable = false, length = 255)
    private String recipientName;
    @Column(nullable = false, length = 500)
    private String purpose;
    @Column(nullable = false, length = 500)
    private String justification;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private CommunicationSource source;
    private Long correctsId;
    @Column(nullable = false)
    private Instant recordedAt;
    @Column(nullable = false, length = 255)
    private String recordedBySub;
    @Column(length = 255)
    private String recordedByName;

    public CommunicationRegisterEntry(Long patientId, LocalDate communicatedOn, CommunicationNature nature, String natureDetail,
                                      RecipientKind recipientKind, String recipientName, String purpose, String justification,
                                      CommunicationSource source, Long correctsId, Instant recordedAt, String recordedBySub,
                                      String recordedByName) {
        this.patientId = patientId;
        this.communicatedOn = communicatedOn;
        this.nature = nature;
        this.natureDetail = natureDetail;
        this.recipientKind = recipientKind;
        this.recipientName = recipientName;
        this.purpose = purpose;
        this.justification = justification;
        this.source = source;
        this.correctsId = correctsId;
        this.recordedAt = recordedAt;
        this.recordedBySub = recordedBySub;
        this.recordedByName = recordedByName;
    }
}
