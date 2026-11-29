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

    // Fallback key used strictly in development/test when PROCUREX_MFA_ENCRYPTION_KEY is unset
    public static final String DEV_FALLBACK_KEY_BASE64 = "bWZhLXNlY3JldC1lbmNyeXB0aW9uLWtleS0yMDI2ISE=";

    private final SecretKey secretKey;
    private final SecureRandom secureRandom = new SecureRandom();
    private final boolean isProd;

    @org.springframework.beans.factory.annotation.Autowired
    public MfaEncryptionService(
            @Value("${procurex.security.mfa-encryption-key:}") String configuredKey,
            @org.springframework.beans.factory.annotation.Autowired(required = false) org.springframework.core.env.Environment environment
    ) {
        this.isProd = environment != null && environment.acceptsProfiles(org.springframework.core.env.Profiles.of("prod"));
        byte[] keyBytes = validateAndResolveKey(configuredKey, this.isProd);
        this.secretKey = new SecretKeySpec(keyBytes, "AES");
    }

    public MfaEncryptionService(String configuredKey) {
        this(configuredKey, null);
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
            if (isProd) {
                throw new IllegalStateException("Plaintext MFA secrets are strictly prohibited in production.");
            }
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

    public static byte[] validateAndResolveKey(String raw, boolean isProd) {
        if (raw == null || raw.isBlank()) {
            if (isProd) {
                throw new IllegalStateException("Production startup failed: PROCUREX_MFA_ENCRYPTION_KEY must be configured with a 32-byte Base64 key.");
            }
            return Base64.getDecoder().decode(DEV_FALLBACK_KEY_BASE64);
        }
        String trimmed = raw.trim();
        if (isProd && DEV_FALLBACK_KEY_BASE64.equals(trimmed)) {
            throw new IllegalStateException("Production startup failed: PROCUREX_MFA_ENCRYPTION_KEY cannot use the development test key in production.");
        }

        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(trimmed);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("PROCUREX_MFA_ENCRYPTION_KEY is malformed: must be valid Base64 encoding.");
        }

        if (decoded.length != 32) {
            throw new IllegalArgumentException("PROCUREX_MFA_ENCRYPTION_KEY must decode to exactly 32 bytes (256 bits). Found length: " + decoded.length);
        }

        return decoded;
    }
}
