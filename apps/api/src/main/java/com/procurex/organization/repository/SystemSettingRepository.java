package com.procurex.organization.repository;

import com.procurex.organization.domain.SystemSetting;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SystemSettingRepository extends JpaRepository<SystemSetting, UUID> {
    List<SystemSetting> findByOrganizationId(UUID organizationId);
    Optional<SystemSetting> findByOrganizationIdAndSettingKey(UUID organizationId, String settingKey);
}
