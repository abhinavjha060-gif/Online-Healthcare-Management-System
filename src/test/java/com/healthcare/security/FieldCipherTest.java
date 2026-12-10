package com.healthcare.security;

import com.healthcare.exception.DataAccessException;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class FieldCipherTest {
    //creates a test key from a seed
    private static byte[] key(int seed) {
        byte[] k = new byte[32];
        for (int i = 0; i < k.length; i++) {
            k[i] = (byte) (i + seed);
        }
        return k;
    }

    private final FieldCipher cipher = new FieldCipher(key(1));

    //encrypt then decrypt returns the original text
    @Test
    void roundTripReturnsTheOriginalText() throws Exception {
        String plain = "Viral fever - paracetamol 500 mg ✓";
        String stored = cipher.encrypt(plain);
        assertNotEquals(plain, stored);
        assertEquals(plain, cipher.decrypt(stored));
    }

    //the same text gives different ciphertext each time
    @Test
    void sameTextEncryptsDifferentlyEachTime() {
        assertNotEquals(cipher.encrypt("diagnosis"), cipher.encrypt("diagnosis"));
    }

    //a changed ciphertext fails to decrypt
    @Test
    void tamperedCiphertextThrows() {
        byte[] raw = Base64.getDecoder().decode(cipher.encrypt("Asthma"));
        raw[raw.length - 1] ^= 0x01;
        String tampered = Base64.getEncoder().encodeToString(raw);
        assertThrows(DataAccessException.class, () -> cipher.decrypt(tampered));
    }

    //the wrong key fails to decrypt
    @Test
    void wrongKeyThrows() {
        String stored = cipher.encrypt("Asthma");
        assertThrows(DataAccessException.class, () -> new FieldCipher(key(2)).decrypt(stored));
    }

    //invalid input fails to decrypt
    @Test
    void garbageThrows() {
        assertThrows(DataAccessException.class, () -> cipher.decrypt("not base64 !!"));
        assertThrows(DataAccessException.class, () -> cipher.decrypt("AAAA"));
    }

    //null and empty text are passed through
    @Test
    void nullAndEmptyPassThrough() throws Exception {
        assertNull(cipher.encrypt(null));
        assertEquals("", cipher.encrypt(""));
        assertNull(cipher.decrypt(null));
    }

    //a key that is not 32 bytes is rejected
    @Test
    void keyMustBe32Bytes() {
        assertThrows(IllegalArgumentException.class, () -> new FieldCipher(new byte[16]));
    }
}
