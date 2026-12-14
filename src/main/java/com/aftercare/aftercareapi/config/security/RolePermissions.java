package com.aftercare.aftercareapi.config.security;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.Enums.Permission;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.aftercare.aftercareapi.Enums.Permission.*;

/** The only copy of the role to permission map. The front end receives permissions, never roles' meanings. */
public final class RolePermissions {

    private static final Map<AccessRole, EnumSet<Permission>> MAP = new EnumMap<>(AccessRole.class);

    static {
        MAP.put(AccessRole.ADMIN, EnumSet.allOf(Permission.class));
        EnumSet<Permission> clinician = EnumSet.of(PATIENT_READ, PATIENT_WRITE, CLINICAL_READ, CLINICAL_WRITE,
                HEALTH_NUMBER_REVEAL, HEALTH_CARD_CAPTURE, APPOINTMENT_READ, APPOINTMENT_WRITE, FORMS_READ, REPORTS_READ, STAFF_READ,
                SETTINGS_READ);
        MAP.put(AccessRole.PHYSICIAN, clinician);
        MAP.put(AccessRole.NURSE, EnumSet.copyOf(clinician));
        MAP.put(AccessRole.RECEPTION, EnumSet.of(PATIENT_READ, PATIENT_WRITE, HEALTH_CARD_CAPTURE, APPOINTMENT_READ, APPOINTMENT_WRITE,
                FORMS_READ, STAFF_READ, SETTINGS_READ));
    }

    private RolePermissions() {
    }

    public static Set<Permission> of(AccessRole role) {
        return java.util.Collections.unmodifiableSet(MAP.get(role));
    }

    /** In declaration order (the order of the contract table). The role's own set, without per-person grants. */
    public static List<Permission> ordered(AccessRole role) {
        return MAP.get(role).stream().toList();
    }

    /**
     * What one person can do: the role's set plus the per-person additive grants (PRIV-A-23: the privacy officer flag adds
     * {@code AUDIT_READ}, PRIV-A-07 adds {@code RESTRICTION_MANAGE} the same way). In declaration order. Used by
     * {@code StaffContextFilter} and {@code MeController}, the only two places that compute permissions.
     */
    public static List<Permission> effective(AccessRole role, boolean privacyOfficer) {
        EnumSet<Permission> set = EnumSet.copyOf(MAP.get(role));
        if (privacyOfficer) {
            set.add(AUDIT_READ);
            // PRIV-A-07: the person in charge of the protection of information is the natural r.2 art. 4 designated person
            set.add(RESTRICTION_MANAGE);
        }
        return set.stream().toList();
    }
}
