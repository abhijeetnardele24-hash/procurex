package com.procurex.identity.service;

import com.procurex.identity.domain.UserSession;
import com.procurex.identity.repository.UserSessionRepository;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class SessionService {

    public static final String SESSION_COOKIE_NAME = "px_session";

    private final UserSessionRepository sessionRepository;
    private final SecureRandom secureRandom = new SecureRandom();

    @Value("${procurex.security.session-cookie-secure:false}")
    private boolean cookieSecure;

    @Value("${procurex.security.session-timeout-minutes:30}")
    private int timeoutMinutes;

    public SessionService(UserSessionRepository sessionRepository) {
        this.sessionRepository = sessionRepository;
    }

    @Transactional
    public UserSession createSession(UUID userId, UUID organizationId, String ipAddress,
                                     String userAgent, HttpServletResponse response) {
        byte[] randomBytes = new byte[48];
        secureRandom.nextBytes(randomBytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);

        Instant expiresAt = Instant.now().plus(timeoutMinutes, ChronoUnit.MINUTES);
        UserSession session = new UserSession(token, userId, organizationId, ipAddress, userAgent, expiresAt);
        UserSession saved = sessionRepository.save(session);

        addSessionCookie(response, token);
        return saved;
    }

    @Transactional
    public Optional<UserSession> validateAndTouchSession(String sessionToken) {
        if (sessionToken == null || sessionToken.isBlank()) {
            return Optional.empty();
        }

        Optional<UserSession> optSession = sessionRepository.findBySessionToken(sessionToken);
        if (optSession.isEmpty()) {
            return Optional.empty();
        }

        UserSession session = optSession.get();
        if (session.isExpired()) {
            sessionRepository.delete(session);
            return Optional.empty();
        }

        // Rolling touch activity
        session.setLastActivityAt(Instant.now());
        session.setExpiresAt(Instant.now().plus(timeoutMinutes, ChronoUnit.MINUTES));
        sessionRepository.save(session);

        return Optional.of(session);
    }

    @Transactional
    public void revokeSession(String sessionToken, HttpServletResponse response) {
        if (sessionToken != null) {
            sessionRepository.deleteBySessionToken(sessionToken);
        }
        clearSessionCookie(response);
    }

    @Transactional
    public void revokeAllUserSessions(UUID userId) {
        sessionRepository.deleteByUserId(userId);
    }

    @Transactional(readOnly = true)
    public List<UserSession> listUserSessions(UUID userId) {
        return sessionRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    public String extractSessionToken(HttpServletRequest request) {
        if (request.getCookies() == null) {
            return null;
        }
        for (Cookie c : request.getCookies()) {
            if (SESSION_COOKIE_NAME.equals(c.getName())) {
                return c.getValue();
            }
        }
        return null;
    }

    public void addSessionCookie(HttpServletResponse response, String token) {
        Cookie cookie = new Cookie(SESSION_COOKIE_NAME, token);
        cookie.setHttpOnly(true);
        cookie.setSecure(cookieSecure);
        cookie.setPath("/");
        cookie.setMaxAge(timeoutMinutes * 60);
        response.addCookie(cookie);
    }

    public void clearSessionCookie(HttpServletResponse response) {
        Cookie cookie = new Cookie(SESSION_COOKIE_NAME, "");
        cookie.setHttpOnly(true);
        cookie.setSecure(cookieSecure);
        cookie.setPath("/");
        cookie.setMaxAge(0);
        response.addCookie(cookie);
    }

    @Scheduled(cron = "0 */15 * * * *")
    @Transactional
    public void cleanupExpiredSessions() {
        sessionRepository.deleteExpiredSessions(Instant.now());
    }
}
