package com.aftercare.aftercareapi.Models.Dto;

import java.time.LocalDate;
import java.util.List;

/** The register report: the window actually used (defaults applied) and its rows, newest first. */
public record CommunicationReportDTO(LocalDate from, LocalDate to, List<CommunicationReportRowDTO> rows) {
}
