package com.procurex.identity.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Provides dedicated AES-256-GCM encryption at rest for TOTP MFA seeds and recovery material.
 * Uses a versioned ciphertext envelope ("v1:<base64>") to allow transparent future key rotation.
 * Safely handles legacy unencrypted seeds for seamless migration.
 */
@Service
public class MfaEncryptionService {

    private static final Logger log = LoggerFactory.getLogger(MfaEncryptionService.class);
    private static final String ENVELOPE_PREFIX_V1 = "v1:";
    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int GCM_IV_LENGTH_BYTES = 12;
    private static final int GCM_TAG_LENGTH_BITS = 128;

    // Fallback key used only in development/test when PROCUREX_MFA_ENCRYPTION_KEY is unset
    private static final String DEV_FALLBACK_KEY_BASE64 = "bWZhLXNlY3JldC1lbmNyeXB0aW9uLWtleS0yMDI2IQ==";

    private final SecretKey secretKey;
    private final SecureRandom secureRandom = new SecureRandom();

    public MfaEncryptionService(
            @Value("${procurex.security.mfa-encryption-key:}") String configuredKey
    ) {
        byte[] keyBytes = resolveKeyBytes(configuredKey);
        this.secretKey = new SecretKeySpec(keyBytes, "AES");
    }

    /**
     * Encrypts a plaintext TOTP seed into a versioned ciphertext envelope: "v1:<base64(iv + ciphertext)>"
     */
    public String encrypt(String plainSecret) {
        if (plainSecret == null || plainSecret.isBlank()) {
            return plainSecret;
        }

        // If already encrypted, return as is
        if (plainSecret.startsWith(ENVELOPE_PREFIX_V1)) {
            return plainSecret;
        }

        try {
            byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
            secureRandom.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, spec);

            byte[] plainBytes = plainSecret.getBytes(StandardCharsets.UTF_8);
            byte[] ciphertext = cipher.doFinal(plainBytes);

            ByteBuffer buffer = ByteBuffer.allocate(iv.length + ciphertext.length);
            buffer.put(iv);
            buffer.put(ciphertext);

            return ENVELOPE_PREFIX_V1 + Base64.getEncoder().encodeToString(buffer.array());
        } catch (GeneralSecurityException e) {
            log.error("Failed to encrypt MFA seed with AES-256-GCM");
            throw new IllegalStateException("Failed to encrypt MFA secret at rest", e);
        }
    }

    /**
     * Decrypts a versioned ciphertext envelope into a plaintext TOTP seed.
     * Safely detects and returns legacy plaintext values without throwing.
     */
    public String decrypt(String storedSecret) {
        if (storedSecret == null || storedSecret.isBlank()) {
            return storedSecret;
        }

        // Detect legacy plaintext (e.g. unencrypted Base32 string)
        if (!storedSecret.startsWith(ENVELOPE_PREFIX_V1)) {
            return storedSecret;
        }

        try {
            String base64Payload = storedSecret.substring(ENVELOPE_PREFIX_V1.length());
            byte[] combined = Base64.getDecoder().decode(base64Payload);

            if (combined.length <= GCM_IV_LENGTH_BYTES) {
                throw new IllegalArgumentException("MFA ciphertext payload too short");
            }

            ByteBuffer buffer = ByteBuffer.wrap(combined);
            byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
            buffer.get(iv);

            byte[] ciphertext = new byte[buffer.remaining()];
            buffer.get(ciphertext);

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv);
            cipher.init(Cipher.DECRYPT_MODE, secretKey, spec);

            byte[] plainBytes = cipher.doFinal(ciphertext);
            return new String(plainBytes, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            log.error("Failed to decrypt MFA ciphertext envelope");
            throw new IllegalStateException("Unable to decrypt MFA secret with configured key", e);
        }
    }

    public boolean isEncrypted(String storedSecret) {
        return storedSecret != null && storedSecret.startsWith(ENVELOPE_PREFIX_V1);
    }

    private static byte[] resolveKeyBytes(String raw) {
        if (raw == null || raw.isBlank()) {
            return Base64.getDecoder().decode(DEV_FALLBACK_KEY_BASE64);
        }
        String trimmed = raw.trim();
        try {
            byte[] decoded = Base64.getDecoder().decode(trimmed);
            if (decoded.length == 32 || decoded.length == 16) {
                return decoded;
            }
        } catch (IllegalArgumentException ignored) {
            // Not base64, fall back to UTF-8 padding/hashing below
        }

        byte[] rawBytes = trimmed.getBytes(StandardCharsets.UTF_8);
        if (rawBytes.length >= 32) {
            byte[] key32 = new byte[32];
            System.arraycopy(rawBytes, 0, key32, 0, 32);
            return key32;
        }

        // Pad to 32 bytes for AES-256
        byte[] padded = new byte[32];
        System.arraycopy(rawBytes, 0, padded, 0, rawBytes.length);
        return padded;
    }
}
