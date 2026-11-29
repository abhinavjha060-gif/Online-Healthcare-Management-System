package com.healthcare.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PasswordHasherTest {

    private final PasswordHasher hasher = new Pbkdf2PasswordHasher(2_000);

    @Test
    void roundTripAcceptsTheRightPassword() {
        String stored = hasher.hash("correct horse 9");
        assertTrue(hasher.verify("correct horse 9", stored));
    }

    @Test
    void wrongPasswordFails() {
        String stored = hasher.hash("correct horse 9");
        assertFalse(hasher.verify("correct horse 8", stored));
        assertFalse(hasher.verify("", stored));
    }

    @Test
    void twoHashesOfOnePasswordDiffer() {
        assertNotEquals(hasher.hash("same-password1"), hasher.hash("same-password1"));
    }

    @Test
    void storedFormatIsPbkdf2IterationsSaltHash() {
        String[] parts = hasher.hash("abc12345").split("\\$");
        assertEquals(4, parts.length);
        assertEquals("pbkdf2", parts[0]);
        assertEquals("2000", parts[1]);
    }

    @Test
    void defaultUses600000Iterations() {
        assertEquals(600_000, Pbkdf2PasswordHasher.DEFAULT_ITERATIONS);
    }

    @Test
    void needsRehashWhenIterationsAreLowerThanToday() {
        String old = new Pbkdf2PasswordHasher(500).hash("abc12345");
        assertTrue(hasher.needsRehash(old));
        assertFalse(hasher.needsRehash(hasher.hash("abc12345")));
        assertTrue(hasher.needsRehash("5e884898da28047151d0e56f8dc62927"));   // an old unsalted value
        assertTrue(hasher.needsRehash(null));
    }

    @Test
    void malformedStoredValuesNeverVerify() {
        assertFalse(hasher.verify("x", "garbage"));
        assertFalse(hasher.verify("x", "pbkdf2$notanumber$AAAA$BBBB"));
        assertFalse(hasher.verify("x", null));
    }

    @Test
    void verifyHonoursTheIterationCountInsideTheStoredHash() {
        String old = new Pbkdf2PasswordHasher(500).hash("abc12345");
        assertTrue(hasher.verify("abc12345", old));      // still accepted, so login can upgrade it
    }
}
