package com.procurex.identity.service;

import com.procurex.audit.service.AuditService;
import com.procurex.common.error.ApiException;
import com.procurex.identity.domain.MfaPreauthChallenge;
import com.procurex.identity.domain.PasswordResetToken;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.identity.domain.UserSession;
import com.procurex.identity.dto.AuthDtos.MfaEnrollResponse;
import com.procurex.identity.repository.MfaPreauthChallengeRepository;
import com.procurex.identity.repository.PasswordResetTokenRepository;
import com.procurex.identity.repository.UserRepository;
import com.procurex.notification.service.TransactionalEmailService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class AuthenticationService {

    private final UserRepository userRepository;
    private final PasswordService passwordService;
    private final SessionService sessionService;
    private final MfaService mfaService;
    private final AuditService auditService;
    private final PasswordResetTokenRepository resetTokenRepository;
    private final AuthRateLimiter rateLimiter;
    private final TransactionalEmailService transactionalEmailService;
    private final MfaPreauthChallengeRepository mfaPreauthChallengeRepository;
    private final MfaChallengeFailureRecorder mfaChallengeFailureRecorder;
    private boolean enforcePrivilegedMfa;

    private final SecureRandom secureRandom = new SecureRandom();

    public AuthenticationService(UserRepository userRepository,
                                 PasswordService passwordService,
                                 SessionService sessionService,
                                 MfaService mfaService,
                                 AuditService auditService,
                                 PasswordResetTokenRepository resetTokenRepository,
                                 AuthRateLimiter rateLimiter) {
        this(userRepository, passwordService, sessionService, mfaService, auditService, resetTokenRepository, rateLimiter, null, null, null, false);
    }

    public AuthenticationService(UserRepository userRepository,
                                 PasswordService passwordService,
                                 SessionService sessionService,
                                 MfaService mfaService,
                                 AuditService auditService,
                                 PasswordResetTokenRepository resetTokenRepository,
                                 AuthRateLimiter rateLimiter,
                                 TransactionalEmailService transactionalEmailService) {
        this(userRepository, passwordService, sessionService, mfaService, auditService, resetTokenRepository, rateLimiter, transactionalEmailService, null, null, false);
    }

    public AuthenticationService(UserRepository userRepository,
                                 PasswordService passwordService,
                                 SessionService sessionService,
                                 MfaService mfaService,
                                 AuditService auditService,
                                 PasswordResetTokenRepository resetTokenRepository,
                                 AuthRateLimiter rateLimiter,
                                 TransactionalEmailService transactionalEmailService,
                                 boolean enforcePrivilegedMfa) {
        this(userRepository, passwordService, sessionService, mfaService, auditService, resetTokenRepository, rateLimiter, transactionalEmailService, null, null, enforcePrivilegedMfa);
    }

    public AuthenticationService(UserRepository userRepository,
                                 PasswordService passwordService,
                                 SessionService sessionService,
                                 MfaService mfaService,
                                 AuditService auditService,
                                 PasswordResetTokenRepository resetTokenRepository,
                                 AuthRateLimiter rateLimiter,
                                 TransactionalEmailService transactionalEmailService,
                                 MfaPreauthChallengeRepository mfaPreauthChallengeRepository,
                                 boolean enforcePrivilegedMfa) {
        this(userRepository, passwordService, sessionService, mfaService, auditService, resetTokenRepository,
                rateLimiter, transactionalEmailService, mfaPreauthChallengeRepository, null, enforcePrivilegedMfa);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public AuthenticationService(UserRepository userRepository,
                                 PasswordService passwordService,
                                 SessionService sessionService,
                                 MfaService mfaService,
                                 AuditService auditService,
                                 PasswordResetTokenRepository resetTokenRepository,
                                 AuthRateLimiter rateLimiter,
                                 TransactionalEmailService transactionalEmailService,
                                 MfaPreauthChallengeRepository mfaPreauthChallengeRepository,
                                 MfaChallengeFailureRecorder mfaChallengeFailureRecorder,
                                 @org.springframework.beans.factory.annotation.Value("${procurex.security.enforce-privileged-mfa:false}") boolean enforcePrivilegedMfa) {
        this.userRepository = userRepository;
        this.passwordService = passwordService;
        this.sessionService = sessionService;
        this.mfaService = mfaService;
        this.auditService = auditService;
        this.resetTokenRepository = resetTokenRepository;
        this.rateLimiter = rateLimiter;
        this.transactionalEmailService = transactionalEmailService;
        this.mfaPreauthChallengeRepository = mfaPreauthChallengeRepository;
        this.mfaChallengeFailureRecorder = mfaChallengeFailureRecorder;
        this.enforcePrivilegedMfa = enforcePrivilegedMfa;
    }

    public void setEnforcePrivilegedMfa(boolean enforcePrivilegedMfa) {
        this.enforcePrivilegedMfa = enforcePrivilegedMfa;
    }

    @Transactional(noRollbackFor = ApiException.class)
    public LoginResult login(String email, String rawPassword, HttpServletRequest request, HttpServletResponse response) {
        String normalizedEmail = email != null ? email.trim().toLowerCase(Locale.ROOT) : "";
        rateLimiter.checkAndRecordLoginAttempt(request, normalizedEmail);
        Optional<User> optUser = userRepository.findByNormalizedEmail(normalizedEmail);

        if (optUser.isEmpty()) {
            auditService.recordEvent(null, "AUTH_FAILURE", null, normalizedEmail, null,
                    "USER", "UNKNOWN", "LOGIN", "FAILURE", "Login failed: non-existent email", null);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid email or password.");
        }

        User user = optUser.get();

        if (user.isAccountLocked()) {
            auditService.recordEvent(user.getOrganizationId(), "AUTH_LOCKED", user.getId(), user.getEmail(),
                    null, "USER", user.getId().toString(), "LOGIN", "DENIED", "Login blocked: account temporarily locked", null);
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "ACCOUNT_LOCKED", "Account is temporarily locked due to repeated failed attempts. Please try again later.");
        }

        if (!"ACTIVE".equalsIgnoreCase(user.getStatus())) {
            auditService.recordEvent(user.getOrganizationId(), "AUTH_DENIED", user.getId(), user.getEmail(),
                    null, "USER", user.getId().toString(), "LOGIN", "DENIED", "Login blocked: account status is " + user.getStatus(), null);
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_INACTIVE", "Your account is " + user.getStatus().toLowerCase() + ". Please contact your administrator.");
        }

        if (!passwordService.matches(rawPassword, user.getPasswordHash())) {
            int attempts = user.getFailedLoginAttempts() + 1;
            user.setFailedLoginAttempts(attempts);
            if (attempts >= 5) {
                user.setLockedUntil(Instant.now().plus(15, ChronoUnit.MINUTES));
            }
            userRepository.save(user);

            auditService.recordEvent(user.getOrganizationId(), "AUTH_FAILURE", user.getId(), user.getEmail(),
                    null, "USER", user.getId().toString(), "LOGIN", "FAILURE", "Login failed: incorrect password (attempt " + attempts + ")", null);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid email or password.");
        }

        // Reset failed login attempts on success
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        userRepository.save(user);

        // Check MFA
        if (user.isMfaEnabled()) {
            String challengeToken = createPreauthChallenge(user.getId(), request.getRemoteAddr(), "MFA_LOGIN");
            return new LoginResult(true, false, challengeToken, null, null, null, Set.of(), "MFA verification required.");
        }

        // Check privileged role MFA policy
        if (enforcePrivilegedMfa && !user.isMfaEnabled()) {
            boolean isPrivileged = user.getRoles().contains(Role.ADMINISTRATOR) || user.getRoles().contains(Role.APPROVER);
            if (isPrivileged) {
                auditService.recordEvent(user.getOrganizationId(), "AUTH_MFA_MANDATED", user.getId(), user.getEmail(),
                        user.getRoles().stream().findFirst().map(Role::name).orElse(null),
                        "USER", user.getId().toString(), "LOGIN", "DENIED", "Privileged role requires MFA enrollment", null);
                String challengeToken = createPreauthChallenge(user.getId(), request.getRemoteAddr(), "PRIVILEGED_ENROLLMENT");
                return new LoginResult(true, true, challengeToken, null, null, null, Set.of(),
                        "Multi-factor authentication is mandatory for privileged accounts (Administrator and Approver). Please enroll in MFA before signing in.");
            }
        }

        // Create Session
        UserSession session = sessionService.createSession(user.getId(), user.getOrganizationId(),
                request.getRemoteAddr(), request.getHeader("User-Agent"), response);

        auditService.recordEvent(user.getOrganizationId(), "AUTH_SUCCESS", user.getId(), user.getEmail(),
                user.getRoles().stream().findFirst().map(Role::name).orElse(null),
                "USER", user.getId().toString(), "LOGIN", "SUCCESS", "User authenticated successfully", null);

        return new LoginResult(false, false, null, session.getSessionToken(), user.getId(), user.getEmail(), user.getRoles(), "Login successful.");
    }

    public static String hashChallengeToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm missing", e);
        }
    }

    public String createPreauthChallenge(UUID userId, String ipAddress, String purpose) {
        byte[] randomBytes = new byte[32];
        secureRandom.nextBytes(randomBytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
        String tokenHash = hashChallengeToken(rawToken);

        if (mfaPreauthChallengeRepository != null) {
            mfaPreauthChallengeRepository.purgeOldChallengesForUser(userId, Instant.now());
            Instant expiresAt = Instant.now().plus("PRIVILEGED_ENROLLMENT".equals(purpose) ? 15 : 5, ChronoUnit.MINUTES);
            MfaPreauthChallenge challenge = new MfaPreauthChallenge(userId, tokenHash, expiresAt, ipAddress, purpose);
            mfaPreauthChallengeRepository.save(challenge);
        }
        return rawToken;
    }

    @Transactional
    public LoginResult verifyMfa(String challengeToken, String codeOrRecoveryCode, HttpServletRequest request, HttpServletResponse response) {
        if (challengeToken == null || challengeToken.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CHALLENGE", "MFA challenge token is required.");
        }
        if (codeOrRecoveryCode == null || codeOrRecoveryCode.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "MISSING_CODE", "Verification or recovery code is required.");
        }

        String challengeHash = hashChallengeToken(challengeToken.trim());
        MfaPreauthChallenge challenge = mfaPreauthChallengeRepository != null
                ? mfaPreauthChallengeRepository.findByChallengeHash(challengeHash)
                    .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CHALLENGE", "Invalid or expired MFA challenge."))
                : null;

        if (challenge != null) {
            if (challenge.isConsumed()) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "CHALLENGE_ALREADY_USED", "MFA challenge has already been used. Please sign in again.");
            }
            if (challenge.isExpired()) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "CHALLENGE_EXPIRED", "MFA challenge has expired. Please sign in again.");
            }
            if (challenge.getFailedAttempts() >= 5) {
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "EXCESS_MFA_ATTEMPTS", "Maximum verification attempts exceeded. Please sign in again.");
            }
        }

        UUID targetUserId = challenge != null ? challenge.getUserId() : null;
        if (targetUserId == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CHALLENGE", "Invalid or expired MFA challenge.");
        }

        rateLimiter.checkAndRecordMfaAttempt(request, targetUserId);

        User user = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "User not found."));

        if (!"ACTIVE".equalsIgnoreCase(user.getStatus())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_INACTIVE", "Your account is not active.");
        }

        boolean verified = false;

        // 1. Try numeric TOTP first with atomic replay protection
        try {
            int totpCode = Integer.parseInt(codeOrRecoveryCode.trim());
            if (user.getMfaSecret() != null) {
                Long matchedStep = mfaService.getMatchedTotpStep(user.getMfaSecret(), totpCode);
                if (matchedStep != null) {
                    int updated = userRepository.claimTotpStep(user.getId(), matchedStep);
                    if (updated == 1) {
                        verified = true;
                    } else {
                        throw new ApiException(HttpStatus.UNAUTHORIZED, "REPLAYED_TOTP_CODE",
                                "This one-time passcode has already been used. Please wait for the next passcode.");
                    }
                }
            }
        } catch (NumberFormatException ignored) {}

        // 2. If not verified, try recovery codes with row-level pessimistic write lock
        if (!verified && user.getMfaRecoveryCodes() != null && !user.getMfaRecoveryCodes().isEmpty()) {
            User lockedUser = userRepository.findByIdForUpdate(user.getId()).orElse(user);
            String trimmedCode = codeOrRecoveryCode.trim().toUpperCase(Locale.ROOT);
            int matchIdx = -1;
            for (int i = 0; i < lockedUser.getMfaRecoveryCodes().size(); i++) {
                String hashedCode = lockedUser.getMfaRecoveryCodes().get(i);
                if (passwordService.matches(trimmedCode, hashedCode)) {
                    matchIdx = i;
                    break;
                }
            }
            if (matchIdx >= 0) {
                lockedUser.getMfaRecoveryCodes().remove(matchIdx);
                userRepository.save(lockedUser);
                verified = true;
            }
        }

        if (!verified) {
            if (mfaChallengeFailureRecorder != null) {
                mfaChallengeFailureRecorder.recordFailure(challengeHash, user);
            } else {
                if (mfaPreauthChallengeRepository != null) {
                    mfaPreauthChallengeRepository.incrementFailedAttempts(challengeHash);
                }
                auditService.recordEvent(user.getOrganizationId(), "MFA_FAILURE", user.getId(), user.getEmail(),
                        null, "USER", user.getId().toString(), "MFA_CHALLENGE", "FAILURE", "MFA challenge failed", null);
            }
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_MFA_CODE", "Invalid verification or recovery code.");
        }

        // Atomically consume challenge
        if (mfaPreauthChallengeRepository != null) {
            int consumed = mfaPreauthChallengeRepository.consumeChallenge(challengeHash, Instant.now(), 5);
            if (consumed == 0) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "CHALLENGE_ALREADY_USED", "MFA challenge has already been consumed.");
            }
        }

        UserSession session = sessionService.createSession(user.getId(), user.getOrganizationId(),
                request.getRemoteAddr(), request.getHeader("User-Agent"), response);

        auditService.recordEvent(user.getOrganizationId(), "MFA_SUCCESS", user.getId(), user.getEmail(),
                user.getRoles().stream().findFirst().map(Role::name).orElse(null),
                "USER", user.getId().toString(), "MFA_CHALLENGE", "SUCCESS", "MFA verified successfully", null);

        return new LoginResult(false, false, null, session.getSessionToken(), user.getId(), user.getEmail(), user.getRoles(), "MFA verified successfully.");
    }

    @Transactional
    public MfaEnrollResponse enrollWithChallenge(String challengeToken) {
        if (challengeToken == null || challengeToken.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CHALLENGE", "MFA challenge token is required.");
        }
        String challengeHash = hashChallengeToken(challengeToken.trim());
        MfaPreauthChallenge challenge = mfaPreauthChallengeRepository.findByChallengeHash(challengeHash)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CHALLENGE", "Invalid or expired MFA challenge."));

        if (!"PRIVILEGED_ENROLLMENT".equals(challenge.getPurpose())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INVALID_PURPOSE", "Challenge is not authorized for enrollment.");
        }
        if (challenge.isConsumed() || challenge.isExpired()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "CHALLENGE_EXPIRED", "Enrollment challenge has expired or been consumed.");
        }

        User user = userRepository.findById(challenge.getUserId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found."));

        String secret = mfaService.generateSecretKey();
        String otpUrl = mfaService.getOtpAuthUrl("ProcureX", user.getEmail(), secret);
        List<String> rawRecoveryCodes = mfaService.generateRecoveryCodes(8);

        // Store encrypted pending secret so incomplete enrollment never corrupts existing state
        user.setMfaPendingSecret(mfaService.encryptSecret(secret));
        List<String> hashedCodes = rawRecoveryCodes.stream().map(passwordService::hashPassword).toList();
        user.setMfaPendingRecoveryCodes(hashedCodes);
        userRepository.save(user);

        return new MfaEnrollResponse(secret, otpUrl, rawRecoveryCodes);
    }

    @Transactional
    public LoginResult confirmEnrollmentWithChallenge(String challengeToken, String codeStr, HttpServletRequest request, HttpServletResponse response) {
        if (challengeToken == null || challengeToken.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CHALLENGE", "MFA challenge token is required.");
        }
        if (codeStr == null || codeStr.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "MISSING_CODE", "Verification code is required.");
        }

        String challengeHash = hashChallengeToken(challengeToken.trim());
        MfaPreauthChallenge challenge = mfaPreauthChallengeRepository.findByChallengeHash(challengeHash)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CHALLENGE", "Invalid or expired MFA challenge."));

        if (!"PRIVILEGED_ENROLLMENT".equals(challenge.getPurpose())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INVALID_PURPOSE", "Challenge is not authorized for enrollment confirmation.");
        }
        if (challenge.isConsumed() || challenge.isExpired()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "CHALLENGE_EXPIRED", "Enrollment challenge has expired or been consumed.");
        }

        User user = userRepository.findById(challenge.getUserId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found."));

        if (user.getMfaPendingSecret() == null || user.getMfaPendingSecret().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "NO_PENDING_MFA", "No pending MFA enrollment found. Please start enrollment again.");
        }

        int code;
        try {
            code = Integer.parseInt(codeStr.trim());
        } catch (NumberFormatException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CODE", "Code must be numeric.");
        }

        Long matchedStep = mfaService.getMatchedTotpStep(user.getMfaPendingSecret(), code);
        if (matchedStep == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CODE", "Invalid verification code.");
        }

        int updated = userRepository.claimTotpStep(user.getId(), matchedStep);
        if (updated != 1) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "REPLAYED_TOTP_CODE", "Code already used. Wait for next code.");
        }

        // Commit enrollment to active state
        user.setMfaSecret(user.getMfaPendingSecret());
        user.setMfaPendingSecret(null);
        if (user.getMfaPendingRecoveryCodes() != null && !user.getMfaPendingRecoveryCodes().isEmpty()) {
            user.setMfaRecoveryCodes(user.getMfaPendingRecoveryCodes());
            user.setMfaPendingRecoveryCodes(null);
        }
        user.setMfaEnabled(true);
        userRepository.save(user);

        // Atomically consume challenge
        mfaPreauthChallengeRepository.consumeChallenge(challengeHash, Instant.now(), 5);

        auditService.recordEvent(user.getOrganizationId(), "MFA_ENROLLED", user.getId(),
                user.getEmail(), user.getRoles().stream().findFirst().map(Role::name).orElse(null),
                "USER", user.getId().toString(), "ENROLL_MFA", "SUCCESS", "MFA successfully enrolled via challenge", null);

        UserSession session = sessionService.createSession(user.getId(), user.getOrganizationId(),
                request.getRemoteAddr(), request.getHeader("User-Agent"), response);

        return new LoginResult(false, false, null, session.getSessionToken(), user.getId(), user.getEmail(), user.getRoles(), "MFA successfully enrolled and verified.");
    }

    @Transactional
    public void disableMfa(UUID userId, String currentPassword, String codeOrRecoveryCode) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found."));

        if (!user.isMfaEnabled()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "MFA_NOT_ENABLED", "MFA is not enabled for this account.");
        }

        if (!passwordService.matches(currentPassword, user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CURRENT_PASSWORD", "Current password is incorrect.");
        }

        // Verify current TOTP or recovery code before allowing disable
        boolean verified = false;
        try {
            int totpCode = Integer.parseInt(codeOrRecoveryCode.trim());
            Long matchedStep = mfaService.getMatchedTotpStep(user.getMfaSecret(), totpCode);
            if (matchedStep != null) {
                int updated = userRepository.claimTotpStep(user.getId(), matchedStep);
                if (updated == 1) {
                    verified = true;
                }
            }
        } catch (NumberFormatException ignored) {}

        if (!verified && user.getMfaRecoveryCodes() != null) {
            String trimmedCode = codeOrRecoveryCode.trim().toUpperCase(Locale.ROOT);
            for (int i = 0; i < user.getMfaRecoveryCodes().size(); i++) {
                if (passwordService.matches(trimmedCode, user.getMfaRecoveryCodes().get(i))) {
                    verified = true;
                    break;
                }
            }
        }

        if (!verified) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_MFA_CODE", "Verification code or recovery code is incorrect.");
        }

        user.setMfaEnabled(false);
        user.setMfaSecret(null);
        user.setMfaPendingSecret(null);
        user.setMfaLastTotpStep(null);
        user.setMfaRecoveryCodes(new ArrayList<>());
        user.setMfaPendingRecoveryCodes(new ArrayList<>());
        userRepository.save(user);

        auditService.recordEvent(user.getOrganizationId(), "MFA_DISABLED", user.getId(),
                user.getEmail(), user.getRoles().stream().findFirst().map(Role::name).orElse(null),
                "USER", user.getId().toString(), "DISABLE_MFA", "SUCCESS", "MFA disabled by user", null);
    }

    @Transactional
    public void logout(HttpServletRequest request, HttpServletResponse response) {
        String token = sessionService.extractSessionToken(request);
        if (token != null) {
            sessionService.revokeSession(token, response);
        } else {
            sessionService.clearSessionCookie(response);
        }
    }

    @Transactional
    public void requestPasswordReset(String email) {
        requestPasswordReset(email, null);
    }

    @Transactional
    public void requestPasswordReset(String email, HttpServletRequest request) {
        String normalized = email != null ? email.trim().toLowerCase(Locale.ROOT) : "";
        if (request != null) {
            rateLimiter.checkAndRecordPasswordResetAttempt(request, normalized);
        }
        Optional<User> optUser = userRepository.findByNormalizedEmail(normalized);

        // Always succeed non-enumerating
        if (optUser.isPresent()) {
            User user = optUser.get();
            byte[] rawBytes = new byte[32];
            secureRandom.nextBytes(rawBytes);
            String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(rawBytes);
            String tokenHash = sha256(rawToken);

            Instant expiresAt = Instant.now().plus(15, ChronoUnit.MINUTES);
            PasswordResetToken resetToken = new PasswordResetToken(user.getId(), tokenHash, expiresAt);
            resetTokenRepository.save(resetToken);

            auditService.recordEvent(user.getOrganizationId(), "PASSWORD_RESET_REQUESTED", user.getId(), user.getEmail(),
                    null, "USER", user.getId().toString(), "RESET_PASSWORD", "SUCCESS", "Password reset requested", null);

            if (transactionalEmailService != null) {
                transactionalEmailService.sendPasswordResetEmail(user.getOrganizationId(), user.getEmail(), user.getId(), rawToken);
            }
        }
    }

    @Transactional
    public void completePasswordReset(String rawToken, String newPassword) {
        String tokenHash = sha256(rawToken);
        PasswordResetToken resetToken = resetTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "INVALID_RESET_TOKEN", "Invalid or expired password reset link."));

        if (!resetToken.isValid()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "EXPIRED_RESET_TOKEN", "This password reset link has already been used or has expired.");
        }

        User user = userRepository.findById(resetToken.getUserId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found."));

        passwordService.validatePasswordPolicy(user.getId(), newPassword);
        String newHash = passwordService.hashPassword(newPassword);

        user.setPasswordHash(newHash);
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        userRepository.save(user);

        passwordService.recordPasswordInHistory(user.getId(), newHash);
        resetToken.setUsedAt(Instant.now());
        resetTokenRepository.save(resetToken);

        // Invalidate all existing sessions (FR-AUTH-004, FR-AUTH-007)
        sessionService.revokeAllUserSessions(user.getId());

        auditService.recordEvent(user.getOrganizationId(), "PASSWORD_RESET_COMPLETED", user.getId(), user.getEmail(),
                null, "USER", user.getId().toString(), "RESET_PASSWORD", "SUCCESS", "Password reset completed and all sessions revoked", null);

        if (transactionalEmailService != null) {
            transactionalEmailService.sendPasswordChangedNotification(user.getOrganizationId(), user.getEmail(), user.getId());
        }
    }

    @Transactional
    public void changePassword(User currentUser, String currentPassword, String newPassword) {
        if (currentUser == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required.");
        }
        User user = userRepository.findById(currentUser.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found."));

        if (!passwordService.matches(currentPassword, user.getPasswordHash())) {
            auditService.recordEvent(user.getOrganizationId(), "PASSWORD_CHANGE_FAILED", user.getId(), user.getEmail(),
                    null, "USER", user.getId().toString(), "CHANGE_PASSWORD", "FAILURE",
                    "Current password verification failed", null);
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CURRENT_PASSWORD", "Current password is incorrect.");
        }

        passwordService.validatePasswordPolicy(user.getId(), newPassword);
        String newHash = passwordService.hashPassword(newPassword);
        user.setPasswordHash(newHash);
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        userRepository.save(user);

        passwordService.recordPasswordInHistory(user.getId(), newHash);
        auditService.recordEvent(user.getOrganizationId(), "PASSWORD_CHANGED", user.getId(), user.getEmail(),
                null, "USER", user.getId().toString(), "CHANGE_PASSWORD", "SUCCESS",
                "User changed account password", null);

        if (transactionalEmailService != null) {
            transactionalEmailService.sendPasswordChangedNotification(user.getOrganizationId(), user.getEmail(), user.getId());
        }
    }

    @Transactional
    public void updateUserStatus(UUID actingAdminId, UUID targetUserId, String newStatus, String reason) {
        User target = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Target user not found."));

        String oldStatus = target.getStatus();
        target.setStatus(newStatus.toUpperCase(Locale.ROOT));
        userRepository.save(target);

        // On suspension or deactivation, immediately revoke all active sessions (FR-AUTH-007)
        if ("SUSPENDED".equalsIgnoreCase(newStatus) || "DEACTIVATED".equalsIgnoreCase(newStatus)) {
            sessionService.revokeAllUserSessions(target.getId());
        }

        auditService.recordEvent(target.getOrganizationId(), "USER_STATUS_CHANGED", actingAdminId, null,
                "ADMINISTRATOR", "USER", target.getId().toString(), "UPDATE_STATUS", "SUCCESS",
                "User status changed from " + oldStatus + " to " + newStatus + ". Reason: " + reason, null);
    }

    private String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes());
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 algorithm missing", e);
        }
    }

    public record LoginResult(
        boolean mfaRequired,
        boolean mfaEnrollmentRequired,
        String challengeToken,
        String sessionToken,
        UUID userId,
        String email,
        Set<Role> roles,
        String message
    ) {
        public LoginResult(boolean mfaRequired, String sessionToken, UUID userId, String email, Set<Role> roles, String message) {
            this(mfaRequired, false, null, sessionToken, userId, email, roles, message);
        }
    }
}
