package com.procurex.identity;

import com.procurex.audit.service.AuditService;
import com.procurex.common.error.ApiException;
import com.procurex.identity.controller.AuthController;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.identity.dto.AuthDtos.CurrentPasswordRequest;
import com.procurex.identity.dto.AuthDtos.MfaEnrollResponse;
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
    private AuthenticationService authService;
    private AuthController authController;

    private User adminUser;
    private User requesterUser;

    @BeforeEach
    void setUp() {
        encryptionService = new MfaEncryptionService("dGhpcy1pcy1hLTMyLWJ5dGUtZW5jcnlwdGlvbi1rZXkhIQ==");
        mfaService = new MfaService(encryptionService);
        userRepository = Mockito.mock(UserRepository.class);
        passwordService = Mockito.mock(PasswordService.class);
        sessionService = Mockito.mock(SessionService.class);
        auditService = Mockito.mock(AuditService.class);
        resetTokenRepository = Mockito.mock(PasswordResetTokenRepository.class);
        rateLimiter = new AuthRateLimiter();
        transactionalEmailService = Mockito.mock(TransactionalEmailService.class);

        authService = new AuthenticationService(
                userRepository,
                passwordService,
                sessionService,
                mfaService,
                auditService,
                resetTokenRepository,
                rateLimiter,
                transactionalEmailService,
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
        user.setMfaSecret(encryptionService.encrypt("JBSWY3DPEHPK3PXP"));
        long currentStep = Instant.now().getEpochSecond() / 30;
        user.setMfaLastTotpStep(currentStep);

        assertThatThrownBy(() -> mfaService.verifyTotpWithReplayProtection(user, 123456))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("already been used");
    }

    @Test
    @DisplayName("MFA enrollment isolates secret to pending state without prematurely enabling MFA")
    void testEnrollMfaIsolatesToPendingSecret() {
        when(userRepository.findById(adminUser.getId())).thenReturn(Optional.of(adminUser));
        when(passwordService.hashPassword(any())).thenReturn("hashed-recovery-code");

        ResponseEntity<MfaEnrollResponse> response = authController.enrollMfa(adminUser);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().secretKey()).isNotBlank();
        assertThat(adminUser.isMfaEnabled()).isFalse();
        assertThat(adminUser.getMfaSecret()).isNull();
        assertThat(adminUser.getMfaPendingSecret()).startsWith("v1:");
        verify(userRepository).save(adminUser);
    }

    @Test
    @DisplayName("Disabling MFA resets enabled flag, secrets, replay step, and recovery codes")
    void testDisableMfaClearsAllMfaState() {
        adminUser.setMfaEnabled(true);
        adminUser.setMfaSecret("v1:somesecret");
        adminUser.setMfaPendingSecret("v1:pendingsecret");
        adminUser.setMfaLastTotpStep(123456L);
        adminUser.setMfaRecoveryCodes(List.of("code1", "code2"));

        when(userRepository.findById(adminUser.getId())).thenReturn(Optional.of(adminUser));
        when(passwordService.matches("correctPassword", adminUser.getPasswordHash())).thenReturn(true);

        ResponseEntity<Map<String, String>> response = authController.disableMfa(adminUser, new CurrentPasswordRequest("correctPassword"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(adminUser.isMfaEnabled()).isFalse();
        assertThat(adminUser.getMfaSecret()).isNull();
        assertThat(adminUser.getMfaPendingSecret()).isNull();
        assertThat(adminUser.getMfaLastTotpStep()).isNull();
        assertThat(adminUser.getMfaRecoveryCodes()).isEmpty();
        verify(userRepository).save(adminUser);
    }

    @Test
    @DisplayName("Privileged role MFA policy blocks administrator without MFA when enforced")
    void testPrivilegedMfaPolicyBlocksAdministrator() {
        authService.setEnforcePrivilegedMfa(true);
        when(userRepository.findByNormalizedEmail("admin@procurex.io")).thenReturn(Optional.of(adminUser));
        when(passwordService.matches("validPassword", adminUser.getPasswordHash())).thenReturn(true);

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThatThrownBy(() -> authService.login("admin@procurex.io", "validPassword", request, response))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("mandatory for privileged accounts");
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
}
