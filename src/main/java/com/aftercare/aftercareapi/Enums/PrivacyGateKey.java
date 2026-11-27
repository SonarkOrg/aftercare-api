package com.aftercare.aftercareapi.Enums;

/**
 * The privacy switches a clinic records (PRIV-A-40). Off until the clinic records the decision. PRIV-A-41/42/43 add
 * PREVISIT, PORTAL, PORTAL_INVITE_RECEPTION and DELEGATION by re-creating {@code privacy_gates_gate_check}.
 */
public enum PrivacyGateKey {
    /** Decision P1: the health-card number may be recorded in the product at all. */
    NAM_COLLECTION,
    /** Decision Q1: reception may read and record the card ({@code HEALTH_CARD_CAPTURE}). */
    HEALTH_CARD_CAPTURE
}
