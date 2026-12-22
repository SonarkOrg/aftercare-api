package com.aftercare.aftercareapi.Models.Dto;

/** Both members are Strings parsed by the service so a bad value is a 400 field error, never a body-parse error. */
public record DestroyRequest(String reason, String confirmLastName) {
}
