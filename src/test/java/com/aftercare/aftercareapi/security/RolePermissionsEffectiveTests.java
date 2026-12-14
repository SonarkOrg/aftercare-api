package com.aftercare.aftercareapi.security;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.Enums.Permission;
import com.aftercare.aftercareapi.config.security.RolePermissions;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The per-person additive grant of PRIV-A-23: the privacy officer flag adds AUDIT_READ and (PRIV-A-07) RESTRICTION_MANAGE and nothing else. */
class RolePermissionsEffectiveTests {

    @Test
    void withoutTheFlagTheRoleSetIsUnchanged() {
        for (AccessRole role : AccessRole.values()) {
            assertEquals(RolePermissions.ordered(role), RolePermissions.effective(role, false), role.name());
        }
    }

    @Test
    void theFlagAddsAuditReadAndRestrictionManageInDeclarationOrderAndNothingElse() {
        List<Permission> nurse = RolePermissions.effective(AccessRole.NURSE, true);
        assertTrue(nurse.contains(Permission.AUDIT_READ));
        assertTrue(nurse.contains(Permission.RESTRICTION_MANAGE));
        assertEquals(RolePermissions.ordered(AccessRole.NURSE).size() + 2, nurse.size());
        assertTrue(nurse.indexOf(Permission.AUDIT_READ) < nurse.indexOf(Permission.RESTRICTION_MANAGE));
        assertTrue(nurse.indexOf(Permission.RESTRICTION_MANAGE) < nurse.indexOf(Permission.STAFF_READ));
        assertTrue(nurse.indexOf(Permission.REPORTS_READ) < nurse.indexOf(Permission.AUDIT_READ));
        assertTrue(nurse.indexOf(Permission.AUDIT_READ) < nurse.indexOf(Permission.STAFF_READ));
        assertFalse(nurse.contains(Permission.STAFF_MANAGE));
        assertFalse(nurse.contains(Permission.SETTINGS_MANAGE));
        assertFalse(nurse.contains(Permission.PATIENT_DELETE));
    }

    @Test
    void receptionWithTheFlagStillHasNoClinicalRead() {
        List<Permission> reception = RolePermissions.effective(AccessRole.RECEPTION, true);
        assertTrue(reception.contains(Permission.AUDIT_READ));
        assertFalse(reception.contains(Permission.CLINICAL_READ));
        assertFalse(reception.contains(Permission.HEALTH_NUMBER_REVEAL));
    }

    @Test
    void adminAlreadyHasEverything() {
        assertEquals(RolePermissions.ordered(AccessRole.ADMIN), RolePermissions.effective(AccessRole.ADMIN, true));
    }
}
