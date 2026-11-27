package com.aftercare.aftercareapi.Models.Dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** {@code GET /api/appointments/arrivals}: one business day. */
public record ArrivalsDTO(LocalDate date, boolean today,
                          @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss") LocalDateTime serverTime,
                          Counts counts, List<ArrivalRowDTO> rows, List<WalkInOptionDTO> walkInOptions) {

    /** expected = GO + CHECK; toCheck = CHECK; walkIns = rows with walkIn in any state. */
    public record Counts(int expected, int toCheck, int arrived, int walkIns, int closed) {
    }
}
