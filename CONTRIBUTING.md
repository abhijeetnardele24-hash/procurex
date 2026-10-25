# Contributing to ProcureX

Thank you for your interest in contributing to **ProcureX**! As an enterprise-grade procurement platform, we enforce rigorous engineering discipline, security, and verification.

---

## 1. Code of Conduct and Standards

- **Conventional Commits**: Every commit must follow [Conventional Commits](https://www.conventionalcommits.org/):
  ```text
  feat(requisition): add fixed-precision monetary calculation
  fix(auth): invalidate all sessions on user suspension
  test(approval): assert self-approval prohibition
  docs(adr): record decision on vendor bank details encryption
  ```
  Every feature or fix commit body must reference the relevant SRS requirement ID(s) and detail the verification performed.
- **Traceability**: All business logic and user-facing capabilities must trace directly to an SRS requirement ID (e.g. `FR-REQ-001`, `FR-APR-005`).
- **No Mocking in Production**: Dead buttons, mock data endpoints, and UI-only authorization are prohibited.

---

## 2. Git Workflow

1. Fork or branch from `main`.
2. Name your branch descriptively: `feat/requisition-line-items` or `fix/session-invalidation`.
3. Ensure all local tests and lint checks pass before opening a pull request.
4. Open a pull request against `main`. Fill out the Pull Request Template completely.
5. All CI quality gates must pass (Maven verify, npm test, lint, Playwright smoke tests, security scans).

---

## 3. Development Setup

See the [Local Development Runbook](docs/runbooks/local-development.md) for step-by-step setup instructions.

```bash
# 1. Start local PostgreSQL
# Ensure PostgreSQL 16 is running locally or via Docker Compose:
docker compose up -d

# 2. Start the API
cd apps/api
./mvnw spring-boot:run

# 3. Start the Web Client
cd apps/web
npm install
npm run dev
```

---

## 4. Quality Gates Checklist

Before submitting code:
- [ ] Backend: `./mvnw test` and `./mvnw checkstyle:check` pass.
- [ ] Frontend: `npm run lint` and `npm run test` pass.
- [ ] Security: No secrets or credentials committed in code or configuration.
- [ ] Accessibility: WCAG 2.2 AA contrast, labels, and keyboard navigability verified.
- [ ] Traceability: Updated `docs/traceability/phase-1.csv` if requirements were impacted.
