package com.procurex.document.port;

import com.procurex.common.error.ApiException;
import java.io.InputStream;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.HttpStatus;

/**
 * Port abstraction for durable binary document storage across local dev and S3-compatible production stores.
 */
public interface StoragePort {

    void upload(String key, InputStream content, long contentLength, String contentType, Map<String, String> metadata);

    InputStream download(String key);

    boolean exists(String key);

    void delete(String key);

    Optional<String> getSignedUrl(String key, Duration expiry);

    default java.util.List<String> listKeys(String prefix) {
        return java.util.List.of();
    }

    /**
     * Normalizes an object key and blocks any path traversal or unsafe control characters.
     */
    static String normalizeSafeKey(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Storage key must not be blank");
        }
        if (rawKey.indexOf('\0') >= 0 || rawKey.contains("\\")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Unsafe characters in storage key");
        }
        String clean = rawKey.trim();
        while (clean.startsWith("/")) {
            clean = clean.substring(1);
        }
        if (clean.isEmpty() || clean.equals("..") || clean.startsWith("../")
                || clean.contains("/../") || clean.endsWith("/..")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Path traversal is not permitted in storage key");
        }
        return clean;
    }
}
