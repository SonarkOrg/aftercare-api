package com.aftercare.aftercareapi.Models.Dto;

import com.aftercare.aftercareapi.Enums.ArrivalSource;

import java.time.Instant;

public record ArrivalInfoDTO(Instant arrivedAt, ArrivalSource source, String byName) {
}
