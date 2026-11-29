package com.procurex.identity;

import com.procurex.audit.service.AuditService;
import com.procurex.common.error.ApiException;
import com.procurex.identity.controller.AuthController;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.identity.dto.AuthDtos.CurrentPasswordRequest;
import com.procurex.identity.dto.AuthDtos.MfaDisableRequest;
import com.procurex.identity.dto.AuthDtos.MfaRecoveryCodesResponse;
import com.procurex.identity.repository.MfaPreauthChallengeRepository;
import com.procurex.identity.repository.PasswordResetTokenRepository;
import com.procurex.identity.repository.UserRepository;
import com.procurex.identity.service.AuthRateLimiter;
import com.procurex.identity.service.AuthenticationService;
import com.procurex.identity.service.MfaService;
import com.procurex.identity.service.PasswordService;
import com.procurex.identity.service.SessionService;
import com.procurex.notification.service.TransactionalEmailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthSecurityHardeningUnitTest {

    private UserRepository userRepository;
    private PasswordService passwordService;
    private SessionService sessionService;
    private MfaService mfaService;
    private AuditService auditService;
    private PasswordResetTokenRepository resetTokenRepository;
    private AuthRateLimiter rateLimiter;
    private TransactionalEmailService transactionalEmailService;
    private MfaPreauthChallengeRepository challengeRepository;
    private AuthenticationService authService;
    private AuthController authController;

    private User user;

    @BeforeEach
    void setUp() {
        userRepository = Mockito.mock(UserRepository.class);
        passwordService = Mockito.mock(PasswordService.class);
        sessionService = Mockito.mock(SessionService.class);
        mfaService = new MfaService();
        auditService = Mockito.mock(AuditService.class);
        resetTokenRepository = Mockito.mock(PasswordResetTokenRepository.class);
        rateLimiter = new AuthRateLimiter();
        transactionalEmailService = Mockito.mock(TransactionalEmailService.class);
        challengeRepository = Mockito.mock(MfaPreauthChallengeRepository.class);

        authService = new AuthenticationService(
                userRepository, passwordService, sessionService, mfaService,
                auditService, resetTokenRepository, rateLimiter,
                transactionalEmailService, challengeRepository, false);
        authController = new AuthController(
                authService, mfaService, passwordService, userRepository,
                auditService, transactionalEmailService);

        UUID orgId = UUID.randomUUID();
        user = new User(orgId, "sec@procurex.io", "old-hash", "Sam", "Security");
        user.setId(UUID.randomUUID());
        user.setRoles(Set.of(Role.ADMINISTRATOR));
        user.setStatus("ACTIVE");
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void rateLimiterBlocksExcessiveLoginAttemptsWith429() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("203.0.113.42");

        for (int i = 0; i < 12; i++) {
            rateLimiter.checkAndRecordLoginAttempt(req, "target@procurex.io");
        }

        assertThatThrownBy(() -> rateLimiter.checkAndRecordLoginAttempt(req, "target@procurex.io"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
                    assertThat(apiEx.getErrorCode()).isEqualTo("RATE_LIMITED");
                });
    }

    @Test
    void rateLimiterSupportsCustomConfiguredThresholds() {
        AuthRateLimiter customLimiter = new AuthRateLimiter(5, 3);
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("198.51.100.10");

        for (int i = 0; i < 3; i++) {
            customLimiter.checkAndRecordLoginAttempt(req, "custom@procurex.io");
        }
        assertThatThrownBy(() -> customLimiter.checkAndRecordLoginAttempt(req, "custom@procurex.io"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
    }

    @Test
    void changePasswordRejectsIncorrectCurrentPasswordAndAudits() {
        when(passwordService.matches("WrongPass!", "old-hash")).thenReturn(false);

        assertThatThrownBy(() -> authService.changePassword(user, "WrongPass!", "NewStr0ng!Pass#1"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getErrorCode()).isEqualTo("INVALID_CURRENT_PASSWORD"));

        verify(auditService).recordEvent(
                eq(user.getOrganizationId()), eq("PASSWORD_CHANGE_FAILED"), eq(user.getId()),
                eq(user.getEmail()), any(), eq("USER"), eq(user.getId().toString()),
                eq("CHANGE_PASSWORD"), eq("FAILURE"), any(), any());
    }

    @Test
    void changePasswordUpdatesHashAndRecordsHistory() {
        when(passwordService.matches("CurrPass!123", "old-hash")).thenReturn(true);
        when(passwordService.hashPassword("NewStr0ng!Pass#1")).thenReturn("new-hash");

        authService.changePassword(user, "CurrPass!123", "NewStr0ng!Pass#1");

        assertThat(user.getPasswordHash()).isEqualTo("new-hash");
        verify(passwordService).validatePasswordPolicy(user.getId(), "NewStr0ng!Pass#1");
        verify(passwordService).recordPasswordInHistory(user.getId(), "new-hash");
        verify(auditService).recordEvent(
                eq(user.getOrganizationId()), eq("PASSWORD_CHANGED"), eq(user.getId()),
                eq(user.getEmail()), any(), eq("USER"), eq(user.getId().toString()),
                eq("CHANGE_PASSWORD"), eq("SUCCESS"), any(), any());
    }

    @Test
    void disableAndRegenerateMfaRequireCurrentPasswordAndCode() {
        user.setMfaEnabled(true);
        user.setMfaSecret("SECRET123");
        user.setMfaRecoveryCodes(List.of("hashed:RECOV123"));
        when(passwordService.matches("bad", "old-hash")).thenReturn(false);
        when(passwordService.matches("good", "old-hash")).thenReturn(true);
        when(passwordService.matches("RECOV123", "hashed:RECOV123")).thenReturn(true);
        when(passwordService.hashPassword(any())).thenAnswer(inv -> "hashed:" + inv.getArgument(0));

        // Incorrect password fails
        assertThatThrownBy(() -> authController.disableMfa(user, new MfaDisableRequest("bad", "RECOV123")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getErrorCode()).isEqualTo("INVALID_CURRENT_PASSWORD"));

        // Correct password with invalid TOTP/recovery code fails
        assertThatThrownBy(() -> authController.disableMfa(user, new MfaDisableRequest("good", "WRONGCODE")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getErrorCode()).isEqualTo("INVALID_MFA_CODE"));

        // Regenerate recovery codes requires password
        MfaRecoveryCodesResponse regen = authController.regenerateRecoveryCodes(user, new CurrentPasswordRequest("good")).getBody();
        assertThat(regen).isNotNull();
        assertThat(regen.recoveryCodes()).hasSize(8);
        assertThat(user.getMfaRecoveryCodes()).hasSize(8);

        // Re-mock recovery code match with newly generated codes
        String validCode = regen.recoveryCodes().get(0);
        String hashedValid = user.getMfaRecoveryCodes().get(0);
        when(passwordService.matches(validCode, hashedValid)).thenReturn(true);

        // Correct password and valid recovery code succeeds
        authController.disableMfa(user, new MfaDisableRequest("good", validCode));
        assertThat(user.isMfaEnabled()).isFalse();
        assertThat(user.getMfaSecret()).isNull();
        assertThat(user.getMfaRecoveryCodes()).isEmpty();
    }

    @Test
    void accountRateLimitCannotBeBypassedByIpSpoofing() {
        AuthRateLimiter limiter = new AuthRateLimiter(50, 10);
        String targetAccount = "victim@procurex.io";

        // Attacker rotates X-Forwarded-For and remote IP for each request targeting the same account
        for (int i = 0; i < 10; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest();
            req.setRemoteAddr("10.0.0." + i);
            req.addHeader("X-Forwarded-For", "203.0.113." + i);
            limiter.checkAndRecordLoginAttempt(req, targetAccount);
        }

        // 11th attempt with yet another new IP is still blocked under account-level limit
        MockHttpServletRequest req11 = new MockHttpServletRequest();
        req11.setRemoteAddr("10.0.0.99");
        req11.addHeader("X-Forwarded-For", "198.51.100.99");

        assertThatThrownBy(() -> limiter.checkAndRecordLoginAttempt(req11, targetAccount))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
                    assertThat(apiEx.getErrorCode()).isEqualTo("RATE_LIMITED");
                });
    }
}
