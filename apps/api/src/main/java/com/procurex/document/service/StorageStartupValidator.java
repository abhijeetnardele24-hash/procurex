package com.procurex.document.service;

import com.procurex.document.port.StoragePort;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Enforces fail-closed durable object storage in production.
 * Refuses to start with prod profile active if ephemeral local storage is selected without explicit override.
 */
@Component
public class StorageStartupValidator {

    private final Environment environment;
    private final StoragePort storagePort;
    private final String storageType;
    private final boolean allowEphemeralInProd;

    public StorageStartupValidator(
            Environment environment,
            StoragePort storagePort,
            @Value("${procurex.storage.type:local}") String storageType,
            @Value("${procurex.storage.allow-ephemeral-in-prod:false}") boolean allowEphemeralInProd) {
        this.environment = environment;
        this.storagePort = storagePort;
        this.storageType = storageType;
        this.allowEphemeralInProd = allowEphemeralInProd;
    }

    @PostConstruct
    public void validateStorageConfiguration() {
        if (storagePort == null) {
            throw new IllegalStateException("No StoragePort bean configured");
        }
        if (environment.acceptsProfiles(Profiles.of("prod"))
                && !"s3".equalsIgnoreCase(storageType)
                && !allowEphemeralInProd) {
            throw new IllegalStateException(
                    "Fail-closed storage policy: production profile requires STORAGE_TYPE=s3 (durable S3-compatible object storage). Found STORAGE_TYPE="
                            + storageType);
        }
    }
}
