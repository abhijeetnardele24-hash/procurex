package com.procurex.identity.service;

import com.procurex.common.error.ApiException;
import com.procurex.identity.domain.User;
import com.warrenstrange.googleauth.GoogleAuthenticator;
import com.warrenstrange.googleauth.GoogleAuthenticatorKey;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
public class MfaService {

    private final GoogleAuthenticator gAuth = new GoogleAuthenticator();
    private final MfaEncryptionService mfaEncryptionService;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String RECOVERY_CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    @org.springframework.beans.factory.annotation.Autowired
    public MfaService(MfaEncryptionService mfaEncryptionService) {
        this.mfaEncryptionService = mfaEncryptionService != null ? mfaEncryptionService : new MfaEncryptionService("");
    }

    public MfaService() {
        this(new MfaEncryptionService(""));
    }

    public String generateSecretKey() {
        GoogleAuthenticatorKey key = gAuth.createCredentials();
        return key.getKey();
    }

    public String encryptSecret(String plainSecret) {
        return mfaEncryptionService.encrypt(plainSecret);
    }

    public String decryptSecret(String storedSecret) {
        return mfaEncryptionService.decrypt(storedSecret);
    }

    public boolean verifyCode(String secretKey, int code) {
        if (secretKey == null || secretKey.isBlank()) {
            return false;
        }
        String plainSecret = mfaEncryptionService.decrypt(secretKey);
        return gAuth.authorize(plainSecret, code);
    }

    public Long getMatchedTotpStep(String secretKey, int code) {
        if (secretKey == null || secretKey.isBlank()) {
            return null;
        }
        String plainSecret = mfaEncryptionService.decrypt(secretKey);
        long currentStep = Instant.now().getEpochSecond() / 30;
        long[] stepsToCheck = new long[] { currentStep, currentStep - 1, currentStep + 1 };
        for (long step : stepsToCheck) {
            long timeMs = step * 30000L;
            if (gAuth.getTotpPassword(plainSecret, timeMs) == code) {
                return step;
            }
        }
        return null;
    }

    public boolean verifyTotpWithReplayProtection(User user, int code) {
        if (user == null || user.getMfaSecret() == null || user.getMfaSecret().isBlank()) {
            return false;
        }
        Long matchedStep = getMatchedTotpStep(user.getMfaSecret(), code);
        if (matchedStep == null) {
            return false;
        }
        if (user.getMfaLastTotpStep() != null && matchedStep <= user.getMfaLastTotpStep()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "REPLAYED_TOTP_CODE",
                    "This one-time passcode has already been used. Please wait for the next passcode.");
        }
        user.setMfaLastTotpStep(matchedStep);
        return true;
    }

    public boolean verifyPendingTotpWithReplayProtection(User user, int code) {
        if (user == null || user.getMfaPendingSecret() == null || user.getMfaPendingSecret().isBlank()) {
            return false;
        }
        Long matchedStep = getMatchedTotpStep(user.getMfaPendingSecret(), code);
        if (matchedStep == null) {
            return false;
        }
        if (user.getMfaLastTotpStep() != null && matchedStep <= user.getMfaLastTotpStep()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "REPLAYED_TOTP_CODE",
                    "This one-time passcode has already been used. Please wait for the next passcode.");
        }
        user.setMfaLastTotpStep(matchedStep);
        return true;
    }

    public String getOtpAuthUrl(String appName, String email, String secretKey) {
        String plainSecret = mfaEncryptionService.decrypt(secretKey);
        return String.format("otpauth://totp/%s:%s?secret=%s&issuer=%s", appName, email, plainSecret, appName);
    }

    public List<String> generateRecoveryCodes(int count) {
        List<String> codes = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            StringBuilder sb = new StringBuilder(10);
            for (int j = 0; j < 10; j++) {
                sb.append(RECOVERY_CODE_CHARS.charAt(RANDOM.nextInt(RECOVERY_CODE_CHARS.length())));
            }
            codes.add(sb.toString());
        }
        return codes;
    }
}
