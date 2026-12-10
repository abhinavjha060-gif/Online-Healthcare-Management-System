package com.healthcare.security;

import com.healthcare.exception.DataAccessException;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

public final class FieldCipher {
    public static final String ENV_KEY = "HEALTHCARE_DATA_KEY";

    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    private static volatile FieldCipher shared;

    private final SecretKeySpec key;

    public FieldCipher(byte[] keyBytes) {
        if (keyBytes == null || keyBytes.length != 32) {
            throw new IllegalArgumentException("AES-256 needs a 32 byte key");
        }
        this.key = new SecretKeySpec(keyBytes, "AES");
    }

    //returns the shared cipher
    public static FieldCipher shared() {
        FieldCipher local = shared;
        if (local == null) {
            synchronized (FieldCipher.class) {
                local = shared;
                if (local == null) {
                    local = new FieldCipher(loadKey());
                    shared = local;
                }
            }
        }
        return local;
    }

    //encrypts a text with AES-GCM
    public String encrypt(String plain) {
        if (plain == null || plain.isEmpty()) {
            return plain;
        }
        try {
            byte[] iv = new byte[IV_BYTES];
            RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] enc = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));

            byte[] out = new byte[iv.length + enc.length];
            System.arraycopy(iv, 0, out, 0, iv.length);
            System.arraycopy(enc, 0, out, iv.length, enc.length);
            return Base64.getEncoder().encodeToString(out);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Encryption failed", e);
        }
    }

    //decrypts a stored text, fails if it was changed or the key is wrong
    public String decrypt(String stored) throws DataAccessException {
        if (stored == null || stored.isEmpty()) {
            return stored;
        }
        try {
            byte[] in = Base64.getDecoder().decode(stored);
            if (in.length < IV_BYTES + TAG_BITS / 8) {
                throw new GeneralSecurityException("too short");
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, in, 0, IV_BYTES));
            byte[] plain = cipher.doFinal(in, IV_BYTES, in.length - IV_BYTES);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new DataAccessException("A stored value failed its integrity check "
                    + "(wrong key or modified data).", e);
        }
    }

    //returns the folder where the app keeps its files
    public static Path appFolder() {
        return Paths.get(System.getProperty("user.home"), ".medicare");
    }

    //loads the key from the environment or key file, creating it if needed
    private static byte[] loadKey() {
        String env = System.getenv(ENV_KEY);
        if (env != null && !env.isBlank()) {
            return keyFromText(env.trim());
        }

        Path file = appFolder().resolve("data.key");
        try {
            if (Files.isRegularFile(file)) {
                return keyFromText(Files.readString(file, StandardCharsets.UTF_8).trim());
            }
            Files.createDirectories(file.getParent());
            byte[] fresh = new byte[32];
            RANDOM.nextBytes(fresh);
            Files.writeString(file, Base64.getEncoder().encodeToString(fresh), StandardCharsets.UTF_8);
            restrictToOwner(file);
            return fresh;
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read or create the data key file " + file
                    + " - set the " + ENV_KEY + " environment variable instead.", e);
        }
    }

    //turns the key text into 32 bytes
    private static byte[] keyFromText(String text) {
        try {
            byte[] raw = Base64.getDecoder().decode(text);
            if (raw.length == 32) {
                return raw;
            }
        } catch (IllegalArgumentException notBase64) {
        }
        try {
            PBEKeySpec spec = new PBEKeySpec(text.toCharArray(),
                    "medicare-field-cipher-v1".getBytes(StandardCharsets.UTF_8), 210_000, 256);
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot derive the data key", e);
        }
    }

    //limits a file to the owner where the system supports it
    static void restrictToOwner(Path file) {
        try {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException | IOException ignored) {
        }
    }
}
