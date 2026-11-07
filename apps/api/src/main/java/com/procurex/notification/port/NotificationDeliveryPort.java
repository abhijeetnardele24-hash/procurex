package com.procurex.notification.port;

public interface NotificationDeliveryPort {
    void deliver(String recipientEmail, String subject, String bodyText);
}

