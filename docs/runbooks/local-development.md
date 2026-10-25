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

## 3. Starting the Backend API

```bash
cd apps/api

# Run with local development profile
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```
The API starts on `http://localhost:8080`.
- Health endpoint: `http://localhost:8080/actuator/health`
- Swagger / OpenAPI UI: `http://localhost:8080/swagger-ui.html`

---

## 4. Starting the Web Client (React + Vite)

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

## 5. Seed Demo Accounts (Development Profile)

When running with the `dev` profile (`SPRING_PROFILES_ACTIVE=dev`), seed accounts are automatically available for each persona:

| Persona | Email | Password | Role |
| :--- | :--- | :--- | :--- |
| System Administrator | `admin@procurex.io` | `Demo@ProcureX2026!` | `ADMINISTRATOR` |
| Procurement Manager | `manager@procurex.io` | `Demo@ProcureX2026!` | `PROCUREMENT_MANAGER` |
| Procurement Officer | `officer@procurex.io` | `Demo@ProcureX2026!` | `PROCUREMENT_OFFICER` |
| Requisition Requester | `requester@procurex.io` | `Demo@ProcureX2026!` | `REQUESTER` |
| Department Approver | `approver@procurex.io` | `Demo@ProcureX2026!` | `APPROVER` |
| Finance Reviewer | `finance@procurex.io` | `Demo@ProcureX2026!` | `FINANCE_REVIEWER` |
| Compliance Auditor | `auditor@procurex.io` | `Demo@ProcureX2026!` | `AUDITOR` |
| Apex Supplies Vendor | `vendor@apexsupplies.com` | `Demo@ProcureX2026!` | `VENDOR_USER` |

> [!WARNING]
> Demo accounts are seeded **strictly** in `dev` and `test` environments. The `prod` profile never seeds default passwords.
