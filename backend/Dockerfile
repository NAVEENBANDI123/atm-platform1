# syntax=docker/dockerfile:1

# ---- Build stage ----
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
# Resolve dependencies first so this layer is cached unless pom.xml changes.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q clean package -DskipTests

# Explode the Spring Boot fat jar into layers for better runtime-image caching.
RUN java -Djarmode=layertools -jar target/*.jar extract --destination extracted

# ---- Runtime stage ----
FROM eclipse-temurin:21-jre-jammy

# curl is needed by the container HEALTHCHECK; clean up apt lists to keep it slim.
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app

# Run as an unprivileged user.
RUN groupadd -r atm && useradd -r -g atm atm

# Copy the exploded layers in cache-friendly order (least -> most volatile).
COPY --from=build /app/extracted/dependencies/ ./
COPY --from=build /app/extracted/spring-boot-loader/ ./
COPY --from=build /app/extracted/snapshot-dependencies/ ./
COPY --from=build /app/extracted/application/ ./

USER atm
EXPOSE 8080

# Sensible container-aware JVM defaults; override via JAVA_OPTS at runtime.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:InitialRAMPercentage=50.0 -XX:+UseG1GC -XX:+ExitOnOutOfMemoryError"

HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=10 \
    CMD curl -fsS http://localhost:8080/actuator/health/readiness || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS org.springframework.boot.loader.launch.JarLauncher"]

# OCI metadata (build args populated by CI; harmless defaults otherwise).
ARG VERSION=dev
ARG VCS_REF=local
LABEL org.opencontainers.image.title="atm-platform-backend" \
      org.opencontainers.image.description="ATM banking platform - Spring Boot backend" \
      org.opencontainers.image.source="https://github.com/NAVEENBANDI123/atm-platform1" \
      org.opencontainers.image.version="${VERSION}" \
      org.opencontainers.image.revision="${VCS_REF}"
