# ==============================================================================
# Multi-stage Dockerfile for ProcureX Single-Container Unified Deployment
# ==============================================================================

# Stage 1: Build Frontend Assets
FROM node:24-alpine AS web-builder
WORKDIR /build/web

COPY apps/web/package*.json ./
RUN npm ci

COPY apps/web/ ./
RUN npm run build

# Stage 2: Build Backend Application with Bundled Static Frontend
FROM eclipse-temurin:21-jdk-alpine AS api-builder
WORKDIR /build/api

# Copy Maven Wrapper and POM first for dependency caching
COPY apps/api/.mvn/ .mvn/
COPY apps/api/mvnw apps/api/pom.xml ./
RUN chmod +x mvnw && ./mvnw dependency:go-offline -B

# Copy API sources
COPY apps/api/src/ ./src/

# Copy React build artifacts into Spring Boot static resources
COPY --from=web-builder /build/web/dist/ ./src/main/resources/static/

# Package executable production jar
RUN ./mvnw package -DskipTests -B

# Stage 3: Minimal Hardened Production Runtime
FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app

# Install curl for health checks
RUN apk --no-cache add curl tzdata

# Create non-root user
RUN addgroup -S appgroup && adduser -S appuser -G appgroup

# Create scratch directory for file uploads
RUN mkdir -p /tmp/procurex/attachments && chown -R appuser:appgroup /tmp/procurex

# Copy packaged jar
COPY --from=api-builder /build/api/target/procurex-api-*.jar /app/procurex.jar
RUN chown appuser:appgroup /app/procurex.jar

USER appuser

EXPOSE 8080

ENV SPRING_PROFILES_ACTIVE=prod \
    JAVA_TOOL_OPTIONS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -Djava.security.egd=file:/dev/./urandom"

HEALTHCHECK --interval=15s --timeout=5s --retries=3 --start-period=40s \
  CMD sh -c "curl -f http://localhost:${PORT:-8080}/actuator/health/readiness || exit 1"

ENTRYPOINT ["java", "-jar", "/app/procurex.jar"]
