package com.aftercare.aftercareapi.Enums;

/**
 * PRIV-A-45: what a clinic requires when consent is re-granted right after a contact change. SECOND_PERSON (default):
 * another staff member must record it. CONFIRM_WITH_REASON: the same person may, with a basis and a second confirmation
 * (for a one-person front desk; the privacy officer's decision).
 */
public enum ConsentRegrantPolicy {
    SECOND_PERSON, CONFIRM_WITH_REASON
}
