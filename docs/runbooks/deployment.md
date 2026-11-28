# Runbook: Deployment to Render Free Tier and Neon PostgreSQL

This runbook documents the steps for deploying ProcureX to the free cloud tier using **Render** and **Neon**.

---

## 1. Cloud Infrastructure Architecture

- **Web Service**: Render Free Web Service running multi-stage Docker container (`infra/deployment/Dockerfile`).
- **Database**: Neon Free Serverless PostgreSQL (PostgreSQL 16, pooled connection string).
- **Email**: Resend Transactional Email API (free tier).

---

## 2. One-Time Setup Checklist (External Actions)

1. **Neon PostgreSQL Database**:
   - Sign up at [neon.tech](https://neon.tech).
   - Create a project named `procurex`.
   - Copy the connection string details: host, database, user, password.
   - Note: Enable connection pooling (`-pooler` hostname) to preserve connections on free tiers.

2. **Resend Transactional Email (Optional for production invite emails)**:
   - Sign up at [resend.com](https://resend.com).
   - Generate an API Key.
   - Configure a verified sender domain or use `onboarding@resend.dev` for testing.

3. **Render Web Service Setup**:
   - Connect GitHub repository `abhijeetnardele24-hash/procurex` in Render dashboard.
   - Select **New +** -> **Blueprint**, and select the `render.yaml` file from the repository.
   - Alternatively, create a **Web Service**:
     - Environment: `Docker`
     - Dockerfile Path: `./infra/deployment/Dockerfile`
     - Context: `.`
     - Plan: `Free`
     - Health Check Path: `/actuator/health/readiness`
   - Set Environment Variables:
     - `SPRING_PROFILES_ACTIVE`: `prod`
     - `DATABASE_URL`: `jdbc:postgresql://<neon-host>:5432/<neon-db>?sslmode=require`
     - `DATABASE_USERNAME`: `<neon-user>`
     - `DATABASE_PASSWORD`: `<neon-password>`
     - `PROCUREX_BANK_ENCRYPTION_KEY`: `<generated-32-byte-base64>`
     - `SESSION_COOKIE_SECURE`: `true`
     - `RESEND_API_KEY`: `<resend-api-key>`
     - `STORAGE_TYPE`: `s3` (mandatory in `prod`; startup fails closed if set to `local`)
     - `AWS_S3_BUCKET`: `<durable-bucket-name>`
     - `AWS_S3_ENDPOINT`: `<s3-or-r2-endpoint-url>`
     - `AWS_REGION`: `us-east-1` (or `auto` for Cloudflare R2)
     - `AWS_ACCESS_KEY_ID`: `<s3-access-key>`
     - `AWS_SECRET_ACCESS_KEY`: `<s3-secret-key>`

---

## 3. Automated Continuous Deployment

- With `render.yaml`, Render automatically triggers a deployment when a commit reaches `main` and passes all GitHub Actions CI checks (`autoDeployTrigger: checksPass`).
- Health checks verify that the application has started and Flyway migrations have executed cleanly before traffic is routed to the new instance.

---

## 4. Verification Post-Deployment

1. Check readiness endpoint: `curl -I https://<render-subdomain>.onrender.com/actuator/health/readiness` (expect HTTP 200).
2. Visit web app in browser: `https://<render-subdomain>.onrender.com`.
3. Log in with initial provisioned administrator account.
