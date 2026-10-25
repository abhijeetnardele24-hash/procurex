# ADR-009: Free-Tier Deployment Topology and Constraints

## Status
Accepted

## Context
The project requires a genuine $0 free-tier cloud deployment for demonstrability, portfolio verification, and integration testing, while distinguishing between free-tier limitations and enterprise production readiness (Prompt Section 14).

## Decision
1. **Target Free-Tier Architecture**:
   - **Render Free Web Service**: One Dockerized Spring Boot service. A multi-stage Docker build builds the React SPA client with Vite, places the static assets into `src/main/resources/static/`, and packages the combined Spring Boot jar into an Alpine/Temurin container running as a non-root user.
   - **Neon Free PostgreSQL**: Managed serverless PostgreSQL (1 GB storage limit, TLS enabled) with pooled connection pooling and Flyway migrations applied at application startup.
   - **Resend Free**: Transactional email delivery over HTTPS REST API for user invitations and password resets.
   - **GitHub Actions**: Automated CI/CD running lint, tests, security scans, and deployment triggers.
2. **Configuration via Infrastructure as Code**:
   - `render.yaml` Blueprint spec defining the web service, environment variable placeholders, health check endpoint (`/actuator/health/readiness`), and automatic deployment trigger (`autoDeployTrigger: checksPass`).
3. **Explicit Operational Limitations**:
   - Render Free spins down after 15 minutes of inactivity; cold starts can take 45–75 seconds.
   - Ephemeral container filesystem: all persistent data must reside in PostgreSQL or external object storage.
   - Free-tier does not meet SRS production SLAs (99.5% uptime, 15-minute RPO / 1-hour RTO). Production deployments require paid instances with automatic backups and multi-zone availability.

## Consequences
- **Positive**: Zero financial cost, unified single-origin deployment (eliminates production CORS complexity), fully reproducible via Docker and Blueprint.
- **Negative**: Cold start latency on idle instances must be clearly documented.
