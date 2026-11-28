# ADR-006: Vendor Bank Details Encryption, Masking, and Governance

## Status
Accepted

## Context
Vendor bank account numbers and routing/SWIFT/IFSC codes are highly sensitive financial data subject to strict data protection regulations. The SRS and Phase 1 prompt require that vendor bank details be disabled by default, encrypted at rest, masked in presentations, and auditable (SRS Section 6.3, FR-VEN-012).

## Decision
1. **Feature Flag Gate**:
   - Vendor bank details feature is **disabled by default** at the organization level (`organizations.enable_vendor_bank_details = false`).
   - If disabled, bank detail endpoints return HTTP `403 Forbidden` and UI components are suppressed.
2. **Application-Layer Encryption**:
   - Bank account numbers are encrypted before persistence using **AES-256-GCM** with a versioned 256-bit key supplied via environment variable (`PROCUREX_BANK_ENCRYPTION_KEY`).
   - A unique 12-byte initialization vector (IV) and authentication tag are stored with each encrypted ciphertext (`iv:ciphertext:tag`).
   - Plaintext account numbers never enter general list queries, logs, exports, or audit payloads.
3. **Masking & Dedicated Endpoints**:
   - General vendor profile and search DTOs only expose masked representations (e.g. `•••• •••• •••• 4821`).
   - Unmasked reveal/edit requires a dedicated restricted endpoint (`GET /api/v1/vendors/{id}/bank-details/reveal`), restricted to the vendor owner (`VENDOR_USER`) and `ADMINISTRATOR` (consolidated under the four-role model per [ADR-003](ADR-003-role-based-access-control-and-separation-of-duties.md)).
4. **Audit Attribution**:
   - Any reveal or update of bank details generates an immediate, immutable `BANK_DETAILS_REVEALED` or `BANK_DETAILS_UPDATED` audit event documenting the actor, timestamp, IP, and reason without recording the sensitive plaintext value.

## Consequences
- **Positive**: Defense-in-depth protection against database compromises and SQL injection leaks.
- **Negative**: Requires operational management of the encryption key in deployment environments.
