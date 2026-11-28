# Runbook: Backup, Restore, and Free-Tier Limitations

This runbook outlines the backup and restore procedures and explicitly documents the limitations of the free deployment tier compared to production SRS requirements.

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

1. **Automated Snapshots**: Neon automatically maintains point-in-time state within its retention window.
2. **Manual Logical Export (`pg_dump`)**:
   ```bash
   pg_dump -h <neon-host> -U <neon-user> -d procurex -F c -b -v -f procurex_backup_$(date +%Y%m%d).dump
   ```
3. Store the encrypted `.dump` file in an authorized offsite storage location.

---

## 3. Restore Procedure

1. **Restore to Clean Database**:
   ```bash
   pg_restore -h <target-host> -U <target-user> -d procurex_restored -v procurex_backup.dump
   ```
2. Verify table count, Flyway schema history (`flyway_schema_history`), and data integrity before pointing application traffic to the restored instance.
