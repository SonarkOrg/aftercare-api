package com.aftercare.aftercareapi.Services;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class PhiCryptoTests {

    private static final String KEY = Base64.getEncoder().encodeToString(new byte[32]);

    @Test
    void roundTrip() {
        PhiCrypto c = new PhiCrypto(KEY);
        String enc = c.encrypt("TREM68541212", 7);
        assertTrue(enc.startsWith("v1:"));
        assertFalse(enc.contains("TREM68541212"));
        assertEquals("TREM68541212", c.decrypt(enc, 7));
    }

    @Test
    void differentPatientIdFails() {
        PhiCrypto c = new PhiCrypto(KEY);
        String enc = c.encrypt("TREM68541212", 7);
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> c.decrypt(enc, 8));
        assertFalse(e.getMessage().contains("TREM"));
    }

    @Test
    void ivIsRandom() {
        PhiCrypto c = new PhiCrypto(KEY);
        assertNotEquals(c.encrypt("TREM68541212", 7), c.encrypt("TREM68541212", 7));
    }

    @Test
    void badKeysFailAtConstruction() {
        assertThrows(IllegalStateException.class, () -> new PhiCrypto(""));
        assertThrows(IllegalStateException.class, () -> new PhiCrypto(null));
        assertThrows(IllegalStateException.class, () -> new PhiCrypto(Base64.getEncoder().encodeToString(new byte[16])));
        assertThrows(IllegalStateException.class, () -> new PhiCrypto("not base64 !!"));
    }

    @Test
    void keyedHashIsDeterministic64LowercaseHex() {
        PhiCrypto c = new PhiCrypto(KEY);
        String h = c.keyedHash("label/a", "TREM68541212");
        assertEquals(h, c.keyedHash("label/a", "TREM68541212"));
        assertEquals(h, new PhiCrypto(KEY).keyedHash("label/a", "TREM68541212"), "same key, same value");
        assertTrue(h.matches("[0-9a-f]{64}"), h);
        assertEquals(c.keyedHash("aftercare/health-number-index/v1", "TREM68541212"), c.blindIndex("TREM68541212"));
        assertNotEquals(c.blindIndex("TREM68541212"), c.blindIndex("TREM68541213"));
    }

    @Test
    void keyedHashDiffersBetweenLabelsKeysAndPlainSha256() throws Exception {
        PhiCrypto c = new PhiCrypto(KEY);
        String h = c.keyedHash("label/a", "TREM68541212");
        assertNotEquals(h, c.keyedHash("label/b", "TREM68541212"));
        byte[] otherKey = new byte[32];
        otherKey[0] = 1;
        assertNotEquals(h, new PhiCrypto(Base64.getEncoder().encodeToString(otherKey)).keyedHash("label/a", "TREM68541212"));
        byte[] sha = java.security.MessageDigest.getInstance("SHA-256").digest("TREM68541212".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertNotEquals(java.util.HexFormat.of().formatHex(sha), h);
    }

    @Test
    void keyedHashFailuresNeverEchoTheInput() {
        PhiCrypto c = new PhiCrypto(KEY);
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> c.keyedHash("label/a", null));
        assertEquals("Index failed", e.getMessage());
        assertThrows(IllegalStateException.class, () -> c.keyedHash(null, "TREM68541212"));
    }
}
