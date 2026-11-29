package com.procurex.document;

import com.procurex.common.error.ApiException;
import com.procurex.document.adapter.S3CompatibleStorageAdapter;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Executed in CI against a live MinIO S3-compatible container via -Dtest=S3MinioStorageVerify.
 */
class S3MinioStorageVerify {

    @Test
    void exercisesFullS3LifecycleAndErrorMappingAgainstMinio() throws Exception {
        String endpoint = System.getenv().getOrDefault("PROCUREX_MINIO_ENDPOINT", "http://127.0.0.1:9000");
        String accessKey = System.getenv().getOrDefault("PROCUREX_MINIO_ACCESS_KEY", "minioadmin");
        String secretKey = System.getenv().getOrDefault("PROCUREX_MINIO_SECRET_KEY", "minioadmin");
        String bucket = System.getenv().getOrDefault("PROCUREX_MINIO_BUCKET", "procurex-ci-docs");

        try (S3Client adminClient = S3Client.builder()
                .endpointOverride(URI.create(endpoint))
                .region(Region.US_EAST_1)
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey)))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .build()) {
            try {
                adminClient.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
            } catch (Exception ignored) {
                // Bucket may already exist
            }
        }

        S3CompatibleStorageAdapter adapter = new S3CompatibleStorageAdapter(
                bucket, "us-east-1", endpoint, accessKey, secretKey);
        S3CompatibleStorageAdapter badCreds = new S3CompatibleStorageAdapter(
                bucket, "us-east-1", endpoint, "WRONG_KEY", "WRONG_SECRET");

        try {
            String key = "org-ci/rfq/sample-minio-doc.pdf";
            byte[] payload = "%PDF-1.4\nProcureX MinIO S3 Verification\n%%EOF".getBytes(StandardCharsets.UTF_8);

            // 1. PUT & HEAD exists
            adapter.upload(key, new ByteArrayInputStream(payload), payload.length, "application/pdf", Map.of("tenant", "ci"));
            assertThat(adapter.exists(key)).isTrue();

            // 2. GET download
            try (var in = adapter.download(key)) {
                assertThat(in.readAllBytes()).isEqualTo(payload);
            }

            // 3. Presigned URL actual HTTP GET against MinIO
            Optional<String> presigned = adapter.getSignedUrl(key, Duration.ofMinutes(5));
            assertThat(presigned).isPresent();
            HttpResponse<byte[]> dl = HttpClient.newHttpClient().send(
                    HttpRequest.newBuilder(URI.create(presigned.get())).GET().build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            assertThat(dl.statusCode()).isEqualTo(200);
            assertThat(dl.body()).isEqualTo(payload);

            // 4. Invalid credentials (403) must throw BAD_GATEWAY, NOT return false / 404
            assertThatThrownBy(() -> badCreds.exists(key))
                    .isInstanceOf(ApiException.class)
                    .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY));

            // 5. DELETE & verify absent (404 -> false / NOT_FOUND)
            adapter.delete(key);
            assertThat(adapter.exists(key)).isFalse();
            assertThatThrownBy(() -> adapter.download(key))
                    .isInstanceOf(ApiException.class)
                    .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
        } finally {
            adapter.close();
            badCreds.close();
        }
    }
}
