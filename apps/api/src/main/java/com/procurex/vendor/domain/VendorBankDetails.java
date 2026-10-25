package com.procurex.vendor.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "vendor_bank_details")
public class VendorBankDetails {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "vendor_id", nullable = false, unique = true)
    private UUID vendorId;

    @Column(name = "bank_name", nullable = false, length = 150)
    private String bankName;

    @Column(name = "encrypted_account_number", nullable = false, length = 500)
    private String encryptedAccountNumber;

    @Column(name = "account_number_mask", nullable = false, length = 20)
    private String accountNumberMask;

    @Column(name = "routing_code", nullable = false, length = 50)
    private String routingCode;

    @Column(name = "branch_name", length = 150)
    private String branchName;

    @Column(name = "account_type", nullable = false, length = 30)
    private String accountType = "CURRENT";

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public VendorBankDetails() {}

    public VendorBankDetails(UUID vendorId, String bankName, String encryptedAccountNumber,
                             String accountNumberMask, String routingCode, String branchName, String accountType) {
        this.vendorId = vendorId;
        this.bankName = bankName;
        this.encryptedAccountNumber = encryptedAccountNumber;
        this.accountNumberMask = accountNumberMask;
        this.routingCode = routingCode;
        this.branchName = branchName;
        this.accountType = accountType != null ? accountType : "CURRENT";
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getVendorId() { return vendorId; }
    public void setVendorId(UUID vendorId) { this.vendorId = vendorId; }

    public String getBankName() { return bankName; }
    public void setBankName(String bankName) { this.bankName = bankName; }

    public String getEncryptedAccountNumber() { return encryptedAccountNumber; }
    public void setEncryptedAccountNumber(String encryptedAccountNumber) { this.encryptedAccountNumber = encryptedAccountNumber; }

    public String getAccountNumberMask() { return accountNumberMask; }
    public void setAccountNumberMask(String accountNumberMask) { this.accountNumberMask = accountNumberMask; }

    public String getRoutingCode() { return routingCode; }
    public void setRoutingCode(String routingCode) { this.routingCode = routingCode; }

    public String getBranchName() { return branchName; }
    public void setBranchName(String branchName) { this.branchName = branchName; }

    public String getAccountType() { return accountType; }
    public void setAccountType(String accountType) { this.accountType = accountType; }

    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    @PreUpdate
    public void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
