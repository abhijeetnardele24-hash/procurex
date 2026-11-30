package com.procurex.notification.adapter;

import com.procurex.notification.port.NotificationDeliveryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;

@Component
@Profile("!test")
@ConditionalOnExpression("'${procurex.email.adapter:mailpit}' == 'mailpit' or '${procurex.email.adapter:mailpit}' == 'smtp'")
public class SmtpNotificationDeliveryAdapter implements NotificationDeliveryPort {

    private static final Logger log = LoggerFactory.getLogger(SmtpNotificationDeliveryAdapter.class);

    private final JavaMailSender mailSender;

    public SmtpNotificationDeliveryAdapter(ObjectProvider<JavaMailSender> mailSenderProvider) {
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (sender == null) {
            JavaMailSenderImpl fallback = new JavaMailSenderImpl();
            fallback.setHost("localhost");
            fallback.setPort(25);
            sender = fallback;
        }
        this.mailSender = sender;
    }

    @Override
    public void deliver(String recipientEmail, String subject, String bodyText) {
        if (recipientEmail == null || !recipientEmail.contains("@")) {
            throw new IllegalArgumentException("Invalid email recipient: " + recipientEmail);
        }
        try {
            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setTo(recipientEmail);
            msg.setSubject(subject);
            msg.setText(bodyText);
            mailSender.send(msg);
            log.info("Email delivered via SMTP to {}", recipientEmail);
        } catch (Exception e) {
            log.error("Failed to deliver email via SMTP to {}: {}", recipientEmail, e.getMessage());
            throw new RuntimeException("SMTP delivery failure: " + e.getMessage(), e);
        }
    }
}
