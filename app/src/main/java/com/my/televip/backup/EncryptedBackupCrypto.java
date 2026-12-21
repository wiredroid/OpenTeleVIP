package com.my.televip.backup;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Pure-Java AES-256-GCM passphrase-encrypted backup container (.otvbak).
 * Format: [8-byte magic "OTVBK1\0\0"][16-byte salt][12-byte GCM IV][AES-256-GCM(GZIP(UTF-8 payload))]
 */
public final class EncryptedBackupCrypto {

    private static final byte[] MAGIC = {'O', 'T', 'V', 'B', 'K', '1', 0, 0};
    private static final int SALT_LEN = 16;
    private static final int IV_LEN = 12;
    private static final int TAG_BITS = 128;
    private static final int ITERATIONS = 120_000;
    private static final int KEY_BITS = 256;

    private EncryptedBackupCrypto() {
    }

    public static byte[] encrypt(String plaintext, String passphrase) throws Exception {
        if (plaintext == null) throw new IllegalArgumentException("plaintext is null");
        if (passphrase == null || passphrase.isEmpty()) throw new IllegalArgumentException("passphrase is required");

        byte[] compressed = gzip(plaintext.getBytes(StandardCharsets.UTF_8));
        SecureRandom rng = new SecureRandom();
        byte[] salt = new byte[SALT_LEN];
        byte[] iv = new byte[IV_LEN];
        rng.nextBytes(salt);
        rng.nextBytes(iv);

        SecretKey key = deriveKey(passphrase, salt);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
        cipher.updateAAD(MAGIC);
        byte[] ct = cipher.doFinal(compressed);

        ByteBuffer buf = ByteBuffer.allocate(MAGIC.length + SALT_LEN + IV_LEN + ct.length);
        buf.put(MAGIC).put(salt).put(iv).put(ct);
        return buf.array();
    }

    public static String decrypt(byte[] container, String passphrase) throws Exception {
        if (container == null || container.length < MAGIC.length + SALT_LEN + IV_LEN + 16) {
            throw new IllegalArgumentException("Not a valid OpenTeleVIP encrypted backup");
        }
        if (passphrase == null || passphrase.isEmpty()) {
            throw new IllegalArgumentException("passphrase is required");
        }
        byte[] header = Arrays.copyOfRange(container, 0, MAGIC.length);
        if (!Arrays.equals(header, MAGIC)) {
            throw new IllegalArgumentException("Invalid encrypted backup header");
        }
        int off = MAGIC.length;
        byte[] salt = Arrays.copyOfRange(container, off, off + SALT_LEN);
        off += SALT_LEN;
        byte[] iv = Arrays.copyOfRange(container, off, off + IV_LEN);
        off += IV_LEN;
        byte[] ct = Arrays.copyOfRange(container, off, container.length);

        SecretKey key = deriveKey(passphrase, salt);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
        cipher.updateAAD(MAGIC);
        byte[] compressed = cipher.doFinal(ct);
        return new String(gunzip(compressed), StandardCharsets.UTF_8);
    }

    public static boolean looksLikeEncryptedBackup(byte[] bytes) {
        return bytes != null && bytes.length >= MAGIC.length
                && Arrays.equals(Arrays.copyOfRange(bytes, 0, MAGIC.length), MAGIC);
    }

    private static SecretKey deriveKey(String passphrase, byte[] salt) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(passphrase.toCharArray(), salt, ITERATIONS, KEY_BITS);
        try {
            SecretKeyFactory skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            byte[] keyBytes = skf.generateSecret(spec).getEncoded();
            return new SecretKeySpec(keyBytes, "AES");
        } finally {
            spec.clearPassword();
        }
    }

    private static byte[] gzip(byte[] raw) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream gz = new GZIPOutputStream(out)) {
            gz.write(raw);
        }
        return out.toByteArray();
    }

    private static byte[] gunzip(byte[] gzBytes) throws Exception {
        try (GZIPInputStream gz = new GZIPInputStream(new ByteArrayInputStream(gzBytes));
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = gz.read(buf)) != -1) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }
}
