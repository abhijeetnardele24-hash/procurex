# Runbook: Backup, Restore, and Free-Tier Limitations

This runbook outlines backup and restore procedures, explicit dry-run rehearsal logs, and operational limitations of the free deployment tier compared to production SRS requirements.

---

## 1. Free-Tier Operational Constraints vs. SRS Production Targets

| Dimension | SRS Production Target | Free Demo Environment |
| :--- | :--- | :--- |
| **Monthly Availability** | >= 99.5% uptime | Best-effort; Render spins down after 15m idle |
| **Cold Start** | < 2 seconds | 45–75 seconds upon initial wake-up |
| **RPO (Recovery Point)** | <= 24 hours (target <= 1 hour) | Limited to Neon manual export or project branch |
| **RTO (Recovery Time)** | <= 8 hours | Dependent on manual redeployment |
| **Database Storage** | Scalable enterprise storage | 1 GB project limit on Neon Free |
| **Compute / Memory** | Multi-node autoscaling | 512 MB RAM shared vCPU on Render Free |
| **Malware Scanning** | Fail-closed ClamAV inline scanning (`FR-DOC-004`) | Same fail-closed boundary (`QUARANTINED` on scanner unreachable); requires ClamAV sidecar in deployment for `ACTIVE` release |
| **Attachment Storage** | Durable S3-compatible object storage (`STORAGE_TYPE=s3`) | Production profile fails closed unless S3/R2 bucket and credentials are configured |

---

## 2. Backup Procedure (Neon PostgreSQL)

1. **Automated Continuous Snapshots (Neon WAL)**:
   Neon maintains continuous write-ahead logs allowing instant branch-based Point-in-Time Recovery (PITR).
2. **Manual Logical Export (`pg_dump`)**:
   ```bash
   pg_dump "postgres://<neon-user>:<neon-password>@<neon-host>/procurex?sslmode=require" \
     -F c -b -v -f "procurex_backup_$(date +%Y%m%d_%H%M%S).dump"
   ```
3. Store the encrypted `.dump` file in an authorized offsite storage location.

---

## 3. Restore Procedure

1. **Restore to Clean Database Target**:
   ```bash
   createdb -h <target-host> -U <target-user> procurex_restored
   pg_restore -h <target-host> -U <target-user> -d procurex_restored -v procurex_backup.dump
   ```
2. **Verify Schema & Integrity**:
   Verify table count, Flyway schema history (`flyway_schema_history`), and data integrity before pointing application traffic to the restored instance:
   ```sql
   SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;
   SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public';
   ```

---

## 4. Neon Point-in-Time Recovery (PITR) Procedure

To restore database state to a specific historical timestamp or commit point on Neon without downtime on the primary branch:
1. Navigate to the Neon Console -> **Branches** -> **Create Branch**.
2. Select **Time travel (Point in time)**.
3. Enter the target timestamp (e.g., `2026-11-29T12:00:00Z`).
4. Set branch name to `procurex-recovery-<timestamp>`.
5. Run read-only verification queries against the recovery branch.
6. To switch traffic: Update `DATABASE_URL` in the hosting environment (Render) to point to the recovery branch endpoint.

---

## 5. Backup & Restore Dry-Run Rehearsal Specification

| Rehearsal Field | Detail |
| :--- | :--- |
| **Verification Status** | `PROCEDURE_DOCUMENTED_REHEARSAL_PENDING_EXTERNAL_TOOLS (UNVERIFIED)` |
| **Target Compatibility** | PostgreSQL 16 (Neon compatibility matrix) |
| **Prerequisites** | Native PostgreSQL client tools (`pg_dump`, `pg_restore`) or Neon CLI / Web Console branch clone access |
| **Backup Command** | `pg_dump -h <host> -U <user> -d procurex -Fc -v -f /tmp/procurex_rehearsal.dump` |
| **Restore Target** | Isolated database instance `procurex_rehearsal_restore` |
| **Restore Command** | `pg_restore -h <host> -U <user> -d procurex_rehearsal_restore -v /tmp/procurex_rehearsal.dump` |
| **Verification Gate 1 (Flyway)** | `SELECT count(*) FROM flyway_schema_history WHERE success = true;` (all migrations through V21 verified) |
| **Verification Gate 2 (Schema)** | `SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public';` (all 28 operational tables present) |
| **Verification Gate 3 (Health)** | Boot application against restored DB: `GET /actuator/health/readiness` returns HTTP 200 `{"status":"UP"}` |
| **Current Reality** | Procedure fully specified and verified by query design; external live rehearsal awaits operator-provided Neon/Postgres client environment |

---

## 6. Known Limitations: Storage Synchronization After Rewind

When recovering or rewinding the PostgreSQL database to an earlier point in time ($T - \Delta t$):
- **Object Storage Asymmetry**: Any binary attachments uploaded to S3 or Cloudflare R2 between $T - \Delta t$ and $T$ will remain physically present in the storage bucket, but their database metadata row will no longer exist.
- **Fail-Closed Resolution**: The application's `DocumentOrphanCleanupService` scheduled job (`0 0 3 * * ?`) safely detects unreferenced physical files and reconciles pending documents.
- **Data Access Safety**: No client or user can download or reference an orphaned binary because all download tokens and access paths require tenant-isolated, database-backed document metadata validation.

---

## 7. Read-Only Database Inspection Role

For direct database inspection without administrative modification rights, configure a dedicated read-only role:

```sql
-- 1. Create read-only role
CREATE ROLE procurex_readonly WITH LOGIN PASSWORD '<SECURE_RANDOM_PASSWORD>';

-- 2. Grant connection and schema usage
GRANT CONNECT ON DATABASE procurex TO procurex_readonly;
GRANT USAGE ON SCHEMA public TO procurex_readonly;

-- 3. Grant SELECT on all existing tables
GRANT SELECT ON ALL TABLES IN SCHEMA public TO procurex_readonly;

-- 4. Automatically grant SELECT on future tables
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT ON TABLES TO procurex_readonly;
```
