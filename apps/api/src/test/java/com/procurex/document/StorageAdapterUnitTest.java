package com.procurex.document;

import com.procurex.common.error.ApiException;
import com.procurex.document.adapter.LocalFilesystemStorageAdapter;
import com.procurex.document.adapter.S3CompatibleStorageAdapter;
import com.procurex.document.port.StoragePort;
import com.procurex.document.service.StorageStartupValidator;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StorageAdapterUnitTest {

    @TempDir
    Path tempDir;

    @Test
    void safeKeyNormalizationRejectsTraversalAndBackslashes() {
        assertThat(StoragePort.normalizeSafeKey("/org/req/doc.pdf")).isEqualTo("org/req/doc.pdf");
        assertThatThrownBy(() -> StoragePort.normalizeSafeKey("../etc/passwd")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> StoragePort.normalizeSafeKey("org/../../secret")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> StoragePort.normalizeSafeKey("org\\bad\\key")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> StoragePort.normalizeSafeKey("   ")).isInstanceOf(ApiException.class);
    }

    @Test
    void localAdapterUploadsDownloadsExistsAndDeletesSafely() throws Exception {
        LocalFilesystemStorageAdapter adapter = new LocalFilesystemStorageAdapter(tempDir.toString());
        byte[] content = "ProcureX Attachment Payload".getBytes(StandardCharsets.UTF_8);

        adapter.upload("org1/requisition/doc1_v1.bin", new ByteArrayInputStream(content),
                content.length, "application/pdf", Map.of("k", "v"));
        assertThat(adapter.exists("org1/requisition/doc1_v1.bin")).isTrue();
        assertThat(adapter.getSignedUrl("org1/requisition/doc1_v1.bin", Duration.ofMinutes(5))).isEmpty();

        try (var in = adapter.download("org1/requisition/doc1_v1.bin")) {
            assertThat(in.readAllBytes()).isEqualTo(content);
        }

        adapter.delete("org1/requisition/doc1_v1.bin");
        assertThat(adapter.exists("org1/requisition/doc1_v1.bin")).isFalse();
    }

    @Test
    void s3AdapterSignsRequestsUploadsDownloadsDeletesAndGeneratesPresignedUrl() throws Exception {
        Map<String, byte[]> store = new ConcurrentHashMap<>();
        AtomicReference<String> lastAuthHeader = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            lastAuthHeader.set(exchange.getRequestHeaders().getFirst("Authorization"));
            String path = exchange.getRequestURI().getPath();
            String method = exchange.getRequestMethod();
            switch (method) {
                case "PUT" -> {
                    byte[] body = exchange.getRequestBody().readAllBytes();
                    store.put(path, body);
                    exchange.sendResponseHeaders(200, -1);
                }
                case "GET" -> {
                    byte[] body = store.get(path);
                    if (body == null) {
                        exchange.sendResponseHeaders(404, -1);
                    } else {
                        exchange.sendResponseHeaders(200, body.length);
                        try (OutputStream os = exchange.getResponseBody()) {
                            os.write(body);
                        }
                    }
                }
                case "HEAD" -> exchange.sendResponseHeaders(store.containsKey(path) ? 200 : 404, -1);
                case "DELETE" -> {
                    store.remove(path);
                    exchange.sendResponseHeaders(204, -1);
                }
                default -> exchange.sendResponseHeaders(405, -1);
            }
            exchange.close();
        });
        server.start();

        try {
            int port = server.getAddress().getPort();
            S3CompatibleStorageAdapter s3 = new S3CompatibleStorageAdapter(
                    "procurex-bucket",
                    "us-east-1",
                    "http://127.0.0.1:" + port,
                    "AKIA_TEST_KEY",
                    "SECRET_TEST_KEY"
            );

            byte[] data = "S3 Durable Bytes".getBytes(StandardCharsets.UTF_8);
            s3.upload("org1/rfq/doc_v1.bin", new ByteArrayInputStream(data), data.length, "application/pdf", Map.of());
            assertThat(lastAuthHeader.get()).startsWith("AWS4-HMAC-SHA256 Credential=AKIA_TEST_KEY/");
            assertThat(s3.exists("org1/rfq/doc_v1.bin")).isTrue();

            try (var in = s3.download("org1/rfq/doc_v1.bin")) {
                assertThat(in.readAllBytes()).isEqualTo(data);
            }

            Optional<String> presigned = s3.getSignedUrl("org1/rfq/doc_v1.bin", Duration.ofMinutes(5));
            assertThat(presigned).isPresent();
            assertThat(presigned.get())
                    .contains("X-Amz-Algorithm=AWS4-HMAC-SHA256")
                    .contains("X-Amz-Expires=300")
                    .contains("X-Amz-Signature=");

            s3.delete("org1/rfq/doc_v1.bin");
            assertThat(s3.exists("org1/rfq/doc_v1.bin")).isFalse();
        } finally {
            server.stop(0);
        }
    }

    @Test
    void s3AdapterAndStartupValidatorFailClosedOnInvalidProdConfig() {
        // S3 adapter refuses blank credentials/bucket
        assertThatThrownBy(() -> new S3CompatibleStorageAdapter("", "us-east-1", "", "k", "s"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new S3CompatibleStorageAdapter("bucket", "us-east-1", "", "", "s"))
                .isInstanceOf(IllegalStateException.class);

        LocalFilesystemStorageAdapter local = new LocalFilesystemStorageAdapter(tempDir.toString());

        // Prod profile + local storage fails closed
        MockEnvironment prodEnv = new MockEnvironment().withProperty("spring.profiles.active", "prod");
        prodEnv.setActiveProfiles("prod");
        StorageStartupValidator prodFail = new StorageStartupValidator(prodEnv, local, "local", false);
        assertThatThrownBy(prodFail::validateStorageConfiguration)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("requires STORAGE_TYPE=s3");

        // Dev profile + local storage succeeds
        MockEnvironment devEnv = new MockEnvironment();
        devEnv.setActiveProfiles("dev");
        StorageStartupValidator devOk = new StorageStartupValidator(devEnv, local, "local", false);
        devOk.validateStorageConfiguration();
    }
}
