package com.procurex.catalog.repository;

import com.procurex.catalog.domain.Category;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CategoryRepository extends JpaRepository<Category, UUID> {
    List<Category> findByOrgIdOrderByPathAsc(UUID orgId);
    List<Category> findByOrgIdAndStatusOrderByPathAsc(UUID orgId, String status);
    Optional<Category> findByOrgIdAndId(UUID orgId, UUID id);
    Optional<Category> findByOrgIdAndCode(UUID orgId, String code);
    boolean existsByOrgIdAndCode(UUID orgId, String code);
    boolean existsByOrgIdAndParentId(UUID orgId, UUID parentId);
}
