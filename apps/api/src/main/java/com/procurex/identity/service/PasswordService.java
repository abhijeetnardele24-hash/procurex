package com.procurex.identity.service;

import com.procurex.common.error.ApiException;
import com.procurex.identity.domain.PasswordHistory;
import com.procurex.identity.repository.PasswordHistoryRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class PasswordService {

    // Argon2id parameters: saltLength=16, hashLength=32, parallelism=1, memory=65536 (64MB), iterations=3
    private final PasswordEncoder passwordEncoder = new Argon2PasswordEncoder(16, 32, 1, 65536, 3);
    private final PasswordHistoryRepository passwordHistoryRepository;

    private static final Pattern HAS_UPPERCASE = Pattern.compile("[A-Z]");
    private static final Pattern HAS_LOWERCASE = Pattern.compile("[a-z]");
    private static final Pattern HAS_DIGIT = Pattern.compile("[0-9]");
    private static final Pattern HAS_SPECIAL = Pattern.compile("[^a-zA-Z0-9]");

    public PasswordService(PasswordHistoryRepository passwordHistoryRepository) {
        this.passwordHistoryRepository = passwordHistoryRepository;
    }

    public String hashPassword(String rawPassword) {
        return passwordEncoder.encode(rawPassword);
    }

    public boolean matches(String rawPassword, String encodedPassword) {
        return passwordEncoder.matches(rawPassword, encodedPassword);
    }

    public void validatePasswordPolicy(UUID userId, String rawPassword) {
        if (rawPassword == null || rawPassword.length() < 12) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PASSWORD_TOO_SHORT", "Password must be at least 12 characters long.");
        }
        if (!HAS_UPPERCASE.matcher(rawPassword).find()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PASSWORD_REQUIRES_UPPERCASE", "Password must contain at least one uppercase letter.");
        }
        if (!HAS_LOWERCASE.matcher(rawPassword).find()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PASSWORD_REQUIRES_LOWERCASE", "Password must contain at least one lowercase letter.");
        }
        if (!HAS_DIGIT.matcher(rawPassword).find()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PASSWORD_REQUIRES_DIGIT", "Password must contain at least one digit.");
        }
        if (!HAS_SPECIAL.matcher(rawPassword).find()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PASSWORD_REQUIRES_SPECIAL", "Password must contain at least one special character.");
        }

        if (userId != null) {
            List<PasswordHistory> history = passwordHistoryRepository.findTop5ByUserIdOrderByCreatedAtDesc(userId);
            for (PasswordHistory ph : history) {
                if (matches(rawPassword, ph.getPasswordHash())) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "PASSWORD_IN_HISTORY", "Password cannot be one of your last 5 previously used passwords.");
                }
            }
        }
    }

    public void recordPasswordInHistory(UUID userId, String encodedPassword) {
        passwordHistoryRepository.save(new PasswordHistory(userId, encodedPassword));
    }
}
