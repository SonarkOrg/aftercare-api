package com.aftercare.aftercareapi.Services.export;

import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Enums.CommunicationSource;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Repositories.CommunicationRegisterRepository;
import com.aftercare.aftercareapi.Services.Actor;
import com.aftercare.aftercareapi.Services.AuditService;
import com.aftercare.aftercareapi.Services.CommunicationRegisterService;
import com.aftercare.aftercareapi.Services.CommunicationRequestValidator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * PRIV-A-11: the writes of one export, in ONE transaction: the {@code PATIENT_EXPORTED} row, the {@code HEALTH_NUMBER_REVEALED}
 * row when the NAM is in the file, and (THIRD_PARTY) the art. 265 register entry with source EXPORT. The controller sends the
 * body only after this commit, so a failure here (a register entry naming another patient's correction, a full disk) means no
 * file leaves and no audit row survives.
 */
@Service
public class PatientExportRecorder {

    private final AuditService audit;
    private final CommunicationRegisterService register;
    private final CommunicationRegisterRepository entries;

    public PatientExportRecorder(AuditService audit, CommunicationRegisterService register, CommunicationRegisterRepository entries) {
        this.audit = audit;
        this.register = register;
        this.entries = entries;
    }

    /** @param valid the validated register entry for THIRD_PARTY, else null */
    @Transactional
    public void record(Actor actor, Long patientId, String format, String destination, boolean documents, boolean namIncluded,
                       CommunicationRequestValidator.Valid valid) {
        if (valid != null && valid.correctsId() != null && entries.findByIdAndPatientId(valid.correctsId(), patientId).isEmpty()) {
            Map<String, String> errors = new LinkedHashMap<>();
            errors.put("register.correctsId", "must be an entry of this patient");
            throw ApiException.validation(errors);
        }
        audit.recordChange(actor, AuditAction.PATIENT_EXPORTED, patientId, AuditResource.PATIENT, patientId,
                "format=" + format + "; destination=" + destination + "; documents=" + documents + "; nam=" + namIncluded);
        if (namIncluded) {
            audit.recordChange(actor, AuditAction.HEALTH_NUMBER_REVEALED, patientId, AuditResource.HEALTH_NUMBER, null, "reason: export");
        }
        if (valid != null) {
            register.record(actor, patientId, valid.communicatedOn(), valid.nature(), valid.natureDetail(), valid.recipientKind(),
                    valid.recipientName(), valid.purpose(), valid.justification(), CommunicationSource.EXPORT, valid.correctsId());
        }
    }
}
