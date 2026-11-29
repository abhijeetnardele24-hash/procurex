# Runbook: Local Development

This runbook guides developers on bootstrapping and running the ProcureX full-stack environment locally.

---

## 1. Prerequisites

- **Java**: Java 21 LTS (Temurin / OpenJDK 21). Verify with `java -version`.
- **Node.js**: Node.js 20+ and npm 10+. Verify with `node -v` and `npm -v`.
- **Database**: PostgreSQL 16+.
  - Either run via Docker Compose: `docker compose up -d`
  - Or run native PostgreSQL: Start cluster and verify port 5432 is listening.

---

## 2. Database Setup

Ensure the database exists:
```bash
# Using psql:
psql -U postgres -h localhost -c "CREATE DATABASE procurex;"
psql -U postgres -h localhost -c "CREATE DATABASE procurex_test;"
```

Flyway will automatically execute migrations located in `apps/api/src/main/resources/db/migration/` when the API starts.

---

## 3. Viewing Application Data Locally

The supported in-application viewer is the read-only **Administrator Data Center** at
`http://localhost:5173/admin/data`. Sign in with the development administrator account,
then use **Administration -> Data Center** to inspect tenant-scoped users, vendors,
requisitions, RFQs, purchase orders, documents, and audit events. Sensitive fields are
redacted by the API and non-administrator roles cannot access this route.

For direct database inspection, use DBeaver Community or pgAdmin with these local-only
connection values:

| Setting | Value |
| :--- | :--- |
| Host | `localhost` |
| Port | `5432` |
| Database | `procurex` |
| Username | `postgres` |
| Password | the value supplied through `DATABASE_PASSWORD` |

Do not save production or Neon credentials in a checked-in DBeaver/pgAdmin workspace.
Use a separate read-only PostgreSQL account for any shared or hosted environment.

Useful read-only verification queries:

```sql
SELECT installed_rank, version, description, success
FROM flyway_schema_history
ORDER BY installed_rank;

SELECT table_name
FROM information_schema.tables
WHERE table_schema = 'public'
ORDER BY table_name;
```

---

## 4. Starting the Backend API

```bash
cd apps/api

# Run with local development profile
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```
The API starts on `http://localhost:8080`.
- Health endpoint: `http://localhost:8080/actuator/health`
- Swagger / OpenAPI UI: `http://localhost:8080/swagger-ui.html`
- Document storage in `dev`/`test` uses `STORAGE_TYPE=local` (`./data/attachments`). Production (`prod` profile) fails closed unless `STORAGE_TYPE=s3` with `AWS_S3_BUCKET`, `AWS_ACCESS_KEY_ID`, and `AWS_SECRET_ACCESS_KEY` configured.

---

## 5. Starting the Web Client (React + Vite)

```bash
cd apps/web

# Install dependencies
npm install

# Start Vite dev server with proxy to API
npm run dev
```
The web application is accessible at `http://localhost:5173`.
Vite is pre-configured to proxy `/api` calls to `http://localhost:8080`.

---

## 6. Seed Demo Accounts (Development Profile)

When running with the `dev` profile (`SPRING_PROFILES_ACTIVE=dev`), exactly **four canonical seed accounts** are automatically available for evaluation:

| Persona | Email | Password | Role | Responsibilities |
| :--- | :--- | :--- | :--- | :--- |
| **Procurement Administrator** | `admin@procurex.io` | `Demo@ProcureX2026!` | `ADMINISTRATOR` | Organization settings, user provisioning, approval matrix, vendors, catalog, sourcing, POs, and audit trail |
| **Requester** | `requester@procurex.io` | `Demo@ProcureX2026!` | `REQUESTER` | Draft, validate, submit, and track purchase requisitions |
| **Approver** | `approver@procurex.io` | `Demo@ProcureX2026!` | `APPROVER` | Approval inbox tasks, line-item review, decisions, and history |
| **Vendor User** | `vendor@apexsupplies.com` | `Demo@ProcureX2026!` | `VENDOR_USER` | External supplier portal, company profile, compliance docs, RFQs, quotations, PO acknowledgement, and scorecards |

> [!WARNING]
> **DEVELOPMENT / DEMO CREDENTIALS ONLY**:
> Demo accounts and default passwords are seeded **strictly** in local development (`dev`) and automated test (`test`) environments. The production `prod` profile permanently disables demo seeding and requires explicit bootstrap credentials. Legacy personas (`officer@`, `finance@`, `auditor@`) have been retired and their workflow tasks reassigned.
>
> For full architecture and migration details, see [docs/architecture/role-model-consolidation.md](../architecture/role-model-consolidation.md).
