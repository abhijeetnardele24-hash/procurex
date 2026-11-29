package com.procurex.notification.adapter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurex.notification.port.NotificationDeliveryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

@Component
@Profile("!test")
@ConditionalOnProperty(name = "procurex.email.adapter", havingValue = "resend")
public class ResendNotificationDeliveryAdapter implements NotificationDeliveryPort {

    private static final Logger log = LoggerFactory.getLogger(ResendNotificationDeliveryAdapter.class);
    private static final String DEFAULT_RESEND_URL = "https://api.resend.com/emails";
    private static final int MAX_ATTEMPTS = 3;

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final URI apiEndpoint;
    private final String apiKey;
    private final String fromEmail;
    private final long retryBaseDelayMs;

    @Autowired
    public ResendNotificationDeliveryAdapter(
            ObjectMapper objectMapper,
            @Value("${procurex.email.resend-api-key:}") String apiKey,
            @Value("${procurex.email.from-email:ProcureX <no-reply@procurex.local>}") String fromEmail) {
        this(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(),
                objectMapper,
                DEFAULT_RESEND_URL,
                apiKey,
                fromEmail,
                150L
        );
    }

    public ResendNotificationDeliveryAdapter(
            HttpClient httpClient,
            ObjectMapper objectMapper,
            String apiEndpoint,
            String apiKey,
            String fromEmail,
            long retryBaseDelayMs) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
        this.apiEndpoint = URI.create(apiEndpoint);
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        this.fromEmail = fromEmail != null && !fromEmail.isBlank() ? fromEmail.trim() : "ProcureX <no-reply@procurex.local>";
        this.retryBaseDelayMs = Math.max(0L, retryBaseDelayMs);
    }

    @Override
    public void deliver(String recipientEmail, String subject, String bodyText) {
        if (apiKey.isBlank()) {
            throw new IllegalStateException("Resend API key (RESEND_API_KEY) is not configured.");
        }
        if (recipientEmail == null || recipientEmail.isBlank()) {
            throw new IllegalArgumentException("Recipient email must not be blank.");
        }

        String safeSubject = subject != null ? subject : "ProcureX Notification";
        String safeBody = bodyText != null ? bodyText : "";
        String htmlBody = renderHtmlEmail(safeSubject, safeBody);
        String idempotencyKey = buildIdempotencyKey(recipientEmail.trim(), safeSubject, safeBody);

        String payloadJson;
        try {
            payloadJson = objectMapper.writeValueAsString(Map.of(
                    "from", fromEmail,
                    "to", List.of(recipientEmail.trim()),
                    "subject", safeSubject,
                    "text", safeBody,
                    "html", htmlBody
            ));
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize Resend email payload", e);
        }

        HttpRequest request = HttpRequest.newBuilder(apiEndpoint)
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .header("Idempotency-Key", idempotencyKey)
                .POST(HttpRequest.BodyPublishers.ofString(payloadJson, StandardCharsets.UTF_8))
                .build();

        RuntimeException lastError = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                int status = response.statusCode();
                if (status >= 200 && status < 300) {
                    log.info("Resend email delivered to {} (status={})", recipientEmail.trim(), status);
                    return;
                }
                boolean retryable = status == 429 || status >= 500;
                String msg = "Resend delivery failed with HTTP " + status;
                if (!retryable) {
                    throw new IllegalStateException(msg);
                }
                lastError = new IllegalStateException(msg);
            } catch (IOException e) {
                lastError = new IllegalStateException("Resend transport I/O error: " + e.getMessage(), e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Resend email delivery interrupted", e);
            }

            if (attempt < MAX_ATTEMPTS && retryBaseDelayMs > 0) {
                try {
                    Thread.sleep(retryBaseDelayMs * attempt);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Resend email retry interrupted", e);
                }
            }
        }

        throw lastError != null ? lastError : new IllegalStateException("Resend delivery failed after retries");
    }

    static String renderHtmlEmail(String subject, String bodyText) {
        String escapedSubject = HtmlUtils.htmlEscape(subject);
        String escapedBody = HtmlUtils.htmlEscape(bodyText).replace("\r\n", "\n").replace("\n", "<br/>");
        return "<!DOCTYPE html><html><body style=\"font-family:Inter,Segoe UI,Arial,sans-serif;background:#F2EEE6;color:#1D221C;padding:24px;\">"
                + "<div style=\"max-width:600px;margin:0 auto;background:#FFFFFF;border:1px solid #D9DFD6;border-radius:10px;padding:24px;\">"
                + "<div style=\"font-size:12px;font-weight:700;letter-spacing:0.08em;text-transform:uppercase;color:#195C4A;margin-bottom:8px;\">ProcureX Enterprise</div>"
                + "<h2 style=\"margin:0 0 12px 0;font-size:18px;color:#1D221C;\">" + escapedSubject + "</h2>"
                + "<div style=\"font-size:14px;line-height:1.6;color:#333731;\">" + escapedBody + "</div>"
                + "<hr style=\"border:none;border-top:1px solid #E5E8E2;margin:20px 0;\"/>"
                + "<div style=\"font-size:12px;color:#565C52;\">Automated operational notification from ProcureX. Do not share confidential tokens.</div>"
                + "</div></body></html>";
    }

    private static String buildIdempotencyKey(String recipient, String subject, String body) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest((recipient + "\n" + subject + "\n" + body).getBytes(StandardCharsets.UTF_8));
            return "px-" + HexFormat.of().formatHex(digest).substring(0, 32);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
