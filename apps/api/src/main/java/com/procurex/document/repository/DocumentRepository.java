package com.procurex.document.repository;

import com.procurex.document.domain.Document;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface DocumentRepository extends JpaRepository<Document, UUID> {
    Optional<Document> findByIdAndOrganizationId(UUID id, UUID organizationId);
    List<Document> findByOrganizationIdAndEntityTypeAndEntityIdAndStatus(UUID organizationId, String entityType, UUID entityId, String status);
    List<Document> findByOrganizationIdAndStatus(UUID organizationId, String status);
    List<Document> findByStatusInAndCreatedAtBefore(List<String> statuses, Instant cutoff);
    List<Document> findByStatus(String status);
    boolean existsByStoragePath(String storagePath);
}
