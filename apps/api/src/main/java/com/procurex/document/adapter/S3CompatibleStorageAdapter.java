package com.procurex.document.adapter;

import com.procurex.common.error.ApiException;
import com.procurex.document.port.StoragePort;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.io.InputStream;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

/**
 * S3-compatible durable object storage adapter backed by official AWS SDK v2 S3Client and S3Presigner.
 * Supports AWS S3, Cloudflare R2, MinIO, DigitalOcean Spaces, and other S3-compatible APIs.
 */
@Component
@ConditionalOnProperty(name = "procurex.storage.type", havingValue = "s3")
public class S3CompatibleStorageAdapter implements StoragePort {

    private static final Duration CALL_TIMEOUT = Duration.ofSeconds(30);

    private final String bucket;
    private final S3Client s3Client;
    private final S3Presigner s3Presigner;

    public S3CompatibleStorageAdapter(
            @Value("${procurex.storage.s3.bucket:}") String bucket,
            @Value("${procurex.storage.s3.region:us-east-1}") String region,
            @Value("${procurex.storage.s3.endpoint:}") String endpoint,
            @Value("${procurex.storage.s3.access-key-id:}") String accessKeyId,
            @Value("${procurex.storage.s3.secret-access-key:}") String secretAccessKey) {
        this(bucket, region, endpoint, accessKeyId, secretAccessKey, CALL_TIMEOUT);
    }

    public S3CompatibleStorageAdapter(
            String bucket,
            String region,
            String endpoint,
            String accessKeyId,
            String secretAccessKey,
            Duration apiCallTimeout) {
        if (bucket == null || bucket.isBlank()
                || accessKeyId == null || accessKeyId.isBlank()
                || secretAccessKey == null || secretAccessKey.isBlank()) {
            throw new IllegalStateException(
                    "Fail-closed storage initialization error: S3 storage requires AWS_S3_BUCKET, AWS_ACCESS_KEY_ID, and AWS_SECRET_ACCESS_KEY");
        }
        this.bucket = bucket.trim();
        Region awsRegion = Region.of((region == null || region.isBlank()) ? "us-east-1" : region.trim());
        StaticCredentialsProvider creds = StaticCredentialsProvider.create(
                AwsBasicCredentials.create(accessKeyId.trim(), secretAccessKey.trim()));

        String normalizedEndpoint = (endpoint == null || endpoint.isBlank())
                ? null
                : endpoint.trim().replaceAll("/+$", "");

        S3Configuration s3Config = S3Configuration.builder()
                .pathStyleAccessEnabled(normalizedEndpoint != null)
                .chunkedEncodingEnabled(false)
                .build();

        Duration effectiveTimeout = apiCallTimeout != null ? apiCallTimeout : CALL_TIMEOUT;
        ClientOverrideConfiguration overrideConfig = ClientOverrideConfiguration.builder()
                .apiCallTimeout(effectiveTimeout)
                .apiCallAttemptTimeout(effectiveTimeout)
                .build();

        S3ClientBuilder clientBuilder = S3Client.builder()
                .region(awsRegion)
                .credentialsProvider(creds)
                .serviceConfiguration(s3Config)
                .overrideConfiguration(overrideConfig);

        S3Presigner.Builder presignerBuilder = S3Presigner.builder()
                .region(awsRegion)
                .credentialsProvider(creds)
                .serviceConfiguration(s3Config);

        if (normalizedEndpoint != null) {
            URI endpointUri = URI.create(normalizedEndpoint);
            clientBuilder.endpointOverride(endpointUri);
            presignerBuilder.endpointOverride(endpointUri);
        }

        this.s3Client = clientBuilder.build();
        this.s3Presigner = presignerBuilder.build();
    }

    @PreDestroy
    public void close() {
        s3Client.close();
        s3Presigner.close();
    }

    @Override
    public void upload(String key, InputStream content, long contentLength, String contentType, Map<String, String> metadata) {
        String safeKey = StoragePort.normalizeSafeKey(key);
        byte[] payload;
        try {
            payload = content.readAllBytes();
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to read upload stream for S3");
        }

        PutObjectRequest.Builder reqBuilder = PutObjectRequest.builder()
                .bucket(bucket)
                .key(safeKey)
                .contentLength((long) payload.length);
        if (contentType != null && !contentType.isBlank()) {
            reqBuilder.contentType(contentType);
        }
        if (metadata != null && !metadata.isEmpty()) {
            reqBuilder.metadata(metadata);
        }

        try {
            s3Client.putObject(reqBuilder.build(), RequestBody.fromBytes(payload));
        } catch (S3Exception e) {
            throw mapS3Failure("S3 upload failed", e);
        } catch (SdkException e) {
            throw mapSdkFailure("S3 upload failed", e);
        }
    }

    @Override
    public InputStream download(String key) {
        String safeKey = StoragePort.normalizeSafeKey(key);
        try {
            return s3Client.getObject(GetObjectRequest.builder().bucket(bucket).key(safeKey).build());
        } catch (NoSuchKeyException e) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Physical file missing from storage repository");
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                throw new ApiException(HttpStatus.NOT_FOUND, "Physical file missing from storage repository");
            }
            throw mapS3Failure("S3 download failed", e);
        } catch (SdkException e) {
            throw mapSdkFailure("S3 download failed", e);
        }
    }

    @Override
    public boolean exists(String key) {
        String safeKey = StoragePort.normalizeSafeKey(key);
        try {
            s3Client.headObject(HeadObjectRequest.builder().bucket(bucket).key(safeKey).build());
            return true;
        } catch (NoSuchKeyException e) {
            return false;
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                return false;
            }
            throw mapS3Failure("S3 metadata check failed", e);
        } catch (SdkException e) {
            throw mapSdkFailure("S3 metadata check failed", e);
        }
    }

    @Override
    public void delete(String key) {
        String safeKey = StoragePort.normalizeSafeKey(key);
        try {
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(safeKey).build());
        } catch (NoSuchKeyException e) {
            // Deleting an already-absent key is idempotent
        } catch (S3Exception e) {
            if (e.statusCode() != 404) {
                throw mapS3Failure("S3 delete failed", e);
            }
        } catch (SdkException e) {
            throw mapSdkFailure("S3 delete failed", e);
        }
    }

    @Override
    public Optional<String> getSignedUrl(String key, Duration expiry) {
        String safeKey = StoragePort.normalizeSafeKey(key);
        long seconds = Math.max(1L, Math.min(expiry != null ? expiry.toSeconds() : 300L, 3600L));
        try {
            GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                    .signatureDuration(Duration.ofSeconds(seconds))
                    .getObjectRequest(GetObjectRequest.builder().bucket(bucket).key(safeKey).build())
                    .build();
            return Optional.of(s3Presigner.presignGetObject(presignRequest).url().toString());
        } catch (SdkException e) {
            throw mapSdkFailure("S3 presigned URL generation failed", e);
        }
    }

    @Override
    public java.util.List<String> listKeys(String prefix) {
        String safePrefix = (prefix != null && !prefix.isBlank()) ? StoragePort.normalizeSafeKey(prefix) : "";
        try {
            java.util.List<String> keys = new java.util.ArrayList<>();
            String continuationToken = null;
            do {
                ListObjectsV2Request req = ListObjectsV2Request.builder()
                        .bucket(bucket)
                        .prefix(safePrefix)
                        .maxKeys(1000)
                        .continuationToken(continuationToken)
                        .build();
                ListObjectsV2Response resp = s3Client.listObjectsV2(req);
                keys.addAll(resp.contents().stream().map(S3Object::key).toList());
                continuationToken = Boolean.TRUE.equals(resp.isTruncated()) ? resp.nextContinuationToken() : null;
            } while (continuationToken != null && !continuationToken.isBlank());
            return java.util.List.copyOf(keys);
        } catch (S3Exception e) {
            throw mapS3Failure("S3 listObjects failed", e);
        } catch (SdkException e) {
            throw mapSdkFailure("S3 listObjects failed", e);
        }
    }

    private static ApiException mapS3Failure(String prefix, S3Exception e) {
        int code = e.statusCode();
        HttpStatus status = (code == 504) ? HttpStatus.GATEWAY_TIMEOUT : HttpStatus.BAD_GATEWAY;
        return new ApiException(status, prefix + " with status " + code);
    }

    private static ApiException mapSdkFailure(String prefix, SdkException e) {
        Throwable cur = e;
        while (cur != null) {
            if (cur instanceof SocketTimeoutException || cur instanceof HttpTimeoutException) {
                return new ApiException(HttpStatus.GATEWAY_TIMEOUT, prefix + ": upstream S3 timeout");
            }
            String msg = cur.getMessage();
            if (msg != null && (msg.toLowerCase().contains("timed out") || msg.toLowerCase().contains("timeout"))) {
                return new ApiException(HttpStatus.GATEWAY_TIMEOUT, prefix + ": upstream S3 timeout");
            }
            cur = cur.getCause();
        }
        return new ApiException(HttpStatus.BAD_GATEWAY, prefix + ": " + e.getMessage());
    }
}
