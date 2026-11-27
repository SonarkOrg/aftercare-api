package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.Enums.Permission;
import com.aftercare.aftercareapi.Enums.PrivacyGateKey;
import com.aftercare.aftercareapi.Models.PrivacyGate;
import com.aftercare.aftercareapi.Repositories.PrivacyGateRepository;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.mock.env.MockEnvironment;

import java.time.Clock;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/** Where the privacy switches bite: deployed profiles (and no profile at all), never local or test, unless forced. */
class PrivacyGatesEnforcementTests {

    private static PrivacyGates gates(String profile, String override, boolean rowEnabled) {
        PrivacyGateRepository repo = Mockito.mock(PrivacyGateRepository.class);
        PrivacyGate row = new PrivacyGate();
        row.setEnabled(rowEnabled);
        Mockito.when(repo.findById(Mockito.any())).thenReturn(Optional.of(row));
        MockEnvironment env = new MockEnvironment();
        if (profile != null) env.setActiveProfiles(profile);
        return new PrivacyGates(repo, Mockito.mock(AuditService.class), Clock.systemUTC(), env, override);
    }

    @Test
    void localAndTestAreNotEnforcedSoTheDeskWorksAsToday() {
        for (String p : new String[]{"local", "test"}) {
            PrivacyGates g = gates(p, "", false);
            assertFalse(g.enforced(), p);
            assertTrue(g.isOpen(PrivacyGateKey.NAM_COLLECTION), p);
            assertDoesNotThrow(g::requireNamCollection, p);
            assertTrue(g.permissions(AccessRole.RECEPTION, false).contains(Permission.HEALTH_CARD_CAPTURE), p);
        }
    }

    @Test
    void deployedProfilesAndNoProfileAreEnforcedAndOffByDefault() {
        for (String p : new String[]{"dev", "qa", "staging", "prod", null}) {
            PrivacyGates g = gates(p, "", false);
            assertTrue(g.enforced(), String.valueOf(p));
            assertFalse(g.isOpen(PrivacyGateKey.HEALTH_CARD_CAPTURE), String.valueOf(p));
            var e = assertThrows(com.aftercare.aftercareapi.Exceptions.ApiException.class, g::requireNamCollection);
            assertEquals(409, e.getStatus().value());
            assertEquals("NAM_COLLECTION_OFF", e.getError());
            for (AccessRole role : AccessRole.values()) {
                assertFalse(g.permissions(role, false).contains(Permission.HEALTH_CARD_CAPTURE), role + " " + p);
            }
        }
    }

    @Test
    void aRecordedDecisionOpensTheGateInAProdProfile() {
        PrivacyGates g = gates("prod", "", true);
        assertTrue(g.isOpen(PrivacyGateKey.NAM_COLLECTION));
        assertTrue(g.permissions(AccessRole.RECEPTION, false).contains(Permission.HEALTH_CARD_CAPTURE));
    }

    @Test
    void theOverrideCanOnlyForceEnforcementOn() {
        assertTrue(gates("test", "true", false).enforced());
        assertTrue(gates("local", "true", false).enforced());
        assertTrue(gates("prod", "true", false).enforced());
        assertFalse(gates("test", "false", false).enforced(), "false in test changes nothing");
        assertFalse(gates("local", "false", false).enforced());
        // false can never open the gates of a deployment, nor of an unknown environment (review fix)
        for (String p : new String[]{"dev", "qa", "staging", "prod", null}) {
            assertThrows(IllegalStateException.class, () -> gates(p, "false", false), String.valueOf(p));
        }
        assertThrows(IllegalStateException.class, () -> gates("test", "maybe", false));
    }

    @Test
    void theDecisionReferenceRefusesOnlyAStructurallyValidNumber() {
        assertFalse(HealthNumbers.containsValidHealthNumber("Décision 2026-11-27"));
        assertFalse(HealthNumbers.containsValidHealthNumber("Decision P1 2026-11-27"));
        assertFalse(HealthNumbers.containsValidHealthNumber("ABCD99999999"));
        assertTrue(HealthNumbers.containsValidHealthNumber("vérif TREM 6854 1212"));
        assertTrue(HealthNumbers.containsValidHealthNumber("xTREM-68-54-12-12"));
        assertTrue(HealthNumbers.containsValidHealthNumber("ABCDE TREM68541212"));
        assertFalse(HealthNumbers.containsValidHealthNumber(null));
    }

    @Test
    void theDecisionReferenceIsValidatedBeforeAnyWrite() {
        PrivacyGates g = gates("prod", "", false);
        Actor a = new Actor("test|x", "X");
        assertThrows(com.aftercare.aftercareapi.Exceptions.ApiException.class, () -> g.set(PrivacyGateKey.NAM_COLLECTION, true, null, a));
        assertThrows(com.aftercare.aftercareapi.Exceptions.ApiException.class, () -> g.set(PrivacyGateKey.NAM_COLLECTION, true, "TREM68541212", a));
    }
}
