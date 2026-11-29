package com.procurex.identity.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.*;

@Entity
@Table(name = "users", uniqueConstraints = {
    @UniqueConstraint(name = "uq_user_org_normalized_email", columnNames = {"organization_id", "normalized_email"})
})
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(nullable = false, length = 255)
    private String email;

    @Column(name = "normalized_email", nullable = false, length = 255)
    private String normalizedEmail;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Column(name = "first_name", nullable = false, length = 100)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 100)
    private String lastName;

    @Column(name = "department_id")
    private UUID departmentId;

    @Column(nullable = false, length = 20)
    private String status = "ACTIVE"; // 'ACTIVE', 'SUSPENDED', 'DEACTIVATED'

    @Column(name = "failed_login_attempts", nullable = false)
    private int failedLoginAttempts = 0;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "mfa_enabled", nullable = false)
    private boolean mfaEnabled = false;

    @Column(name = "mfa_secret", length = 512)
    private String mfaSecret;

    @Column(name = "mfa_pending_secret", length = 512)
    private String mfaPendingSecret;

    @Column(name = "mfa_last_totp_step")
    private Long mfaLastTotpStep;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "mfa_recovery_codes", columnDefinition = "jsonb")
    private List<String> mfaRecoveryCodes = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "mfa_pending_recovery_codes", columnDefinition = "jsonb")
    private List<String> mfaPendingRecoveryCodes = new ArrayList<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_roles", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "role", nullable = false, length = 50)
    @Enumerated(EnumType.STRING)
    private Set<Role> roles = new HashSet<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public User() {}

    public User(UUID organizationId, String email, String passwordHash, String firstName, String lastName) {
        this.organizationId = organizationId;
        this.email = email;
        this.normalizedEmail = email != null ? email.trim().toLowerCase(Locale.ROOT) : null;
        this.passwordHash = passwordHash;
        this.firstName = firstName;
        this.lastName = lastName;
        this.roles = new HashSet<>();
        this.mfaRecoveryCodes = new ArrayList<>();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getOrganizationId() { return organizationId; }
    public void setOrganizationId(UUID organizationId) { this.organizationId = organizationId; }

    public String getEmail() { return email; }
    public void setEmail(String email) {
        this.email = email;
        this.normalizedEmail = email != null ? email.trim().toLowerCase(Locale.ROOT) : null;
    }

    public String getNormalizedEmail() { return normalizedEmail; }

    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }

    public String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName; }

    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }

    public String getFullName() {
        if (firstName == null) return lastName != null ? lastName : "";
        if (lastName == null) return firstName;
        return firstName + " " + lastName;
    }

    public UUID getDepartmentId() { return departmentId; }
    public void setDepartmentId(UUID departmentId) { this.departmentId = departmentId; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public int getFailedLoginAttempts() { return failedLoginAttempts; }
    public void setFailedLoginAttempts(int failedLoginAttempts) { this.failedLoginAttempts = failedLoginAttempts; }

    public Instant getLockedUntil() { return lockedUntil; }
    public void setLockedUntil(Instant lockedUntil) { this.lockedUntil = lockedUntil; }

    public boolean isMfaEnabled() { return mfaEnabled; }
    public void setMfaEnabled(boolean mfaEnabled) { this.mfaEnabled = mfaEnabled; }

    public String getMfaSecret() { return mfaSecret; }
    public void setMfaSecret(String mfaSecret) { this.mfaSecret = mfaSecret; }

    public String getMfaPendingSecret() { return mfaPendingSecret; }
    public void setMfaPendingSecret(String mfaPendingSecret) { this.mfaPendingSecret = mfaPendingSecret; }

    public Long getMfaLastTotpStep() { return mfaLastTotpStep; }
    public void setMfaLastTotpStep(Long mfaLastTotpStep) { this.mfaLastTotpStep = mfaLastTotpStep; }

    public List<String> getMfaRecoveryCodes() { return mfaRecoveryCodes; }
    public void setMfaRecoveryCodes(List<String> mfaRecoveryCodes) {
        this.mfaRecoveryCodes = mfaRecoveryCodes != null ? new ArrayList<>(mfaRecoveryCodes) : new ArrayList<>();
    }

    public List<String> getMfaPendingRecoveryCodes() { return mfaPendingRecoveryCodes; }
    public void setMfaPendingRecoveryCodes(List<String> mfaPendingRecoveryCodes) {
        this.mfaPendingRecoveryCodes = mfaPendingRecoveryCodes != null ? new ArrayList<>(mfaPendingRecoveryCodes) : new ArrayList<>();
    }

    public Set<Role> getRoles() { return roles; }
    public void setRoles(Set<Role> roles) {
        this.roles = roles != null ? new HashSet<>(roles) : new HashSet<>();
    }

    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public boolean isAccountLocked() {
        return lockedUntil != null && lockedUntil.isAfter(Instant.now());
    }

    @PreUpdate
    public void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
