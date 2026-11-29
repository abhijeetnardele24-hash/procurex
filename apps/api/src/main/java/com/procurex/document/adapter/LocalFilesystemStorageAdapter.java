package com.procurex.document.adapter;

import com.procurex.common.error.ApiException;
import com.procurex.document.port.StoragePort;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "procurex.storage.type", havingValue = "local", matchIfMissing = true)
public class LocalFilesystemStorageAdapter implements StoragePort {

    private final Path rootDir;

    public LocalFilesystemStorageAdapter(
            @Value("${procurex.storage.local-path:${procurex.storage.directory:./data/attachments}}") String storageRoot) {
        this.rootDir = Paths.get(storageRoot).toAbsolutePath().normalize();
    }

    @Override
    public void upload(String key, InputStream content, long contentLength, String contentType, Map<String, String> metadata) {
        Path target = resolveSafePath(key);
        try {
            Files.createDirectories(target.getParent());
            Files.copy(content, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to persist file to local storage: " + e.getMessage());
        }
    }

    @Override
    public InputStream download(String key) {
        Path target = resolveSafePath(key);
        if (!Files.exists(target) || !Files.isRegularFile(target)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Physical file missing from storage repository");
        }
        try {
            return Files.newInputStream(target);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to read file from local storage: " + e.getMessage());
        }
    }

    @Override
    public boolean exists(String key) {
        Path target = resolveSafePath(key);
        return Files.exists(target) && Files.isRegularFile(target);
    }

    @Override
    public void delete(String key) {
        Path target = resolveSafePath(key);
        try {
            Files.deleteIfExists(target);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to delete file from local storage: " + e.getMessage());
        }
    }

    @Override
    public Optional<String> getSignedUrl(String key, Duration expiry) {
        return Optional.empty();
    }

    @Override
    public List<String> listKeys(String prefix) {
        String safePrefix = (prefix != null && !prefix.isBlank()) ? StoragePort.normalizeSafeKey(prefix) : "";
        Path targetDir = rootDir.resolve(safePrefix).normalize();
        if (!targetDir.startsWith(rootDir) || !Files.exists(targetDir)) {
            return List.of();
        }
        try (var stream = Files.walk(targetDir)) {
            return stream
                    .filter(Files::isRegularFile)
                    .map(p -> rootDir.relativize(p).toString().replace('\\', '/'))
                    .toList();
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to list local storage keys: " + e.getMessage());
        }
    }

    private Path resolveSafePath(String rawKey) {
        String safeKey = StoragePort.normalizeSafeKey(rawKey);
        Path resolved = rootDir.resolve(safeKey).normalize();
        if (!resolved.startsWith(rootDir)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Resolved storage path escapes root directory");
        }
        return resolved;
    }
}
