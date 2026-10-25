# Runbook: Incident Basics and Triaging

This runbook provides basic triage steps for production and staging incidents on ProcureX.

---

## 1. Severity Levels

- **Severity 1 (Critical)**: Complete outage or critical security breach; platform unavailable or data leak.
- **Severity 2 (High)**: Core workflow blocked (e.g. users cannot submit or approve requisitions) with no workaround.
- **Severity 3 (Medium)**: Non-critical feature broken or partial degradation (e.g. document preview slow).
- **Severity 4 (Low)**: Minor UI cosmetic defect or documentation typo.

---

## 2. Initial Triaging Steps

1. **Verify Health Endpoints**:
   ```bash
   curl -i https://<app-domain>/actuator/health
   curl -i https://<app-domain>/actuator/health/readiness
   ```
2. **Inspect Structured Application Logs**:
   - Check Render logs or local console for exception stack traces, correlating by `correlationId`.
   - Grep for `ERROR` level logs:
     - Check database connectivity failures (HikariCP pool timeouts).
     - Check constraint violations or deadlocks.
3. **Database Health**:
   - Check Neon dashboard for CPU, active connections, and compute state (active vs. paused).
   - If database connections are exhausted, verify connection pool max size (`spring.datasource.hikari.maximum-pool-size=10`).
4. **Security Lockout / Token Failures**:
   - Verify if an IP or user account was locked due to brute force throttling (`FR-AUTH-005`).
   - If a compromised account is detected, invoke the session revocation API (`POST /api/v1/auth/sessions/revoke-all`) to terminate all active sessions immediately.
