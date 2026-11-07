package com.procurex.notification.adapter;

import com.procurex.notification.port.NotificationDeliveryPort;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Component
@Profile("test")
public class TestNotificationDeliveryAdapter implements NotificationDeliveryPort {

    public record SentMessage(String recipientEmail, String subject, String bodyText) {}

    private final List<SentMessage> deliveredMessages = Collections.synchronizedList(new ArrayList<>());
    private volatile boolean simulateNetworkFailure = false;

    @Override
    public void deliver(String recipientEmail, String subject, String bodyText) {
        if (simulateNetworkFailure) {
            throw new RuntimeException("Simulated SMTP transport network failure / connection timeout");
        }
        if (recipientEmail == null || !recipientEmail.contains("@")) {
            throw new IllegalArgumentException("Invalid email recipient: " + recipientEmail);
        }
        deliveredMessages.add(new SentMessage(recipientEmail, subject, bodyText));
    }

    public void setSimulateNetworkFailure(boolean fail) {
        this.simulateNetworkFailure = fail;
    }

    public List<SentMessage> getDeliveredMessages() {
        return new ArrayList<>(deliveredMessages);
    }

    public void clear() {
        deliveredMessages.clear();
        simulateNetworkFailure = false;
    }
}

