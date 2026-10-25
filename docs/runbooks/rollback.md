# Runbook: Rollback Procedures

This runbook describes operational procedures for safely rolling back a problematic release.

---

## 1. Fast Rollback (Render Dashboard)

Render supports instant rollback to any previously successful deployment:
1. Navigate to the **ProcureX Web Service** in the Render Dashboard.
2. Go to the **Deploys** tab.
3. Locate the last known good commit SHA / deploy ID.
4. Click **...** -> **Rollback to this deploy**.
5. Traffic will immediately switch back to the prior container image without triggering a rebuild.

---

## 2. Git-Based Rollback

If a bad commit was merged to `main`:
```bash
# 1. Revert the problematic commit on a branch
git checkout -b fix/revert-bad-release
git revert <problematic-commit-sha> -m 1

# 2. Push and merge via PR or push to main
git push origin fix/revert-bad-release
```
Once merged, GitHub Actions runs quality gates, and Render deploys the reverted commit.

---

## 3. Database Migration Rollback Considerations

ProcureX utilizes **Flyway** for database migrations.
- Migrations that have already run in production cannot be automatically downgraded.
- To reverse a schema change:
  1. Never delete or modify an existing migration file (`V1__*.sql`).
  2. Create a forward migration (e.g., `V2__revert_field_addition.sql`) that safely adjusts or drops the necessary tables/columns following the **expand-contract** pattern.
  3. Deploy the application with the new forward migration.
