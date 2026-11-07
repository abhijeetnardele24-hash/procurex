package com.procurex.reporting.repository;

import com.procurex.reporting.domain.ReportExport;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ReportExportRepository extends JpaRepository<ReportExport, UUID> {

    Optional<ReportExport> findByExportToken(String exportToken);

    Optional<ReportExport> findByExportTokenAndOrgId(String exportToken, UUID orgId);

    java.util.List<ReportExport> findByOrgIdOrderByCreatedAtDesc(UUID orgId);
}
