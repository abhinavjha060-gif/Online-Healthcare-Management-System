package com.healthcare.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PasswordHasherTest {
    private final PasswordHasher hasher = new Pbkdf2PasswordHasher(2_000);

    //the right password is accepted
    @Test
    void roundTripAcceptsTheRightPassword() {
        String stored = hasher.hash("correct horse 9");
        assertTrue(hasher.verify("correct horse 9", stored));
    }

    //a wrong password is rejected
    @Test
    void wrongPasswordFails() {
        String stored = hasher.hash("correct horse 9");
        assertFalse(hasher.verify("correct horse 8", stored));
        assertFalse(hasher.verify("", stored));
    }

    //the same password gives different hashes
    @Test
    void twoHashesOfOnePasswordDiffer() {
        assertNotEquals(hasher.hash("same-password1"), hasher.hash("same-password1"));
    }

    //the stored hash has the pbkdf2 format
    @Test
    void storedFormatIsPbkdf2IterationsSaltHash() {
        String[] parts = hasher.hash("abc12345").split("\\$");
        assertEquals(4, parts.length);
        assertEquals("pbkdf2", parts[0]);
        assertEquals("2000", parts[1]);
    }

    //the default uses 600000 iterations
    @Test
    void defaultUses600000Iterations() {
        assertEquals(600_000, Pbkdf2PasswordHasher.DEFAULT_ITERATIONS);
    }

    //a weaker stored hash needs rehashing
    @Test
    void needsRehashWhenIterationsAreLowerThanToday() {
        String old = new Pbkdf2PasswordHasher(500).hash("abc12345");
        assertTrue(hasher.needsRehash(old));
        assertFalse(hasher.needsRehash(hasher.hash("abc12345")));
        assertTrue(hasher.needsRehash("5e884898da28047151d0e56f8dc62927"));
        assertTrue(hasher.needsRehash(null));
    }

    //malformed hashes never verify
    @Test
    void malformedStoredValuesNeverVerify() {
        assertFalse(hasher.verify("x", "garbage"));
        assertFalse(hasher.verify("x", "pbkdf2$notanumber$AAAA$BBBB"));
        assertFalse(hasher.verify("x", null));
    }

    //verification uses the iteration count stored in the hash
    @Test
    void verifyHonoursTheIterationCountInsideTheStoredHash() {
        String old = new Pbkdf2PasswordHasher(500).hash("abc12345");
        assertTrue(hasher.verify("abc12345", old));
    }
}
