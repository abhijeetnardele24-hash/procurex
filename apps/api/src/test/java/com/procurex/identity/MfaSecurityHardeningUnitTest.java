package com.procurex.identity;

import com.procurex.audit.service.AuditService;
import com.procurex.common.error.ApiException;
import com.procurex.identity.controller.AuthController;
import com.procurex.identity.domain.MfaPreauthChallenge;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.identity.dto.AuthDtos.MfaDisableRequest;
import com.procurex.identity.dto.AuthDtos.MfaEnrollResponse;
import com.procurex.identity.repository.MfaPreauthChallengeRepository;
import com.procurex.identity.repository.PasswordResetTokenRepository;
import com.procurex.identity.repository.UserRepository;
import com.procurex.identity.service.*;
import com.procurex.notification.service.TransactionalEmailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MfaSecurityHardeningUnitTest {

    private MfaEncryptionService encryptionService;
    private MfaService mfaService;
    private UserRepository userRepository;
    private PasswordService passwordService;
    private SessionService sessionService;
    private AuditService auditService;
    private PasswordResetTokenRepository resetTokenRepository;
    private AuthRateLimiter rateLimiter;
    private TransactionalEmailService transactionalEmailService;
    private MfaPreauthChallengeRepository challengeRepository;
    private AuthenticationService authService;
    private AuthController authController;

    private User adminUser;
    private User requesterUser;

    @BeforeEach
    void setUp() {
        encryptionService = new MfaEncryptionService("bWZhLXNlY3JldC1lbmNyeXB0aW9uLWtleS0yMDI2ISE=");
        mfaService = new MfaService(encryptionService);
        userRepository = Mockito.mock(UserRepository.class);
        passwordService = Mockito.mock(PasswordService.class);
        sessionService = Mockito.mock(SessionService.class);
        auditService = Mockito.mock(AuditService.class);
        resetTokenRepository = Mockito.mock(PasswordResetTokenRepository.class);
        rateLimiter = new AuthRateLimiter();
        transactionalEmailService = Mockito.mock(TransactionalEmailService.class);
        challengeRepository = Mockito.mock(MfaPreauthChallengeRepository.class);

        authService = new AuthenticationService(
                userRepository,
                passwordService,
                sessionService,
                mfaService,
                auditService,
                resetTokenRepository,
                rateLimiter,
                transactionalEmailService,
                challengeRepository,
                false
        );

        authController = new AuthController(
                authService,
                mfaService,
                passwordService,
                userRepository,
                auditService,
                transactionalEmailService
        );

        adminUser = new User();
        adminUser.setId(UUID.randomUUID());
        adminUser.setOrganizationId(UUID.randomUUID());
        adminUser.setEmail("admin@procurex.io");
        adminUser.setPasswordHash("$argon2id$mockedhash");
        adminUser.setStatus("ACTIVE");
        adminUser.setRoles(Set.of(Role.ADMINISTRATOR));

        requesterUser = new User();
        requesterUser.setId(UUID.randomUUID());
        requesterUser.setOrganizationId(UUID.randomUUID());
        requesterUser.setEmail("requester@procurex.io");
        requesterUser.setPasswordHash("$argon2id$mockedhash");
        requesterUser.setStatus("ACTIVE");
        requesterUser.setRoles(Set.of(Role.REQUESTER));

        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    @DisplayName("AES-256-GCM envelope encryption and decryption round-trip")
    void testMfaEncryptionEnvelopeAndDecryption() {
        String rawSecret = "JBSWY3DPEHPK3PXP";
        String encrypted = encryptionService.encrypt(rawSecret);

        assertThat(encrypted).startsWith("v1:");
        assertThat(encrypted).isNotEqualTo(rawSecret);

        String decrypted = encryptionService.decrypt(encrypted);
        assertThat(decrypted).isEqualTo(rawSecret);
    }

    @Test
    @DisplayName("Strict 32-byte Base64 key validation: valid key succeeds, 16-byte or bad Base64 fails")
    void testStrict32ByteKeyValidation() {
        // Valid 32-byte Base64
        byte[] valid32 = new byte[32];
        for (int i = 0; i < 32; i++) valid32[i] = (byte) (i + 1);
        String validKey = Base64.getEncoder().encodeToString(valid32);
        MfaEncryptionService validService = new MfaEncryptionService(validKey);
        assertThat(validService.encrypt("TESTSECRET")).startsWith("v1:");

        // 16-byte key (AES-128 length, should be rejected)
        byte[] invalid16 = new byte[16];
        String invalid16Key = Base64.getEncoder().encodeToString(invalid16);
        assertThatThrownBy(() -> new MfaEncryptionService(invalid16Key))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("exactly 32 bytes");

        // Malformed Base64 string
        assertThatThrownBy(() -> new MfaEncryptionService("not-valid-base-64!@#$"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Legacy unencrypted secrets pass through decrypt transparently")
    void testMfaEncryptionHandlesLegacyPlaintext() {
        String legacySecret = "JBSWY3DPEHPK3PXP";
        String decrypted = encryptionService.decrypt(legacySecret);
        assertThat(decrypted).isEqualTo(legacySecret);
    }

    @Test
    @DisplayName("Encrypting already encrypted envelope returns unmodified string")
    void testMfaEncryptionIdempotence() {
        String rawSecret = "JBSWY3DPEHPK3PXP";
        String encrypted = encryptionService.encrypt(rawSecret);
        String doubleEncrypted = encryptionService.encrypt(encrypted);

        assertThat(doubleEncrypted).isEqualTo(encrypted);
    }

    @Test
    @DisplayName("Replay protection rejects reuse of TOTP passcode within current or past time-step")
    void testTotpReplayProtection() {
        User user = new User();
        user.setEmail("user@procurex.io");
        String secret = mfaService.generateSecretKey();
        user.setMfaSecret(secret);

        com.warrenstrange.googleauth.GoogleAuthenticator gAuth = new com.warrenstrange.googleauth.GoogleAuthenticator();
        String plainSecret = encryptionService.decrypt(secret);
        int validTotp = gAuth.getTotpPassword(plainSecret);

        boolean firstUse = mfaService.verifyTotpWithReplayProtection(user, validTotp);
        assertThat(firstUse).isTrue();
        assertThat(user.getMfaLastTotpStep()).isNotNull();

        assertThatThrownBy(() -> mfaService.verifyTotpWithReplayProtection(user, validTotp))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("already been used");
    }

    @Test
    @DisplayName("MFA enrollment isolates secret and recovery codes to pending state without prematurely enabling MFA")
    void testEnrollMfaIsolatesToPendingSecretAndRecoveryCodes() {
        when(userRepository.findById(adminUser.getId())).thenReturn(Optional.of(adminUser));
        when(passwordService.hashPassword(any())).thenReturn("hashed-recovery-code");

        ResponseEntity<MfaEnrollResponse> response = authController.enrollMfa(adminUser);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().secretKey()).isNotBlank();
        assertThat(adminUser.isMfaEnabled()).isFalse();
        assertThat(adminUser.getMfaSecret()).isNull();
        assertThat(adminUser.getMfaPendingSecret()).startsWith("v1:");
        assertThat(adminUser.getMfaPendingRecoveryCodes()).isNotEmpty();
        verify(userRepository).save(adminUser);
    }

    @Test
    @DisplayName("Disabling MFA requires current password and valid code, resets all MFA state")
    void testDisableMfaClearsAllMfaState() {
        adminUser.setMfaEnabled(true);
        adminUser.setMfaSecret("v1:somesecret");
        adminUser.setMfaPendingSecret("v1:pendingsecret");
        adminUser.setMfaLastTotpStep(123456L);
        adminUser.setMfaRecoveryCodes(List.of("hashed:RECOV123"));

        when(userRepository.findById(adminUser.getId())).thenReturn(Optional.of(adminUser));
        when(passwordService.matches("correctPassword", adminUser.getPasswordHash())).thenReturn(true);
        when(passwordService.matches("RECOV123", "hashed:RECOV123")).thenReturn(true);

        ResponseEntity<Map<String, String>> response = authController.disableMfa(adminUser, new MfaDisableRequest("correctPassword", "RECOV123"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(adminUser.isMfaEnabled()).isFalse();
        assertThat(adminUser.getMfaSecret()).isNull();
        assertThat(adminUser.getMfaPendingSecret()).isNull();
        assertThat(adminUser.getMfaLastTotpStep()).isNull();
        assertThat(adminUser.getMfaRecoveryCodes()).isEmpty();
        verify(userRepository).save(adminUser);
    }

    @Test
    @DisplayName("Privileged role MFA policy returns challenge without lockout when admin lacks MFA")
    void testPrivilegedMfaPolicyIssuesChallengeWithoutLockout() {
        authService.setEnforcePrivilegedMfa(true);
        when(userRepository.findByNormalizedEmail("admin@procurex.io")).thenReturn(Optional.of(adminUser));
        when(passwordService.matches("validPassword", adminUser.getPasswordHash())).thenReturn(true);

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        var result = authService.login("admin@procurex.io", "validPassword", request, response);
        assertThat(result.mfaRequired()).isTrue();
        assertThat(result.challengeToken()).isNotNull();
        // Sensitive info hidden until MFA challenge is passed
        assertThat(result.userId()).isNull();
        assertThat(result.roles()).isEmpty();
        verify(challengeRepository).save(any(MfaPreauthChallenge.class));
    }

    @Test
    @DisplayName("Privileged role MFA policy permits requester without MFA")
    void testPrivilegedMfaPolicyAllowsRequester() {
        authService.setEnforcePrivilegedMfa(true);
        when(userRepository.findByNormalizedEmail("requester@procurex.io")).thenReturn(Optional.of(requesterUser));
        when(passwordService.matches("validPassword", requesterUser.getPasswordHash())).thenReturn(true);

        com.procurex.identity.domain.UserSession mockSession = new com.procurex.identity.domain.UserSession();
        mockSession.setSessionToken("sess_token_123");
        when(sessionService.createSession(any(), any(), any(), any(), any())).thenReturn(mockSession);

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        var result = authService.login("requester@procurex.io", "validPassword", request, response);
        assertThat(result.mfaRequired()).isFalse();
        assertThat(result.sessionToken()).isEqualTo("sess_token_123");
    }

    @Test
    @DisplayName("Pre-auth MFA challenge rejects invalid, expired, or over-attempted tokens")
    void testPreauthChallengeValidation() {
        when(challengeRepository.findByChallengeHash(any())).thenReturn(Optional.empty());

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        // Unknown token throws 401
        assertThatThrownBy(() -> authService.verifyMfa("invalid-challenge-token", "123456", request, response))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));

        // Expired token throws 401
        MfaPreauthChallenge expiredChallenge = new MfaPreauthChallenge(adminUser.getId(), "hash", Instant.now().minusSeconds(10), "127.0.0.1", "LOGIN");
        when(challengeRepository.findByChallengeHash(any())).thenReturn(Optional.of(expiredChallenge));
        assertThatThrownBy(() -> authService.verifyMfa("expired-challenge-token", "123456", request, response))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));

        // Excess failed attempts throws 429
        MfaPreauthChallenge lockedChallenge = new MfaPreauthChallenge(adminUser.getId(), "hash", Instant.now().plusSeconds(300), "127.0.0.1", "LOGIN");
        for (int i = 0; i < 5; i++) lockedChallenge.recordFailedAttempt();
        when(challengeRepository.findByChallengeHash(any())).thenReturn(Optional.of(lockedChallenge));
        assertThatThrownBy(() -> authService.verifyMfa("locked-challenge-token", "123456", request, response))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
    }
}
