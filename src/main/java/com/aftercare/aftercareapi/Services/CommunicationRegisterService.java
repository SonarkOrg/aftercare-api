package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Enums.CommunicationNature;
import com.aftercare.aftercareapi.Enums.CommunicationSource;
import com.aftercare.aftercareapi.Enums.RecipientKind;
import com.aftercare.aftercareapi.Models.CommunicationRegisterEntry;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Exceptions.Patients.PatientNotFoundException;
import com.aftercare.aftercareapi.Models.Dto.CommunicationDTO;
import com.aftercare.aftercareapi.Repositories.CommunicationRegisterRepository;
import com.aftercare.aftercareapi.Repositories.PatientRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

/**
 * LRSSS art. 265 communications register (PRIV-A-25). Entries are only ever appended; a correction is a new entry.
 */
@Service
public class CommunicationRegisterService {

    private final CommunicationRegisterRepository repository;
    private final AuditService audit;
    private final Clock clock;
    private final PatientRepository patients;

    public CommunicationRegisterService(CommunicationRegisterRepository repository, AuditService audit, Clock clock,
                                        PatientRepository patients) {
        this.patients = patients;
        this.repository = repository;
        this.audit = audit;
        this.clock = clock;
    }

    /**
     * Hook for features that communicate patient information to a third party (manual entry today, export and delegation
     * later): MANDATORY so the entry is written in the same transaction as the act it records. The audit row carries only
     * the closed enum values, never the recipient name or the free text.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public CommunicationRegisterEntry record(Actor actor, Long patientId, LocalDate communicatedOn, CommunicationNature nature,
                                             String natureDetail, RecipientKind recipientKind, String recipientName, String purpose,
                                             String justification, CommunicationSource source, Long correctsId) {
        CommunicationRegisterEntry saved = repository.save(new CommunicationRegisterEntry(patientId, communicatedOn, nature,
                natureDetail, recipientKind, recipientName, purpose, justification, source, correctsId, Instant.now(clock),
                actor.sub(), actor.name()));
        audit.recordChange(actor, AuditAction.COMMUNICATION_RECORDED, patientId, AuditResource.COMMUNICATION, saved.getId(),
                "nature=" + nature.name() + "; recipient=" + recipientKind.name());
        return saved;
    }

    /**
     * Manual entry by staff: one transaction that checks the patient (404) and the optional corrected entry (it must belong
     * to the same patient, else a field error on {@code correctsId}), then writes the entry and its audit row.
     */
    @Transactional
    public CommunicationRegisterEntry recordManual(Actor actor, Long patientId, CommunicationRequestValidator.Valid v) {
        if (!patients.existsById(patientId)) {
            throw new PatientNotFoundException();
        }
        if (v.correctsId() != null && repository.findByIdAndPatientId(v.correctsId(), patientId).isEmpty()) {
            throw ApiException.validation("correctsId", "must be an entry of this patient");
        }
        return record(actor, patientId, v.communicatedOn(), v.nature(), v.natureDetail(), v.recipientKind(), v.recipientName(),
                v.purpose(), v.justification(), CommunicationSource.MANUAL, v.correctsId());
    }

    /** Newest first, at most 200. 404 for an unknown patient. */
    @Transactional(readOnly = true)
    public java.util.List<CommunicationDTO> list(Long patientId) {
        if (!patients.existsById(patientId)) {
            throw new PatientNotFoundException();
        }
        return repository.findTop200ByPatientIdOrderByCommunicatedOnDescIdDesc(patientId).stream().map(CommunicationDTO::from).toList();
    }

    public static final int MAX_REPORT_DAYS = 400;

    /** Entries communicated between {@code from} and {@code to} (both included), newest first, with the patient's identity. */
    @Transactional(readOnly = true)
    public java.util.List<com.aftercare.aftercareapi.Models.Dto.CommunicationReportRowDTO> report(LocalDate from, LocalDate to) {
        return repository.report(from, to);
    }
}
