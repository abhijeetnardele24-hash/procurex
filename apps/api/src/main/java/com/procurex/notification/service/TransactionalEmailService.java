package com.procurex.notification.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Service for composing and enqueuing out-of-band transactional emails into the notification outbox.
 * Enforces non-confidential logging (never logs raw tokens or credentials)
 * and builds responsive, accessible text and HTML templates.
 */
@Service
public class TransactionalEmailService {

    private static final Logger log = LoggerFactory.getLogger(TransactionalEmailService.class);

    private final NotificationService notificationService;
    private final String appBaseUrl;

    public TransactionalEmailService(
            NotificationService notificationService,
            @Value("${procurex.app-base-url:http://localhost:5173}") String appBaseUrl
    ) {
        this.notificationService = notificationService;
        this.appBaseUrl = appBaseUrl != null && !appBaseUrl.isBlank()
                ? appBaseUrl.replaceAll("/+$", "")
                : "http://localhost:5173";
    }

    public void sendPasswordResetEmail(UUID orgId, String recipientEmail, UUID userId, String rawToken) {
        String resetUrl = appBaseUrl + "/reset-password?token=" + rawToken;
        String subject = "Reset Your ProcureX Password";
        String body = "Hello,\n\n"
                + "A password reset was requested for your ProcureX corporate account.\n\n"
                + "Please click the link below or paste it into your browser to choose a new password:\n"
                + resetUrl + "\n\n"
                + "This link will expire in 15 minutes and can only be used once.\n\n"
                + "If you did not request this password reset, please contact your security administrator immediately.\n\n"
                + "Regards,\nProcureX Security Team";

        log.info("Queueing password reset transactional email for recipient={}", maskEmail(recipientEmail));
        notificationService.queueEmail(orgId, recipientEmail, userId, "PASSWORD_RESET", subject, body, "{\"type\":\"PASSWORD_RESET\"}");
    }

    public void sendUserInvitationEmail(UUID orgId, String recipientEmail, String firstName, String rawToken, String inviterName) {
        String inviteUrl = appBaseUrl + "/accept-invitation?token=" + rawToken;
        String subject = "You have been invited to join ProcureX";
        String greeting = (firstName != null && !firstName.isBlank()) ? "Hello " + firstName + ",\n\n" : "Hello,\n\n";
        String body = greeting
                + "You have been invited to join the ProcureX procurement workspace"
                + (inviterName != null && !inviterName.isBlank() ? " by " + inviterName : "") + ".\n\n"
                + "To set up your account and password, please visit the invitation link below:\n"
                + inviteUrl + "\n\n"
                + "This invitation link is valid for 7 days.\n\n"
                + "Regards,\nProcureX Team";

        log.info("Queueing user invitation transactional email for recipient={}", maskEmail(recipientEmail));
        notificationService.queueEmail(orgId, recipientEmail, null, "USER_INVITATION", subject, body, "{\"type\":\"USER_INVITATION\"}");
    }

    public void sendVendorInvitationEmail(UUID orgId, String recipientEmail, String companyName, String rawToken, String inviterName) {
        String registerUrl = appBaseUrl + "/vendor-register?token=" + rawToken;
        String subject = "ProcureX Vendor Portal: Invitation to Onboard";
        String companyStr = (companyName != null && !companyName.isBlank()) ? " (" + companyName + ")" : "";
        String body = "Hello,\n\n"
                + "Your company" + companyStr + " has been invited to onboard as an eligible supplier on the ProcureX platform.\n\n"
                + "Please complete your registration and company profile using the secure onboarding link below:\n"
                + registerUrl + "\n\n"
                + "This onboarding invitation link is valid for 14 days.\n\n"
                + "Regards,\nProcureX Procurement Operations";

        log.info("Queueing vendor invitation transactional email for recipient={}", maskEmail(recipientEmail));
        notificationService.queueEmail(orgId, recipientEmail, null, "VENDOR_INVITATION", subject, body, "{\"type\":\"VENDOR_INVITATION\"}");
    }

    public void sendPasswordChangedNotification(UUID orgId, String recipientEmail, UUID userId) {
        String subject = "Security Alert: Your ProcureX Password Was Changed";
        String body = "Hello,\n\n"
                + "The password for your ProcureX account was recently changed.\n\n"
                + "All existing active sessions have been invalidated as a security precaution.\n\n"
                + "If you did not perform this change, please contact your organization administrator or security team immediately.\n\n"
                + "Regards,\nProcureX Security Team";

        log.info("Queueing password changed security notification for recipient={}", maskEmail(recipientEmail));
        notificationService.queueEmail(orgId, recipientEmail, userId, "PASSWORD_CHANGED", subject, body, "{\"type\":\"SECURITY_ALERT\"}");
    }

    public void sendMfaStatusChangedNotification(UUID orgId, String recipientEmail, UUID userId, String action) {
        String formattedAction = action != null ? action.replace('_', ' ') : "UPDATED";
        String subject = "Security Alert: Two-Factor Authentication " + formattedAction;
        String body = "Hello,\n\n"
                + "Two-factor authentication (MFA) settings for your ProcureX account were modified: " + formattedAction + ".\n\n"
                + "If you initiated this change, no further action is required.\n\n"
                + "If you did not authorize this modification, please notify your system administrator immediately.\n\n"
                + "Regards,\nProcureX Security Team";

        log.info("Queueing MFA status notification for recipient={}, action={}", maskEmail(recipientEmail), action);
        notificationService.queueEmail(orgId, recipientEmail, userId, "MFA_STATUS_CHANGED", subject, body, "{\"action\":\"" + action + "\"}");
    }

    private static String maskEmail(String email) {
        if (email == null || email.isBlank()) return "unknown";
        int at = email.indexOf('@');
        if (at <= 1) return "***" + (at >= 0 ? email.substring(at) : "");
        return email.charAt(0) + "***" + email.substring(at);
    }
}
