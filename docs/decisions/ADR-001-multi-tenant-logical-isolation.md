# ADR-001: Multi-Tenant Logical Isolation

## Status
Accepted

## Context
ProcureX is designed as a B2B SaaS platform that supports multiple buying organizations and external vendor organizations on a shared infrastructure. Strict cross-tenant isolation is a mandatory security control (SRS Section 4.4, FR-ORG-001, FR-VEN-011).

## Decision
1. We adopt **logical tenant isolation** with a shared PostgreSQL database and shared schema.
2. Every tenant-owned table shall contain a mandatory `organization_id` foreign key (`UUID NOT NULL`).
3. Repository access patterns shall always require tenant scoping:
   - Data access queries must explicitly bind `organization_id`.
   - Global lookup by primary key alone (`findById(id)`) is forbidden for tenant-owned entities; access methods must be `findByIdAndOrganizationId(id, orgId)` or evaluated with `@PreAuthorize` tenant ownership assertions.
4. Vendor records and users are partitioned such that vendor users can only access their own organization profile, documents, and explicitly addressed transactions.
5. Cross-tenant access attempts shall return HTTP `404 Not Found` or non-disclosing `403 Forbidden` without revealing the existence of records in other organizations.

## Consequences
- **Positive**: Simplified schema migrations (single migration run per release), operational simplicity on free-tier PostgreSQL, lower infrastructure costs.
- **Negative**: Requires strict discipline in persistence queries and integration tests to verify tenant boundary isolation (`AT-012`).
