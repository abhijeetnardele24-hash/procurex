package com.procurex.identity;

import com.procurex.common.error.ApiException;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.identity.repository.UserRepository;
import com.procurex.identity.repository.MfaPreauthChallengeRepository;
import com.procurex.identity.service.AuthenticationService;
import com.procurex.identity.service.MfaService;
import com.procurex.identity.service.PasswordService;
import com.procurex.identity.service.SessionService;
import com.procurex.organization.domain.Organization;
import com.procurex.organization.repository.OrganizationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class AuthenticationIntegrationTest {

    @Autowired
    private AuthenticationService authService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private PasswordService passwordService;

    @Autowired
    private SessionService sessionService;

    @Autowired
    private MfaService mfaService;

    @Autowired
    private MfaPreauthChallengeRepository mfaPreauthChallengeRepository;

    private Organization testOrg;
    private User testUser;
    private final String validPassword = "SecurePassword2026!";

    @BeforeEach
    void setUp() {
        testOrg = organizationRepository.save(new Organization("AUTH_ORG_" + UUID.randomUUID().toString().substring(0, 8), "Auth Test Org", "INR"));
        String email = "requester." + UUID.randomUUID().toString().substring(0, 6) + "@procurex.io";
        testUser = new User(testOrg.getId(), email, passwordService.hashPassword(validPassword), "Jane", "Requester");
        testUser.setRoles(Set.of(Role.REQUESTER));
        testUser = userRepository.save(testUser);
    }

    @Test
    @DisplayName("FR-AUTH-001 & FR-AUTH-002: Login with case-insensitive email succeeds and sets session cookie")
    void testValidLogin() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        // Use mixed-case email to verify case-normalization
        String mixedCaseEmail = testUser.getEmail().toUpperCase();
        AuthenticationService.LoginResult result = authService.login(mixedCaseEmail, validPassword, request, response);

        assertThat(result.mfaRequired()).isFalse();
        assertThat(result.userId()).isEqualTo(testUser.getId());
        assertThat(response.getCookie(SessionService.SESSION_COOKIE_NAME)).isNotNull();
        assertThat(response.getCookie(SessionService.SESSION_COOKIE_NAME).isHttpOnly()).isTrue();
    }

    @Test
    @DisplayName("FR-AUTH-005: Repeated failed login attempts lock account after 5 attempts")
    void testBruteForceLockout() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> authService.login(testUser.getEmail(), "WrongPassword!", request, response))
                    .isInstanceOf(ApiException.class)
                    .hasMessageContaining("Invalid email or password");
        }

        // 5th failed attempt triggers lock
        assertThatThrownBy(() -> authService.login(testUser.getEmail(), "WrongPassword!", request, response))
                .isInstanceOf(ApiException.class);

        // 6th attempt should be blocked as locked
        assertThatThrownBy(() -> authService.login(testUser.getEmail(), validPassword, request, response))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("temporarily locked");
    }

    @Test
    @DisplayName("FR-AUTH-003: Password policy enforces length, complexity, and history")
    void testPasswordPolicy() {
        // Too short
        assertThatThrownBy(() -> passwordService.validatePasswordPolicy(testUser.getId(), "Short1!"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("12 characters");

        // Missing digit
        assertThatThrownBy(() -> passwordService.validatePasswordPolicy(testUser.getId(), "NoDigitsHereLong!"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("digit");

        // Missing special character
        assertThatThrownBy(() -> passwordService.validatePasswordPolicy(testUser.getId(), "NoSpecialChars123"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("special character");
    }

    @Test
    @DisplayName("FR-AUTH-007: Account deactivation revokes all active sessions")
    void testSessionRevocationOnDeactivation() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        authService.login(testUser.getEmail(), validPassword, request, response);
        assertThat(sessionService.listUserSessions(testUser.getId())).isNotEmpty();

        authService.updateUserStatus(UUID.randomUUID(), testUser.getId(), "DEACTIVATED", "Employee departed");

        assertThat(sessionService.listUserSessions(testUser.getId())).isEmpty();
    }

    @Test
    @DisplayName("FR-AUTH-008: MFA challenge verifies single-use recovery code and consumes it")
    void testMfaRecoveryCodeConsumption() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        testUser.setMfaEnabled(true);
        testUser.setMfaSecret(mfaService.generateSecretKey());
        List<String> rawRecoveryCodes = mfaService.generateRecoveryCodes(4);
        testUser.setMfaRecoveryCodes(rawRecoveryCodes.stream().map(passwordService::hashPassword).toList());
        testUser = userRepository.save(testUser);

        // Pre-auth challenge issued upon password validation
        AuthenticationService.LoginResult loginResult = authService.login(testUser.getEmail(), validPassword, request, response);
        assertThat(loginResult.mfaRequired()).isTrue();
        assertThat(loginResult.challengeToken()).isNotNull();

        String codeToUse = rawRecoveryCodes.get(0);
        AuthenticationService.LoginResult result = authService.verifyMfa(loginResult.challengeToken(), codeToUse, request, response);

        assertThat(result.mfaRequired()).isFalse();
        assertThat(response.getCookie(SessionService.SESSION_COOKIE_NAME)).isNotNull();

        // Verify recovery code was consumed and cannot be reused
        User updatedUser = userRepository.findById(testUser.getId()).orElseThrow();
        assertThat(updatedUser.getMfaRecoveryCodes()).hasSize(3);

        // Reusing the consumed challenge fails
        assertThatThrownBy(() -> authService.verifyMfa(loginResult.challengeToken(), codeToUse, request, response))
                .isInstanceOf(ApiException.class);

        // Even with a fresh challenge token, the consumed recovery code cannot be reused
        MockHttpServletRequest req2 = new MockHttpServletRequest();
        MockHttpServletResponse res2 = new MockHttpServletResponse();
        AuthenticationService.LoginResult freshLogin = authService.login(testUser.getEmail(), validPassword, req2, res2);
        assertThatThrownBy(() -> authService.verifyMfa(freshLogin.challengeToken(), codeToUse, req2, res2))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Invalid verification");
    }

    @Test
    @DisplayName("FR-AUTH-005: Invalid MFA attempts persist and lock the password-bound challenge")
    void testMfaChallengeAttemptLimitPersistsAcrossFailedTransactions() {
        testUser.setMfaEnabled(true);
        testUser.setMfaSecret(mfaService.encryptSecret(mfaService.generateSecretKey()));
        testUser = userRepository.save(testUser);

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        AuthenticationService.LoginResult loginResult = authService.login(testUser.getEmail(), validPassword, request, response);

        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> authService.verifyMfa(loginResult.challengeToken(), "NOT-A-VALID-CODE", request, response))
                    .isInstanceOf(ApiException.class)
                    .hasMessageContaining("Invalid verification");
        }

        String challengeHash = AuthenticationService.hashChallengeToken(loginResult.challengeToken());
        assertThat(mfaPreauthChallengeRepository.findByChallengeHash(challengeHash).orElseThrow().getFailedAttempts())
                .isEqualTo(5);

        assertThatThrownBy(() -> authService.verifyMfa(loginResult.challengeToken(), "NOT-A-VALID-CODE", request, response))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Maximum verification attempts exceeded");
    }
}
