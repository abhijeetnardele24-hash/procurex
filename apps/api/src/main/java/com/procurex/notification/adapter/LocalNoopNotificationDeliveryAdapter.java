package com.procurex.notification.adapter;

import com.procurex.notification.port.NotificationDeliveryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Safe local/development no-op email delivery adapter when SMTP/Mailpit is intentionally disabled.
 */
@Component
@Profile("!test")
@ConditionalOnExpression("'${procurex.email.adapter:mailpit}' == 'local' or '${procurex.email.adapter:mailpit}' == 'noop'")
public class LocalNoopNotificationDeliveryAdapter implements NotificationDeliveryPort {

    private static final Logger log = LoggerFactory.getLogger(LocalNoopNotificationDeliveryAdapter.class);

    @Override
    public void deliver(String recipientEmail, String subject, String bodyText) {
        if (recipientEmail == null || !recipientEmail.contains("@")) {
            throw new IllegalArgumentException("Invalid email recipient: " + recipientEmail);
        }
        log.info("LocalNoop adapter recorded email for recipient={} subject='{}' (SMTP delivery bypassed)", recipientEmail, subject);
    }
}
