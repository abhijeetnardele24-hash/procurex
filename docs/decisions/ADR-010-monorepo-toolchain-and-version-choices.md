# ADR-010: Monorepo Toolchain and Technology Version Baseline

## Status
Accepted

## Context
A unified monorepo ensures atomic changes, end-to-end type safety, synchronized migrations, and automated quality gates across backend, frontend, and infrastructure (Prompt Section 4).

## Decision
1. **Monorepo Directory Layout**:
   - `apps/api`: Spring Boot 4.1.3, Java 21 LTS, Maven with committed Maven Wrapper (`./mvnw`).
   - `apps/web`: React 18.3.1, TypeScript 5.9.3, Vite 8.4.0, Vitest 5.1.2, React Router 7.18.7, TanStack Query v5, React Hook Form 7, Zod 4.6.7, and Bootstrap 5.3 with custom SCSS design tokens.
   - `infra/compose`: Docker Compose configurations for local full-stack execution.
   - `docs/`: ADRs, runbooks, architecture diagrams, traceability matrix.
2. **Pinned Versions**:
   - **Java**: 21 LTS (Eclipse Adoptium Temurin 21.0.12+8).
   - **Spring Boot**: 4.1.3 (pinned via parent pom).
   - **PostgreSQL**: 16.x (the CI service is pinned to the `postgres:16-alpine` major line).
   - **Node.js**: 24 LTS (minimum supported runtime 22.12; local runtime Node v24.11.1, npm 11.6.2).
   - **React**: 18.3.1.
   - **TypeScript**: 5.9.3.
   - **Vite**: 8.4.0.
   - **Vitest**: 5.1.2.
   - **React Router**: 7.18.7.
   - **Zod**: 4.6.7.
   - **Bootstrap**: 5.3.8.
3. **Quality Gates & Linters**:
   - Backend: Maven Enforcer (pinning Java/Maven), Checkstyle, JaCoCo code coverage, ArchUnit module tests.
   - Frontend: ESLint, Prettier, TypeScript strict mode (`tsc --noEmit`), Vitest for unit tests, axe-core for accessibility checks.
   - End-to-End: Playwright for browser testing against integrated backend and frontend.

## Consequences
- **Positive**: Cohesive version control, lockfile reproducibility, no version drift between API and client.
- **Negative**: Monorepo CI workflows must orchestrate both Maven and npm toolchains.
