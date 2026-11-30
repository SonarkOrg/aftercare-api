package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Models.Dto.CommunicationReportRowDTO;

import java.util.ArrayList;
import java.util.List;

/** CSV of the register report: headers in the staff member's language, enum values kept as their codes. */
public final class CommunicationCsv {

    private static final List<String> HEADER_FR = List.of("No", "No de dossier", "Prénom", "Nom", "Date de naissance",
            "Date de la communication", "Renseignements communiqués", "Précision", "Type de destinataire", "Destinataire", "Finalité",
            "Justification (fondement)", "Origine", "Corrige le no", "Inscrite le", "Inscrite par");
    private static final List<String> HEADER_EN = List.of("No", "File no", "First name", "Last name", "Date of birth",
            "Date of the communication", "Information communicated", "Detail", "Recipient type", "Recipient", "Purpose",
            "Justification (basis)", "Source", "Corrects no", "Recorded at", "Recorded by");

    private CommunicationCsv() {
    }

    public static byte[] write(List<CommunicationReportRowDTO> rows, boolean french) {
        List<List<String>> out = new ArrayList<>();
        for (CommunicationReportRowDTO r : rows) {
            out.add(java.util.Arrays.asList(str(r.id()), str(r.patientId()), r.patientFirstName(), r.patientLastName(),
                    str(r.patientDateOfBirth()), str(r.communicatedOn()), str(r.nature()), r.natureDetail(), str(r.recipientKind()),
                    r.recipientName(), r.purpose(), r.justification(), str(r.source()), str(r.correctsId()), str(r.recordedAt()),
                    r.recordedByName()));
        }
        return CsvWriter.write(french ? HEADER_FR : HEADER_EN, out, CsvWriter.separatorFor(french));
    }

    private static String str(Object o) {
        return o == null ? null : o.toString();
    }
}
