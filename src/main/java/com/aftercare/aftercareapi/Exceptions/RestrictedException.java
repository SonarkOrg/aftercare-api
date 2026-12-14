package com.aftercare.aftercareapi.Exceptions;

import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Map;

/**
 * 403 RESTRICTED (PRIV-A-07): the patient asked that this staff member, or this category, does not reach the file. The body
 * is the same for every section (it lists every section restricted for the caller, not the one asked) and never names the
 * patient or the restriction. {@code patientId} and {@code section} are for the audit row only.
 */
public class RestrictedException extends ApiException {

    public static final String MESSAGE = "Access to this file is restricted at the patient's request";

    private final Long patientId;
    private final String section;

    public RestrictedException(Long patientId, String section, List<String> sectionsForCaller, boolean overridable) {
        super(HttpStatus.FORBIDDEN, "RESTRICTED", MESSAGE, Map.of(), Map.of("sections", sectionsForCaller, "overridable", overridable));
        this.patientId = patientId;
        this.section = section;
    }

    public Long getPatientId() {
        return patientId;
    }

    /** The section that was asked (audit only, never in the body). */
    public String getSection() {
        return section;
    }
}
