# ADR-010: Monorepo Toolchain and Technology Version Baseline

## Status
Accepted

## Context
A unified monorepo ensures atomic changes, end-to-end type safety, synchronized migrations, and automated quality gates across backend, frontend, and infrastructure (Prompt Section 4).

## Decision
1. **Monorepo Directory Layout**:
   - `apps/api`: Spring Boot 3.3.5, Java 21 LTS, Maven 3.9.x with committed Maven Wrapper (`./mvnw`).
   - `apps/web`: React 18, TypeScript 5.5, Vite 5, React Router 6, TanStack Query v5, React Hook Form 7, Zod 3, Bootstrap 5.3 with custom SCSS design tokens.
   - `infra/compose`: Docker Compose configurations for local full-stack execution.
   - `docs/`: ADRs, runbooks, architecture diagrams, traceability matrix.
2. **Pinned Versions**:
   - **Java**: 21 LTS (Eclipse Adoptium Temurin 21.0.12+8).
   - **Spring Boot**: 3.3.5 (pinned via parent pom).
   - **PostgreSQL**: 16.3 (tested locally and compatible with Neon).
   - **Node.js**: 20 LTS / 22+ (local runtime Node v24.11.1, npm 11.6.2).
   - **React**: 18.3.1.
   - **TypeScript**: 5.5.4.
   - **Vite**: 5.4.2.
   - **Bootstrap**: 5.3.3.
3. **Quality Gates & Linters**:
   - Backend: Maven Enforcer (pinning Java/Maven), Checkstyle, JaCoCo code coverage, ArchUnit module tests.
   - Frontend: ESLint, Prettier, TypeScript strict mode (`tsc --noEmit`), Vitest for unit tests, axe-core for accessibility checks.
   - End-to-End: Playwright for browser testing against integrated backend and frontend.

## Consequences
- **Positive**: Cohesive version control, lockfile reproducibility, no version drift between API and client.
- **Negative**: Monorepo CI workflows must orchestrate both Maven and npm toolchains.
