package com.healthcare.security;

import com.healthcare.exception.DataAccessException;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class FieldCipherTest {

    private static byte[] key(int seed) {
        byte[] k = new byte[32];
        for (int i = 0; i < k.length; i++) {
            k[i] = (byte) (i + seed);
        }
        return k;
    }

    private final FieldCipher cipher = new FieldCipher(key(1));

    @Test
    void roundTripReturnsTheOriginalText() throws Exception {
        String plain = "Viral fever - paracetamol 500 mg ✓";
        String stored = cipher.encrypt(plain);
        assertNotEquals(plain, stored);
        assertEquals(plain, cipher.decrypt(stored));
    }

    @Test
    void sameTextEncryptsDifferentlyEachTime() {
        assertNotEquals(cipher.encrypt("diagnosis"), cipher.encrypt("diagnosis"));
    }

    @Test
    void tamperedCiphertextThrows() {
        byte[] raw = Base64.getDecoder().decode(cipher.encrypt("Asthma"));
        raw[raw.length - 1] ^= 0x01;                                   // flip one bit
        String tampered = Base64.getEncoder().encodeToString(raw);
        assertThrows(DataAccessException.class, () -> cipher.decrypt(tampered));
    }

    @Test
    void wrongKeyThrows() {
        String stored = cipher.encrypt("Asthma");
        assertThrows(DataAccessException.class, () -> new FieldCipher(key(2)).decrypt(stored));
    }

    @Test
    void garbageThrows() {
        assertThrows(DataAccessException.class, () -> cipher.decrypt("not base64 !!"));
        assertThrows(DataAccessException.class, () -> cipher.decrypt("AAAA"));
    }

    @Test
    void nullAndEmptyPassThrough() throws Exception {
        assertNull(cipher.encrypt(null));
        assertEquals("", cipher.encrypt(""));
        assertNull(cipher.decrypt(null));
    }

    @Test
    void keyMustBe32Bytes() {
        assertThrows(IllegalArgumentException.class, () -> new FieldCipher(new byte[16]));
    }
}
