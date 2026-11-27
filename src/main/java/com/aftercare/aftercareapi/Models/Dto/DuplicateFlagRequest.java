package com.aftercare.aftercareapi.Models.Dto;

/** Body of {@code POST /api/patients/{id}/duplicate-flags}. The id is checked in the controller (400 before any lookup). */
public record DuplicateFlagRequest(Long otherPatientId) {
}
