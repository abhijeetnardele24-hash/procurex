package com.procurex.document.repository;

import com.procurex.document.domain.DownloadToken;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface DownloadTokenRepository extends JpaRepository<DownloadToken, String> {
    Optional<DownloadToken> findByTokenAndOrganizationId(String token, UUID organizationId);
}
