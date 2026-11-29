package com.procurex.identity.service;

import com.procurex.common.error.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class AuthRateLimiter {

    private static final Duration WINDOW = Duration.ofMinutes(1);
    private static final int DEFAULT_MAX_ATTEMPTS_PER_IP = 30;
    private static final int DEFAULT_MAX_ATTEMPTS_PER_ACCOUNT_KEY = 12;
    private static final int MAX_TRACKED_KEYS = 4096;

    private final int maxAttemptsPerIp;
    private final int maxAttemptsPerAccount;
    private final boolean trustForwardedHeaders;
    private final ConcurrentHashMap<String, Deque<Instant>> attemptsByKey = new ConcurrentHashMap<>();

    public AuthRateLimiter() {
        this(DEFAULT_MAX_ATTEMPTS_PER_IP, DEFAULT_MAX_ATTEMPTS_PER_ACCOUNT_KEY, false);
    }

    public AuthRateLimiter(int maxAttemptsPerIp, int maxAttemptsPerAccount) {
        this(maxAttemptsPerIp, maxAttemptsPerAccount, false);
    }

    @Autowired
    public AuthRateLimiter(
            @Value("${procurex.security.rate-limit.max-attempts-per-ip:30}") int maxAttemptsPerIp,
            @Value("${procurex.security.rate-limit.max-attempts-per-account:12}") int maxAttemptsPerAccount,
            @Value("${procurex.security.trust-forwarded-headers:false}") boolean trustForwardedHeaders) {
        this.maxAttemptsPerIp = maxAttemptsPerIp;
        this.maxAttemptsPerAccount = maxAttemptsPerAccount;
        this.trustForwardedHeaders = trustForwardedHeaders;
    }

    public void checkAndRecordLoginAttempt(HttpServletRequest request, String normalizedEmail) {
        String ip = extractClientIp(request);
        Instant now = Instant.now();
        enforce("login:ip:" + ip, maxAttemptsPerIp, now);
        if (normalizedEmail != null && !normalizedEmail.isBlank()) {
            enforce("login:acct:" + normalizedEmail.trim().toLowerCase(Locale.ROOT),
                    maxAttemptsPerAccount, now);
        }
    }

    public void checkAndRecordMfaAttempt(HttpServletRequest request, UUID userId) {
        String ip = extractClientIp(request);
        Instant now = Instant.now();
        enforce("mfa:ip:" + ip, maxAttemptsPerIp, now);
        if (userId != null) {
            enforce("mfa:acct:" + userId, maxAttemptsPerAccount, now);
        }
    }

    public void checkAndRecordPasswordResetAttempt(HttpServletRequest request, String normalizedEmail) {
        String ip = extractClientIp(request);
        Instant now = Instant.now();
        // Stricter rate limit for password reset attempts: max 10/min per IP, 5/min per account
        int resetIpLimit = Math.min(maxAttemptsPerIp, 10);
        int resetAcctLimit = Math.min(maxAttemptsPerAccount, 5);
        enforce("reset:ip:" + ip, resetIpLimit, now);
        if (normalizedEmail != null && !normalizedEmail.isBlank()) {
            enforce("reset:acct:" + normalizedEmail.trim().toLowerCase(Locale.ROOT),
                    resetAcctLimit, now);
        }
    }

    public void checkAndRecordInvitationAttempt(HttpServletRequest request, String email) {
        String ip = extractClientIp(request);
        Instant now = Instant.now();
        int inviteLimit = Math.min(maxAttemptsPerIp, 20);
        enforce("invite:ip:" + ip, inviteLimit, now);
        if (email != null && !email.isBlank()) {
            enforce("invite:acct:" + email.trim().toLowerCase(Locale.ROOT), 5, now);
        }
    }

    public void reset() {
        attemptsByKey.clear();
    }

    private void enforce(String key, int limit, Instant now) {
        if (attemptsByKey.size() > MAX_TRACKED_KEYS) {
            Instant cutoff = now.minus(WINDOW);
            attemptsByKey.entrySet().removeIf(entry -> {
                synchronized (entry.getValue()) {
                    prune(entry.getValue(), cutoff);
                    return entry.getValue().isEmpty();
                }
            });
        }

        Deque<Instant> timestamps = attemptsByKey.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        synchronized (timestamps) {
            prune(timestamps, now.minus(WINDOW));
            if (timestamps.size() >= limit) {
                throw new ApiException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "RATE_LIMITED",
                        "Too many authentication attempts. Please wait a minute and try again."
                );
            }
            timestamps.addLast(now);
        }
    }

    private static void prune(Deque<Instant> timestamps, Instant cutoff) {
        while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(cutoff)) {
            timestamps.removeFirst();
        }
    }

    private String extractClientIp(HttpServletRequest request) {
        if (request == null) {
            return "unknown";
        }
        if (trustForwardedHeaders) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                int comma = forwarded.indexOf(',');
                return (comma > 0 ? forwarded.substring(0, comma) : forwarded).trim();
            }
        }
        String remote = request.getRemoteAddr();
        return remote != null && !remote.isBlank() ? remote : "unknown";
    }
}
