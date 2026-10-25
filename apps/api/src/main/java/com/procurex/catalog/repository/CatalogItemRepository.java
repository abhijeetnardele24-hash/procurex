package com.procurex.catalog.repository;

import com.procurex.catalog.domain.CatalogItem;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CatalogItemRepository extends JpaRepository<CatalogItem, UUID> {
    List<CatalogItem> findByOrgIdOrderByNameAsc(UUID orgId);
    List<CatalogItem> findByOrgIdAndStatusOrderByNameAsc(UUID orgId, String status);
    List<CatalogItem> findByOrgIdAndCategoryIdAndStatusOrderByNameAsc(UUID orgId, UUID categoryId, String status);
    Optional<CatalogItem> findByOrgIdAndId(UUID orgId, UUID id);
    Optional<CatalogItem> findByOrgIdAndSku(UUID orgId, String sku);
    boolean existsByOrgIdAndSku(UUID orgId, String sku);
    boolean existsByOrgIdAndCategoryId(UUID orgId, UUID categoryId);
    boolean existsByOrgIdAndUomId(UUID orgId, UUID uomId);
}
