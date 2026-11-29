package com.procurex.notification;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurex.notification.adapter.ResendNotificationDeliveryAdapter;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ResendNotificationDeliveryAdapterUnitTest {

    private HttpServer server;
    private String endpoint;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        endpoint = "http://127.0.0.1:" + server.getAddress().getPort() + "/emails";
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void deliversHtmlAndTextPayloadWithBearerAndIdempotencyKey() throws Exception {
        AtomicReference<String> authHeader = new AtomicReference<>();
        AtomicReference<String> idempotencyHeader = new AtomicReference<>();
        AtomicReference<String> requestBody = new AtomicReference<>();

        server.createContext("/emails", exchange -> {
            authHeader.set(exchange.getRequestHeaders().getFirst("Authorization"));
            idempotencyHeader.set(exchange.getRequestHeaders().getFirst("Idempotency-Key"));
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] resp = "{\"id\":\"re_123\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, resp.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(resp);
            }
        });

        ResendNotificationDeliveryAdapter adapter = createAdapter("re_test_secret_key");
        adapter.deliver("buyer@acme.io", "PO Approved <script>", "Line 1\nLine 2");

        assertThat(authHeader.get()).isEqualTo("Bearer re_test_secret_key");
        assertThat(idempotencyHeader.get()).startsWith("px-");

        JsonNode json = objectMapper.readTree(requestBody.get());
        assertThat(json.get("from").asText()).isEqualTo("ProcureX <no-reply@procurex.test>");
        assertThat(json.get("to").get(0).asText()).isEqualTo("buyer@acme.io");
        assertThat(json.get("subject").asText()).isEqualTo("PO Approved <script>");
        assertThat(json.get("text").asText()).isEqualTo("Line 1\nLine 2");
        assertThat(json.get("html").asText()).contains("&lt;script&gt;").doesNotContain("<script>");
    }

    @Test
    void retriesOn429AndSucceedsOnSecondAttempt() {
        AtomicInteger attempts = new AtomicInteger(0);
        server.createContext("/emails", exchange -> {
            int attempt = attempts.incrementAndGet();
            int status = attempt == 1 ? 429 : 200;
            byte[] resp = (attempt == 1 ? "{\"message\":\"rate limited\"}" : "{\"id\":\"re_ok\"}").getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, resp.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(resp);
            }
        });

        ResendNotificationDeliveryAdapter adapter = createAdapter("re_test_key");
        adapter.deliver("vendor@acme.io", "RFQ Invitation", "Please review RFQ-101.");

        assertThat(attempts.get()).isEqualTo(2);
    }

    @Test
    void failsFastOn4xxClientErrorWithoutRetryingOrLeakingKey() {
        AtomicInteger attempts = new AtomicInteger(0);
        server.createContext("/emails", exchange -> {
            attempts.incrementAndGet();
            byte[] resp = "{\"message\":\"invalid api key\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(401, resp.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(resp);
            }
        });

        ResendNotificationDeliveryAdapter adapter = createAdapter("re_super_secret_token_999");

        assertThatThrownBy(() -> adapter.deliver("user@acme.io", "Subject", "Body"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("HTTP 401")
                .hasMessageNotContaining("re_super_secret_token_999");

        assertThat(attempts.get()).isEqualTo(1);
    }

    @Test
    void failsFastWhenApiKeyMissing() {
        ResendNotificationDeliveryAdapter adapter = createAdapter("");
        assertThatThrownBy(() -> adapter.deliver("user@acme.io", "Subject", "Body"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("RESEND_API_KEY");
    }

    private ResendNotificationDeliveryAdapter createAdapter(String apiKey) {
        return new ResendNotificationDeliveryAdapter(
                HttpClient.newHttpClient(),
                objectMapper,
                endpoint,
                apiKey,
                "ProcureX <no-reply@procurex.test>",
                0L
        );
    }
}
