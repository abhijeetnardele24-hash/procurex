package com.procurex.vendor.domain;

import jakarta.persistence.*;
import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "vendor_users")
@IdClass(VendorUser.VendorUserId.class)
public class VendorUser {

    @Id
    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Id
    @Column(name = "vendor_id", nullable = false)
    private UUID vendorId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public VendorUser() {}

    public VendorUser(UUID userId, UUID vendorId) {
        this.userId = userId;
        this.vendorId = vendorId;
    }

    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }

    public UUID getVendorId() { return vendorId; }
    public void setVendorId(UUID vendorId) { this.vendorId = vendorId; }

    public Instant getCreatedAt() { return createdAt; }

    public static class VendorUserId implements Serializable {
        private UUID userId;
        private UUID vendorId;

        public VendorUserId() {}

        public VendorUserId(UUID userId, UUID vendorId) {
            this.userId = userId;
            this.vendorId = vendorId;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (o == null || getClass() != o.getClass()) return false;
            VendorUserId that = (VendorUserId) o;
            return Objects.equals(userId, that.userId) && Objects.equals(vendorId, that.vendorId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(userId, vendorId);
        }
    }
}
