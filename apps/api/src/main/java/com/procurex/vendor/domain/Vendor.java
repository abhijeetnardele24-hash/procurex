package com.procurex.vendor.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "vendors")
public class Vendor {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "vendor_code", nullable = false, length = 50)
    private String vendorCode;

    @Column(nullable = false, length = 255)
    private String name;

    @Column(name = "normalized_name", nullable = false, length = 255)
    private String normalizedName;

    @Column(name = "legal_name", nullable = false, length = 255)
    private String legalName;

    @Column(name = "tax_id", nullable = false, length = 50)
    private String taxId;

    @Column(name = "normalized_tax_id", nullable = false, length = 50)
    private String normalizedTaxId;

    @Column(name = "registration_number", length = 100)
    private String registrationNumber;

    @Column(name = "business_type", nullable = false, length = 50)
    private String businessType = "CORPORATION";

    @Column(name = "primary_contact_name", nullable = false, length = 150)
    private String primaryContactName;

    @Column(name = "primary_contact_email", nullable = false, length = 255)
    private String primaryContactEmail;

    @Column(name = "primary_contact_phone", length = 50)
    private String primaryContactPhone;

    @Column(name = "address_line1", length = 255)
    private String addressLine1;

    @Column(name = "address_line2", length = 255)
    private String addressLine2;

    @Column(length = 100)
    private String city;

    @Column(length = 100)
    private String state;

    @Column(name = "postal_code", length = 20)
    private String postalCode;

    @Column(length = 100)
    private String country = "India";

    @Column(name = "payment_terms_days", nullable = false)
    private int paymentTermsDays = 30;

    @Column(nullable = false, length = 30)
    private String status = "DRAFT"; // DRAFT, PENDING_APPROVAL, RETURNED, APPROVED, SUSPENDED, REJECTED

    @Column(name = "status_reason", length = 1000)
    private String statusReason;

    @Column(name = "reviewed_by_user_id")
    private UUID reviewedByUserId;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public Vendor() {}

    public Vendor(UUID organizationId, String vendorCode, String name, String legalName, String taxId,
                  String primaryContactName, String primaryContactEmail) {
        this.organizationId = organizationId;
        this.vendorCode = vendorCode;
        this.name = name.trim();
        this.normalizedName = normalizeString(name);
        this.legalName = legalName.trim();
        this.taxId = taxId.trim().toUpperCase();
        this.normalizedTaxId = normalizeTaxId(taxId);
        this.primaryContactName = primaryContactName.trim();
        this.primaryContactEmail = primaryContactEmail.trim().toLowerCase();
        this.status = "DRAFT";
    }

    public static String normalizeString(String val) {
        if (val == null) return "";
        return val.toLowerCase().replaceAll("[^a-z0-9]", "");
    }

    public static String normalizeTaxId(String val) {
        if (val == null) return "";
        return val.toUpperCase().replaceAll("[^A-Z0-9]", "");
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getOrganizationId() { return organizationId; }
    public void setOrganizationId(UUID organizationId) { this.organizationId = organizationId; }

    public String getVendorCode() { return vendorCode; }
    public void setVendorCode(String vendorCode) { this.vendorCode = vendorCode; }

    public String getName() { return name; }
    public void setName(String name) {
        this.name = name != null ? name.trim() : null;
        this.normalizedName = normalizeString(name);
    }

    public String getNormalizedName() { return normalizedName; }

    public String getLegalName() { return legalName; }
    public void setLegalName(String legalName) { this.legalName = legalName != null ? legalName.trim() : null; }

    public String getTaxId() { return taxId; }
    public void setTaxId(String taxId) {
        this.taxId = taxId != null ? taxId.trim().toUpperCase() : null;
        this.normalizedTaxId = normalizeTaxId(taxId);
    }

    public String getNormalizedTaxId() { return normalizedTaxId; }

    public String getRegistrationNumber() { return registrationNumber; }
    public void setRegistrationNumber(String registrationNumber) { this.registrationNumber = registrationNumber; }

    public String getBusinessType() { return businessType; }
    public void setBusinessType(String businessType) { this.businessType = businessType; }

    public String getPrimaryContactName() { return primaryContactName; }
    public void setPrimaryContactName(String primaryContactName) { this.primaryContactName = primaryContactName; }

    public String getPrimaryContactEmail() { return primaryContactEmail; }
    public void setPrimaryContactEmail(String primaryContactEmail) {
        this.primaryContactEmail = primaryContactEmail != null ? primaryContactEmail.trim().toLowerCase() : null;
    }

    public String getPrimaryContactPhone() { return primaryContactPhone; }
    public void setPrimaryContactPhone(String primaryContactPhone) { this.primaryContactPhone = primaryContactPhone; }

    public String getAddressLine1() { return addressLine1; }
    public void setAddressLine1(String addressLine1) { this.addressLine1 = addressLine1; }

    public String getAddressLine2() { return addressLine2; }
    public void setAddressLine2(String addressLine2) { this.addressLine2 = addressLine2; }

    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }

    public String getState() { return state; }
    public void setState(String state) { this.state = state; }

    public String getPostalCode() { return postalCode; }
    public void setPostalCode(String postalCode) { this.postalCode = postalCode; }

    public String getCountry() { return country; }
    public void setCountry(String country) { this.country = country; }

    public int getPaymentTermsDays() { return paymentTermsDays; }
    public void setPaymentTermsDays(int paymentTermsDays) { this.paymentTermsDays = paymentTermsDays; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getStatusReason() { return statusReason; }
    public void setStatusReason(String statusReason) { this.statusReason = statusReason; }

    public UUID getReviewedByUserId() { return reviewedByUserId; }
    public void setReviewedByUserId(UUID reviewedByUserId) { this.reviewedByUserId = reviewedByUserId; }

    public Instant getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(Instant reviewedAt) { this.reviewedAt = reviewedAt; }

    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    @PreUpdate
    public void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
