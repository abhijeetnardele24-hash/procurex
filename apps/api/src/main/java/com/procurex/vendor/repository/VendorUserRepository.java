package com.procurex.vendor.repository;

import com.procurex.vendor.domain.VendorUser;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface VendorUserRepository extends JpaRepository<VendorUser, VendorUser.VendorUserId> {
    List<VendorUser> findByUserId(UUID userId);
    List<VendorUser> findByVendorId(UUID vendorId);
    boolean existsByUserIdAndVendorId(UUID userId, UUID vendorId);
    Optional<VendorUser> findFirstByUserId(UUID userId);
}
