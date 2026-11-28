package com.procurex.document.adapter;

import com.procurex.common.error.ApiException;
import com.procurex.document.port.StoragePort;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * S3-compatible durable object storage adapter using AWS Signature Version 4.
 * Supports AWS S3, Cloudflare R2, MinIO, DigitalOcean Spaces, and other S3 APIs.
 */
@Component
@ConditionalOnProperty(name = "procurex.storage.type", havingValue = "s3")
public class S3CompatibleStorageAdapter implements StoragePort {

    private static final DateTimeFormatter AMZ_DATE_FMT =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter DATE_STAMP_FMT =
            DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);

    private final String bucket;
    private final String region;
    private final String endpoint;
    private final String accessKeyId;
    private final String secretAccessKey;
    private final HttpClient httpClient;

    public S3CompatibleStorageAdapter(
            @Value("${procurex.storage.s3.bucket:}") String bucket,
            @Value("${procurex.storage.s3.region:us-east-1}") String region,
            @Value("${procurex.storage.s3.endpoint:}") String endpoint,
            @Value("${procurex.storage.s3.access-key-id:}") String accessKeyId,
            @Value("${procurex.storage.s3.secret-access-key:}") String secretAccessKey) {
        if (bucket == null || bucket.isBlank()
                || accessKeyId == null || accessKeyId.isBlank()
                || secretAccessKey == null || secretAccessKey.isBlank()) {
            throw new IllegalStateException(
                    "Fail-closed storage initialization error: S3 storage requires AWS_S3_BUCKET, AWS_ACCESS_KEY_ID, and AWS_SECRET_ACCESS_KEY");
        }
        this.bucket = bucket.trim();
        this.region = (region == null || region.isBlank()) ? "us-east-1" : region.trim();
        this.endpoint = (endpoint == null || endpoint.isBlank())
                ? "https://s3." + this.region + ".amazonaws.com"
                : endpoint.trim().replaceAll("/+$", "");
        this.accessKeyId = accessKeyId.trim();
        this.secretAccessKey = secretAccessKey.trim();
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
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

        String payloadHash = sha256Hex(payload);
        HttpRequest req = buildSignedRequest(
                "PUT", safeKey, payloadHash, contentType, HttpRequest.BodyPublishers.ofByteArray(payload));
        try {
            HttpResponse<Void> resp = httpClient.send(req, HttpResponse.BodyHandlers.discarding());
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "S3 upload failed with status " + resp.statusCode());
            }
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.BAD_GATEWAY, "S3 upload failed: " + e.getMessage());
        }
    }

    @Override
    public InputStream download(String key) {
        String safeKey = StoragePort.normalizeSafeKey(key);
        HttpRequest req = buildSignedRequest("GET", safeKey, sha256Hex(new byte[0]), null, HttpRequest.BodyPublishers.noBody());
        try {
            HttpResponse<InputStream> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofInputStream());
            if (resp.statusCode() == 404) {
                throw new ApiException(HttpStatus.NOT_FOUND, "Physical file missing from storage repository");
            }
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "S3 download failed with status " + resp.statusCode());
            }
            return resp.body();
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.BAD_GATEWAY, "S3 download failed: " + e.getMessage());
        }
    }

    @Override
    public boolean exists(String key) {
        String safeKey = StoragePort.normalizeSafeKey(key);
        HttpRequest req = buildSignedRequest("HEAD", safeKey, sha256Hex(new byte[0]), null, HttpRequest.BodyPublishers.noBody());
        try {
            HttpResponse<Void> resp = httpClient.send(req, HttpResponse.BodyHandlers.discarding());
            return resp.statusCode() >= 200 && resp.statusCode() < 300;
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            return false;
        }
    }

    @Override
    public void delete(String key) {
        String safeKey = StoragePort.normalizeSafeKey(key);
        HttpRequest req = buildSignedRequest("DELETE", safeKey, sha256Hex(new byte[0]), null, HttpRequest.BodyPublishers.noBody());
        try {
            HttpResponse<Void> resp = httpClient.send(req, HttpResponse.BodyHandlers.discarding());
            if (resp.statusCode() >= 400 && resp.statusCode() != 404) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "S3 delete failed with status " + resp.statusCode());
            }
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.BAD_GATEWAY, "S3 delete failed: " + e.getMessage());
        }
    }

    @Override
    public Optional<String> getSignedUrl(String key, Duration expiry) {
        String safeKey = StoragePort.normalizeSafeKey(key);
        long seconds = Math.max(1L, Math.min(expiry != null ? expiry.toSeconds() : 300L, 3600L));
        Instant now = Instant.now();
        String amzDate = AMZ_DATE_FMT.format(now);
        String dateStamp = DATE_STAMP_FMT.format(now);
        String credentialScope = dateStamp + "/" + region + "/s3/aws4_request";

        URI baseUri = URI.create(endpoint);
        String host = hostHeaderValue(baseUri);
        String canonicalUri = encodePath(baseUri.getPath(), bucket, safeKey);

        Map<String, String> query = new TreeMap<>();
        query.put("X-Amz-Algorithm", "AWS4-HMAC-SHA256");
        query.put("X-Amz-Credential", urlEncode(accessKeyId + "/" + credentialScope));
        query.put("X-Amz-Date", amzDate);
        query.put("X-Amz-Expires", Long.toString(seconds));
        query.put("X-Amz-SignedHeaders", "host");

        StringBuilder canonicalQuery = new StringBuilder();
        query.forEach((k, v) -> {
            if (!canonicalQuery.isEmpty()) canonicalQuery.append('&');
            canonicalQuery.append(k).append('=').append(v);
        });

        String canonicalHeaders = "host:" + host + "\n";
        String canonicalRequest = "GET\n" + canonicalUri + "\n" + canonicalQuery + "\n"
                + canonicalHeaders + "\nhost\nUNSIGNED-PAYLOAD";
        String stringToSign = "AWS4-HMAC-SHA256\n" + amzDate + "\n" + credentialScope + "\n"
                + sha256Hex(canonicalRequest.getBytes(StandardCharsets.UTF_8));
        String signature = hmacHex(signingKey(secretAccessKey, dateStamp, region, "s3"), stringToSign);

        return Optional.of(endpoint + canonicalUri + "?" + canonicalQuery + "&X-Amz-Signature=" + signature);
    }

    private HttpRequest buildSignedRequest(
            String method, String safeKey, String payloadHash, String contentType, HttpRequest.BodyPublisher body) {
        Instant now = Instant.now();
        String amzDate = AMZ_DATE_FMT.format(now);
        String dateStamp = DATE_STAMP_FMT.format(now);
        String credentialScope = dateStamp + "/" + region + "/s3/aws4_request";

        URI baseUri = URI.create(endpoint);
        String host = hostHeaderValue(baseUri);
        String canonicalUri = encodePath(baseUri.getPath(), bucket, safeKey);

        TreeMap<String, String> headersToSign = new TreeMap<>();
        headersToSign.put("host", host);
        headersToSign.put("x-amz-content-sha256", payloadHash);
        headersToSign.put("x-amz-date", amzDate);
        if (contentType != null && !contentType.isBlank()) {
            headersToSign.put("content-type", contentType);
        }

        StringBuilder canonicalHeaders = new StringBuilder();
        StringBuilder signedHeaders = new StringBuilder();
        headersToSign.forEach((k, v) -> {
            canonicalHeaders.append(k).append(':').append(v.trim()).append('\n');
            if (!signedHeaders.isEmpty()) signedHeaders.append(';');
            signedHeaders.append(k);
        });

        String canonicalRequest = method + "\n" + canonicalUri + "\n\n"
                + canonicalHeaders + "\n" + signedHeaders + "\n" + payloadHash;
        String stringToSign = "AWS4-HMAC-SHA256\n" + amzDate + "\n" + credentialScope + "\n"
                + sha256Hex(canonicalRequest.getBytes(StandardCharsets.UTF_8));
        String signature = hmacHex(signingKey(secretAccessKey, dateStamp, region, "s3"), stringToSign);
        String authorization = "AWS4-HMAC-SHA256 Credential=" + accessKeyId + "/" + credentialScope
                + ", SignedHeaders=" + signedHeaders + ", Signature=" + signature;

        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(endpoint + canonicalUri))
                .timeout(Duration.ofSeconds(30))
                .header("Authorization", authorization)
                .header("x-amz-content-sha256", payloadHash)
                .header("x-amz-date", amzDate)
                .method(method, body);

        if (contentType != null && !contentType.isBlank()) {
            builder.header("Content-Type", contentType);
        }
        return builder.build();
    }

    private static String hostHeaderValue(URI uri) {
        return uri.getPort() > 0 ? uri.getHost() + ":" + uri.getPort() : uri.getHost();
    }

    private static String encodePath(String basePath, String bucket, String key) {
        String prefix = (basePath == null || basePath.equals("/")) ? "" : basePath.replaceAll("/+$", "");
        StringBuilder sb = new StringBuilder(prefix).append('/').append(urlEncode(bucket));
        for (String segment : key.split("/")) {
            sb.append('/').append(urlEncode(segment));
        }
        return sb.toString();
    }

    private static String urlEncode(String val) {
        return URLEncoder.encode(val, StandardCharsets.UTF_8).replace("+", "%20").replace("%7E", "~");
    }

    private static byte[] hmacSha256(byte[] key, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC-SHA256 failure", e);
        }
    }

    private static byte[] signingKey(String secret, String dateStamp, String region, String service) {
        byte[] kDate = hmacSha256(("AWS4" + secret).getBytes(StandardCharsets.UTF_8), dateStamp);
        byte[] kRegion = hmacSha256(kDate, region);
        byte[] kService = hmacSha256(kRegion, service);
        return hmacSha256(kService, "aws4_request");
    }

    private static String hmacHex(byte[] key, String data) {
        return HexFormat.of().formatHex(hmacSha256(key, data));
    }

    private static String sha256Hex(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 failure", e);
        }
    }
}
