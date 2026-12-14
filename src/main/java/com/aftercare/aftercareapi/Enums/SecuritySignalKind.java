package com.aftercare.aftercareapi.Enums;

/** Kinds of daily security signal (PRIV-A-05); PRIV-A-27 adds real-time kinds to the same table and CHECK. */
public enum SecuritySignalKind {
    DISTINCT_PATIENTS, REVEALS, LIMIT_REACHED,
    /** PRIV-A-07: a staff member opened an art. 7 al. 2 override; observed = overrides that day. */
    RESTRICTION_OVERRIDE
}
