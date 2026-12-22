package com.aftercare.aftercareapi.Models.Dto;

/**
 * Counts only. The first seven members are the original categories; PRIV-A-10 added notes, medical items, appointments (closed
 * ones), intakes (their questionnaire answers) and communications (art. 265 register rows).
 */
public record RetentionCounts(long followUps, long checkIns, long alerts, long documents, long messages,
                              long notifications, long auditEvents, long notes, long medicalItems, long appointments,
                              long intakes, long communications) {

    public static final RetentionCounts ZERO = new RetentionCounts(0, 0, 0, 0, 0, 0, 0);

    /** The seven original categories; the PRIV-A-10 ones are zero. */
    public RetentionCounts(long followUps, long checkIns, long alerts, long documents, long messages,
                           long notifications, long auditEvents) {
        this(followUps, checkIns, alerts, documents, messages, notifications, auditEvents, 0, 0, 0, 0, 0);
    }

    /** The audit detail, e.g. {@code followUps=3,checkIns=20,...}: counts only. */
    public String detail() {
        String base = "followUps=" + followUps + ",checkIns=" + checkIns + ",alerts=" + alerts + ",documents=" + documents
                + ",messages=" + messages + ",notifications=" + notifications + ",auditEvents=" + auditEvents;
        return base + ",notes=" + notes + ",medicalItems=" + medicalItems + ",appointments=" + appointments
                + ",intakes=" + intakes + ",communications=" + communications;
    }
}
