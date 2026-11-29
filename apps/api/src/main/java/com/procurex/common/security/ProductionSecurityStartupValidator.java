package com.procurex.common.security;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Enforces production security invariants upon application startup.
 * Fails closed if production profile is active and mandatory security settings
 * (bank key, MFA key, secure cookies, email adapter API key) are missing or set to insecure defaults.
 */
@Component
public class ProductionSecurityStartupValidator {

    private static final Logger log = LoggerFactory.getLogger(ProductionSecurityStartupValidator.class);
    private static final String DEV_INSECURE_BANK_KEY_PLACEHOLDER = "dGhpcy1pcy1hLTMyLWJ5dGUtZW5jcnlwdGlvbi1rZXkhIQ==";

    private final Environment environment;
    private final String bankEncryptionKey;
    private final String mfaEncryptionKey;
    private final boolean sessionCookieSecure;
    private final String emailAdapter;
    private final String resendApiKey;

    public ProductionSecurityStartupValidator(
            Environment environment,
            @Value("${procurex.security.bank-encryption-key:}") String bankEncryptionKey,
            @Value("${procurex.security.mfa-encryption-key:}") String mfaEncryptionKey,
            @Value("${procurex.security.session-cookie-secure:false}") boolean sessionCookieSecure,
            @Value("${procurex.email.adapter:resend}") String emailAdapter,
            @Value("${procurex.email.resend-api-key:}") String resendApiKey
    ) {
        this.environment = environment;
        this.bankEncryptionKey = bankEncryptionKey;
        this.mfaEncryptionKey = mfaEncryptionKey;
        this.sessionCookieSecure = sessionCookieSecure;
        this.emailAdapter = emailAdapter;
        this.resendApiKey = resendApiKey;
    }

    @PostConstruct
    public void validateProductionSecurity() {
        if (!environment.acceptsProfiles(Profiles.of("prod"))) {
            return;
        }

        log.info("Validating mandatory security configuration for production profile...");

        if (bankEncryptionKey == null || bankEncryptionKey.isBlank()
                || DEV_INSECURE_BANK_KEY_PLACEHOLDER.equals(bankEncryptionKey.trim())) {
            throw new IllegalStateException(
                    "Production startup failed: PROCUREX_BANK_ENCRYPTION_KEY must be provided and must not use the insecure development placeholder."
            );
        }

        if (mfaEncryptionKey == null || mfaEncryptionKey.isBlank()) {
            throw new IllegalStateException(
                    "Production startup failed: PROCUREX_MFA_ENCRYPTION_KEY must be configured with a 256-bit encryption key in production."
            );
        }

        if ("bWZhLXNlY3JldC1lbmNyeXB0aW9uLWtleS0yMDI2IQ==".equals(mfaEncryptionKey.trim())) {
            throw new IllegalStateException(
                    "Production startup failed: PROCUREX_MFA_ENCRYPTION_KEY cannot use the development placeholder key in production."
            );
        }

        try {
            byte[] decoded = java.util.Base64.getDecoder().decode(mfaEncryptionKey.trim());
            if (decoded.length != 32) {
                throw new IllegalStateException("Production startup failed: PROCUREX_MFA_ENCRYPTION_KEY must decode to exactly 32 bytes (256 bits). Found: " + decoded.length);
            }
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("Production startup failed: PROCUREX_MFA_ENCRYPTION_KEY must be valid Base64.");
        }

        if (!sessionCookieSecure) {
            throw new IllegalStateException(
                    "Production startup failed: SESSION_COOKIE_SECURE must be true in production."
            );
        }

        if ("resend".equalsIgnoreCase(emailAdapter) && (resendApiKey == null || resendApiKey.isBlank())) {
            throw new IllegalStateException(
                    "Production startup failed: RESEND_API_KEY must be configured when EMAIL_ADAPTER=resend in production."
            );
        }

        log.info("Production security configuration validated successfully.");
    }
}
