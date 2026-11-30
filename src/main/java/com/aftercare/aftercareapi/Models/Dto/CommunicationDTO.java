package com.aftercare.aftercareapi.Models.Dto;

import com.aftercare.aftercareapi.Enums.CommunicationNature;
import com.aftercare.aftercareapi.Enums.CommunicationSource;
import com.aftercare.aftercareapi.Enums.RecipientKind;
import com.aftercare.aftercareapi.Models.CommunicationRegisterEntry;

import java.time.Instant;
import java.time.LocalDate;

/** One register entry as the staff UI sees it. The recorder's subject is not exposed, only the display name. */
public record CommunicationDTO(Long id, Long patientId, LocalDate communicatedOn, CommunicationNature nature, String natureDetail,
                               RecipientKind recipientKind, String recipientName, String purpose, String justification,
                               CommunicationSource source, Long correctsId, Instant recordedAt, String recordedByName) {

    public static CommunicationDTO from(CommunicationRegisterEntry e) {
        return new CommunicationDTO(e.getId(), e.getPatientId(), e.getCommunicatedOn(), e.getNature(), e.getNatureDetail(),
                e.getRecipientKind(), e.getRecipientName(), e.getPurpose(), e.getJustification(), e.getSource(),
                e.getCorrectsId(), e.getRecordedAt(), e.getRecordedByName());
    }
}
