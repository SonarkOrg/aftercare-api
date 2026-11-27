package com.aftercare.aftercareapi.Models.Dto;

import java.util.List;

public record QuickPatientResponse(DeskPatientDTO patient, List<String> warnings) {
}
