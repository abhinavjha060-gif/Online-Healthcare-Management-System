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

/**
 * Field-level encryption for clinical text (AES-256-GCM).
 * <p>Stored form: Base64( 12-byte random IV + ciphertext + 16-byte GCM tag ). GCM is
 * authenticated, so a changed byte makes {@link #decrypt} throw instead of returning garbage.
 * <p>Key source, in this order:
 * <ol>
 *   <li>environment variable <code>HEALTHCARE_DATA_KEY</code> (Base64 of 32 bytes, or any passphrase)</li>
 *   <li>the key file <code>~/.medicare/data.key</code>, generated on the first run, so the
 *       .exe works with no setup</li>
 * </ol>
 * Only MedicalRecordDAO and PatientHealthDAO call this class.
 */
public final class FieldCipher {

    public static final String ENV_KEY = "HEALTHCARE_DATA_KEY";

    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    /** Created once on first use; volatile + synchronized creation = safe to share between threads. */
    private static volatile FieldCipher shared;

    private final SecretKeySpec key;

    /** @param keyBytes exactly 32 bytes */
    public FieldCipher(byte[] keyBytes) {
        if (keyBytes == null || keyBytes.length != 32) {
            throw new IllegalArgumentException("AES-256 needs a 32 byte key");
        }
        this.key = new SecretKeySpec(keyBytes, "AES");
    }

    /** The application-wide cipher (key from the environment variable or the key file). */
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

    /** Null and empty text are stored as they are (nothing to protect). */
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

    /** @throws DataAccessException when the text was tampered with or the key is wrong */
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
            // never include the stored text in the message: it is clinical data
            throw new DataAccessException("A stored value failed its integrity check "
                    + "(wrong key or modified data).", e);
        }
    }

    // ------------------------------------------------------------------
    // key loading
    // ------------------------------------------------------------------

    /** ~/.medicare - shared with DatabaseConnection (db.properties). */
    public static Path appFolder() {
        return Paths.get(System.getProperty("user.home"), ".medicare");
    }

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

    private static byte[] keyFromText(String text) {
        try {
            byte[] raw = Base64.getDecoder().decode(text);
            if (raw.length == 32) {
                return raw;
            }
        } catch (IllegalArgumentException notBase64) {
            // fall through: treat it as a passphrase
        }
        try {
            PBEKeySpec spec = new PBEKeySpec(text.toCharArray(),
                    "medicare-field-cipher-v1".getBytes(StandardCharsets.UTF_8), 210_000, 256);
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot derive the data key", e);
        }
    }

    /** Owner-only permissions where the file system supports it (Windows uses the user profile ACL). */
    static void restrictToOwner(Path file) {
        try {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException | IOException ignored) {
            // not a POSIX file system
        }
    }
}
