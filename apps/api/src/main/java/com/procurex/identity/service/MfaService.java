package com.procurex.identity.service;

import com.warrenstrange.googleauth.GoogleAuthenticator;
import com.warrenstrange.googleauth.GoogleAuthenticatorKey;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

@Service
public class MfaService {

    private final GoogleAuthenticator gAuth = new GoogleAuthenticator();
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String RECOVERY_CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    public String generateSecretKey() {
        GoogleAuthenticatorKey key = gAuth.createCredentials();
        return key.getKey();
    }

    public boolean verifyCode(String secretKey, int code) {
        return gAuth.authorize(secretKey, code);
    }

    public String getOtpAuthUrl(String appName, String email, String secretKey) {
        return String.format("otpauth://totp/%s:%s?secret=%s&issuer=%s", appName, email, secretKey, appName);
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
