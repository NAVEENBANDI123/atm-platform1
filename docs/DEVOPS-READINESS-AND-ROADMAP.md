# VaultBank (core-banking-platform) — DevOps Readiness & Transformation Guide

> **Purpose of this document**
> This is a complete, evidence-based assessment of the current state of the
> `core-banking-platform` repository and a step-by-step guide describing
> **exactly what to change, where to change it, and why**, to turn it into a
> fully DevOps-enabled, cloud-deployable, production-grade application.
>
> Every finding below is based on a direct review of the actual source code,
> configuration files, Dockerfiles, CI workflow, and database migrations in
> this repository — not generic advice.

| Field | Value |
| --- | --- |
| Repository | `Naveen-Bandi-Dev/core-banking-platform` |
| Application | VaultBank — Core Banking Platform |
| Backend | Spring Boot 3.3.4, Java 21, Maven |
| Frontend | React 18, Vite, Redux Toolkit |
| Database | PostgreSQL 16 + Flyway migrations |
| Reviewed branch | `main` |
| Document version | 1.0 |

---

## Table of Contents

1. [Executive Summary](#1-executive-summary)
2. [Scorecard](#2-scorecard)
3. [Current State of Your Code — Detailed](#3-current-state-of-your-code--detailed)
4. [What a "Full DevOps Application" Means](#4-what-a-full-devops-application-means)
5. [Gap Analysis Table](#5-gap-analysis-table)
6. [Required Changes — Detailed, With File Locations](#6-required-changes--detailed-with-file-locations)
   - [6.1 Critical Security Fixes](#61-critical-security-fixes-do-these-first)
   - [6.2 Testing](#62-testing)
   - [6.3 Docker Hardening](#63-docker-hardening)
   - [6.4 Docker Compose](#64-docker-compose)
   - [6.5 CI/CD](#65-cicd)
   - [6.6 Kubernetes](#66-kubernetes)
   - [6.7 Observability](#67-observability)
   - [6.8 Cloud & Infrastructure as Code](#68-cloud--infrastructure-as-code)
7. [Target DevOps Architecture](#7-target-devops-architecture)
8. [Implementation Roadmap (6 Phases)](#8-implementation-roadmap-6-phases)
9. [Final Verdict](#9-final-verdict)

---

## 1. Executive Summary

The `core-banking-platform` is a **well-engineered application** with a clean,
professional codebase. The Spring Boot backend follows a textbook layered
architecture, the React frontend is modular and modern, and the project already
includes Docker images, a docker-compose stack, a working GitHub Actions CI
pipeline, and database migrations.

However, as a candidate for **production cloud deployment, it is not ready yet.**
The application layer is strong, but the **delivery and operations layers are
incomplete or missing**:

- There are **no Kubernetes manifests** of any kind.
- There is **no CD (Continuous Deployment)** — CI builds images but never
  publishes or deploys them.
- There is **no Infrastructure as Code** (Terraform/Helm) for any cloud.
- **Automated test coverage is effectively zero** (1 test file in the whole
  backend, 0 in the frontend).
- There is **no metrics/tracing** observability — only health checks.
- Several **dangerous security defaults** are committed to the repository
  (a fallback JWT signing secret, weak default DB passwords, and an automatic
  "reset all admin passwords to `password`" routine).

**Bottom line:** The code is production-quality as *software*, but the
repository is at a **"developer/demo complete"** DevOps maturity level. This
document explains precisely how to close the gap.

---

## 2. Scorecard

| Dimension | Score (0-100) | Summary |
| --- | --- | --- |
| **DevOps Maturity** | **52** | CI + Docker exist; CD, K8s, IaC, observability missing. |
| **Production Readiness** | **30** | Blocked by security defaults, no K8s, no tests. |
| **Kubernetes Readiness** | **5** | No manifests at all (app *supports* probes though). |
| **Cloud Readiness** | **20** | 12-factor-ish & stateless, but no cloud plumbing/IaC. |

**Readiness by environment:**

| Environment | Score | Reasoning |
| --- | --- | --- |
| Development | 90 | One-command `docker compose up`, seeded users, Swagger, MailHog. |
| QA | 65 | Deployable, but near-zero automated tests shift the burden to manual QA. |
| UAT | 45 | Functional, but unsafe defaults and no environment separation. |
| Production | 20 | Blocked — see [Final Verdict](#9-final-verdict). |

> **Can this repository be deployed to production today? NO.**
> See [Section 9](#9-final-verdict) for the exact blockers.

---

## 3. Current State of Your Code — Detailed

This section describes what **currently exists** in the repository, area by area.

### 3.1 Project Structure — Strong

The backend uses a clean, layered package structure under
`backend/src/main/java/com/atm/`:

```
controller/   -> 18 REST controllers (Account, Loan, Card, Transaction, ...)
service/      -> service interfaces
service/impl/ -> service implementations (interface/impl separation)
repository/   -> Spring Data JPA repositories
entity/       -> JPA entities + enums
dto/request/  -> inbound request DTOs (with validation)
dto/response/ -> outbound response DTOs
mapper/       -> MapStruct mappers (entity <-> DTO)
security/     -> JWT filter, provider, SecurityConfig, user details
audit/        -> AOP-based audit logging
config/       -> app properties, async, OpenAPI, JPA auditing, seed runner
exception/    -> global exception handler + typed exceptions
util/         -> EMI calculator, account-number/identifier generators
```

The frontend under `frontend/src/` is feature-sliced and modular:

```
api/         -> axios client
app/         -> Redux store
components/   -> shared layout/UI components
features/     -> auth/account slices + RTK Query APIs
pages/customer/ , pages/employee/  -> role-separated pages
routes/      -> ProtectedRoute guard
```

**Assessment:** Separation of concerns is excellent on both tiers. The app is a
monorepo with two independent build roots (`backend/` Maven, `frontend/` npm),
which is appropriate for this project size. The app is **stateless** (JWT,
`SessionCreationPolicy.STATELESS`), which is good for horizontal scaling.

### 3.2 Git & Repository Standards — Good, with gaps

**Present and good:**
- `README.md` — comprehensive (overview, stack, architecture, quick start, API).
- `CONTRIBUTING.md` — documents branch strategy and Conventional Commits.
- `.gitignore` — high quality (ignores `.env`, secrets, build output, IDE files).
- `.editorconfig`, `.env.example`, `LICENSE`, `.github/pull_request_template.md`.

**Missing:**
- No git tags, no `CHANGELOG`, no release automation.
- Version is hardcoded (`1.0.0`) in `backend/pom.xml` and `frontend/package.json`.
- No Dependabot/Renovate for dependency updates.

### 3.3 Build Automation — Works, not fully reproducible

- **Backend** (`backend/pom.xml`): clean Spring Boot 3.3.4 parent, Java 21,
  MapStruct + Lombok annotation processors correctly configured, fat jar via
  `spring-boot-maven-plugin`. The Dockerfile uses `mvn dependency:go-offline`
  for layer caching — good.
- **Frontend** (`frontend/package.json`): standard Vite scripts, ESLint +
  Prettier configured, `.nvmrc` present. **However**, the frontend Dockerfile
  runs `npm install` instead of `npm ci`, so builds are **not reproducible**
  even though `package-lock.json` exists.
- **No dependency vulnerability scanning** anywhere (no OWASP dependency-check,
  no `npm audit` gate, no Trivy).
- **No artifact is published** — images are built in CI but never pushed to a
  registry.

### 3.4 Testing — Critical weakness

- **Backend:** exactly **one** test file — `JwtTokenProviderTest.java` (2 tests).
- **Frontend:** **zero** tests; no test framework configured; no `test` script.
- **No coverage tooling** (no JaCoCo), **no integration tests** (no
  `@SpringBootTest`, no Testcontainers), **no mocking-based service tests**.

For a banking platform, the absence of tests on money movement, transactions,
and RBAC is the single most important code-quality gap.

### 3.5 Docker — Backend good, frontend needs hardening

| Check | Backend | Frontend |
| --- | --- | --- |
| Dockerfile exists | Yes (`backend/Dockerfile`) | Yes (`frontend/Dockerfile`) |
| Multi-stage build | Yes | Yes |
| Non-root user | Yes (`atm` user) | **No — runs as root** |
| Reproducible install | Yes (`dependency:go-offline`) | **No (`npm install`)** |
| In-image HEALTHCHECK | **No** | **No** |
| JVM container flags | **No** | n/a |
| `.dockerignore` | Yes | Yes |

### 3.6 Docker Compose — Dev only

`docker-compose.yml` and `docker-compose.dev.yml` are **byte-identical**
(verified via MD5). Services present: **backend, frontend, Postgres 16,
MailHog**. No Redis (not currently used). The stack is fine for local
development but is **not production-grade**: it publishes the DB port to the
host, uses weak default passwords, bakes secrets inline, and enables the demo
password reset.

### 3.7 CI/CD — CI present, CD absent

`.github/workflows/ci.yml` exists with 3 jobs:
1. Backend `mvn verify`
2. Frontend lint + build
3. `docker compose build` (gated on the first two)

**Missing:** no image push to a registry, no deployment job, no environments or
approvals, no security scanning, **no Jenkinsfile, no GitLab CI**.

### 3.8 Kubernetes — Nothing exists

A repository-wide search found **no** Deployment, Service, Ingress, ConfigMap,
Secret, HPA, Helm chart, or Kustomize files. The only positive: the app already
enables Spring Boot liveness/readiness probe groups
(`management.endpoint.health.probes.enabled=true`), so wiring K8s probes later
will be easy.

### 3.9 Security — Strong primitives, dangerous defaults

**Good controls already in place:** BCrypt password hashing, JWT access +
refresh tokens, login OTP (2FA) for staff, fine-grained RBAC, CSP and
`frameOptions deny` headers, stateless sessions, account lock after 5 failed
attempts, externalized config, and `.env` ignored by git.

**Dangerous defaults (detailed in [6.1](#61-critical-security-fixes-do-these-first)):**
- A committed fallback JWT signing secret.
- An on-startup routine (`DemoSeedRunner`) that resets privileged accounts to
  the password `password` when `DEMO_RESET_PASSWORDS=true` (the default).
- Weak default DB passwords committed in config and compose.
- The well-known BCrypt hash of `password` seeded for admin/superadmin via
  Flyway migrations that run in every environment.

### 3.10 Observability — Health checks only

- Spring Boot Actuator is present but exposes only `health,info`.
- **No metrics** endpoint (no `micrometer-registry-prometheus` dependency).
- **No distributed tracing** (no Micrometer Tracing / OpenTelemetry).
- Logging is plain-text console via Logback; the pattern includes a `traceId`
  slot, but nothing populates it because tracing is not configured.
- No Prometheus/Grafana configuration, no JSON structured logging.

### 3.11 Cloud Readiness — Portable but unplumbed

The app is cloud-portable in principle (env-driven config, stateless), but there
is **no** container registry wiring, **no** Kubernetes target, **no** managed
database configuration, **no** secrets manager integration, **no** load
balancer / TLS, and **no** Infrastructure as Code for AWS, Azure, or GCP.

---

## 4. What a "Full DevOps Application" Means

To call this a "full DevOps application", the repository must support the entire
software delivery lifecycle as automated, repeatable, observable, and secure:

1. **Source control discipline** — branch strategy, tags, releases, automated
   dependency updates.
2. **Reproducible builds** — locked dependencies, deterministic Docker images.
3. **Automated testing** — unit, integration, and frontend tests with coverage
   gates enforced in CI.
4. **Continuous Integration** — build, test, scan on every push/PR.
5. **Continuous Delivery/Deployment** — build images, push to a registry, and
   deploy automatically to environments with approvals.
6. **Containerization best practices** — multi-stage, non-root, minimal,
   healthchecked, scanned images.
7. **Orchestration** — Kubernetes manifests/Helm with probes, resource limits,
   autoscaling, secrets, and config separation.
8. **Infrastructure as Code** — Terraform/Helm describing the cloud environment.
9. **Observability** — metrics (Prometheus), dashboards (Grafana), tracing
   (OpenTelemetry), and structured logs.
10. **Security throughout** — no secrets in source, secret managers, image and
    dependency scanning, least privilege.

This repository currently satisfies items 1, 2 (partially), 4 (partially), and
6 (partially). The rest are the subject of [Section 6](#6-required-changes--detailed-with-file-locations).

---

## 5. Gap Analysis Table

| Area | Current Status | Missing Items | Priority |
| --- | --- | --- | --- |
| Project structure | Strong, layered | (optional) Maven multi-module | Low |
| Git standards | Good | Tags, CHANGELOG, release automation, Dependabot | Medium |
| Build automation | Works | `npm ci`, vuln scanning, artifact publishing | Medium |
| Testing | ~0% coverage | Unit + integration + frontend tests, JaCoCo gate | **Critical** |
| Docker (backend) | Good | HEALTHCHECK, JVM flags, pinned digest | Medium |
| Docker (frontend) | Partial | Non-root user, `npm ci`, HEALTHCHECK | High |
| Docker Compose | Dev only | True prod compose, secrets, resource limits | High |
| CI | Present | Tests, security scans | Medium |
| CD | None | Image push, deploy jobs, approvals, Jenkinsfile | High |
| Kubernetes | None | Deployment/Service/Ingress/ConfigMap/Secret/HPA/probes/Helm | **Critical** |
| Security defaults | Risky | Remove fallback JWT secret, disable demo reset, secret manager | **Critical** |
| Observability | Health only | Prometheus metrics, tracing, JSON logs, dashboards | High |
| Cloud / IaC | None | Terraform/Helm, managed DB, registry, LB/TLS, secrets manager | **Critical** |
| Versioning/Release | Static | Tagging + semantic versioning + release pipeline | Medium |

---

## 6. Required Changes — Detailed, With File Locations

Each change below tells you **what to change**, **where (exact file path)**, and
**why**. Code snippets are ready to adapt.

### 6.1 Critical Security Fixes (do these FIRST)

These must be fixed before any non-local deployment.

#### Fix 1 — Remove the committed fallback JWT secret

- **Where:** `backend/src/main/resources/application.yml` and
  `docker-compose.yml`.
- **Current problem:** the JWT secret has a hardcoded default fallback
  (`app.jwt.secret: ${JWT_SECRET:change-me-...}`). If the env var is unset, the
  app boots with a **publicly known** signing key, allowing anyone to forge
  valid tokens (full authentication bypass).
- **What to change:** remove the default value so the app **fails fast** when
  the secret is missing, and validate minimum length.

```yaml
# application.yml  -> app.jwt section
app:
  jwt:
    secret: ${JWT_SECRET}            # NO default; must be supplied
    expiration-ms: ${JWT_EXP_MS:900000}
```

Add a startup guard (for example in `JwtTokenProvider` or a `@PostConstruct`
validator) that throws if the secret is null or shorter than 32 bytes.

#### Fix 2 — Disable the demo password reset by default

- **Where:** `backend/src/main/java/com/atm/config/DemoSeedRunner.java`,
  `backend/src/main/java/com/atm/config/AppProperties.java`,
  `application.yml`, `docker-compose.yml`.
- **Current problem:** `DemoSeedRunner` runs on **every startup** when
  `app.demo.reset-passwords=true` (the current default), resetting `superadmin`,
  `admin`, etc. to the password `password`. If deployed with defaults, the admin
  account is `admin/password`.
- **What to change:**
  1. Default `app.demo.reset-passwords` to `false`.
  2. Gate the runner so it only activates in non-production profiles:

```java
@Slf4j
@Component
@Profile({"dev", "local", "demo"})           // never active under 'prod'
@RequiredArgsConstructor
public class DemoSeedRunner implements CommandLineRunner { ... }
```

#### Fix 3 — Remove weak default DB passwords

- **Where:** `application.yml`, `application-docker.yml`, `docker-compose.yml`.
- **Current problem:** defaults such as `DB_PASSWORD:admin123` / `atm` are
  committed.
- **What to change:** require the variable with no default
  (`${DB_PASSWORD}`) and supply it from a secret store at deploy time.

#### Fix 4 — Separate seed/demo data from production migrations

- **Where:** `backend/src/main/resources/db/migration/V2__seed_data.sql`,
  `V3__...sql`, `V4__...sql`.
- **Current problem:** these migrations insert the well-known BCrypt hash of
  `password` for privileged users and run in **every** environment because
  Flyway applies all migrations on the default classpath location.
- **What to change:** move demo/seed inserts into a profile-specific Flyway
  location and only enable it for non-prod:

```yaml
# application.yml (base) -> production-safe schema only
spring:
  flyway:
    locations: classpath:db/migration

---
# application-dev.yml (or a 'demo' profile) -> add seed data
spring:
  config:
    activate:
      on-profile: dev
  flyway:
    locations: classpath:db/migration,classpath:db/seed
```

Then move the seed `INSERT` statements out of `db/migration` and into
`db/seed`. Production runs schema only; dev runs schema + seed.

#### Fix 5 — Lock down Swagger and error detail in production

- **Where:** `backend/src/main/java/com/atm/security/SecurityConfig.java`
  (the `PUBLIC_PATHS` allowing `/swagger-ui/**`, `/v3/api-docs/**`) and
  `application.yml` (`server.error.include-message: always`).
- **What to change:** disable or authenticate Swagger under the `prod` profile,
  and set `server.error.include-message: never` (or `on-param`) in production to
  avoid leaking internal exception messages.

#### Fix 6 — Introduce real secrets management

- **Where:** new — Kubernetes `Secret` + (recommended) External Secrets
  Operator / Sealed Secrets, or cloud secret managers (AWS Secrets Manager,
  Azure Key Vault, GCP Secret Manager).
- **Why:** secrets must never live in `application.yml`, `docker-compose.yml`,
  or git. They should be injected at runtime.

### 6.2 Testing

- **Where:** `backend/src/test/java/com/atm/...` and a new frontend test setup.
- **What to add:**
  - Backend unit tests for services (especially `TransactionServiceImpl`,
    `AccountServiceImpl`, `AuthServiceImpl`) using Mockito.
  - Backend integration tests with `@SpringBootTest` + **Testcontainers**
    (PostgreSQL) for repositories and controllers.
  - Frontend tests with **Vitest + React Testing Library**.
  - **JaCoCo** coverage with an enforced minimum.

Add JaCoCo to `backend/pom.xml`:

```xml
<plugin>
  <groupId>org.jacoco</groupId>
  <artifactId>jacoco-maven-plugin</artifactId>
  <version>0.8.12</version>
  <executions>
    <execution><goals><goal>prepare-agent</goal></goals></execution>
    <execution>
      <id>report</id><phase>test</phase><goals><goal>report</goal></goals>
    </execution>
    <execution>
      <id>check</id><goals><goal>check</goal></goals>
      <configuration>
        <rules>
          <rule>
            <element>BUNDLE</element>
            <limits>
              <limit><counter>LINE</counter><value>COVEREDRATIO</value>
                <minimum>0.60</minimum></limit>
            </limits>
          </rule>
        </rules>
      </configuration>
    </execution>
  </executions>
</plugin>
```

Add to `frontend/package.json`:

```json
{
  "scripts": {
    "test": "vitest run",
    "test:watch": "vitest"
  },
  "devDependencies": {
    "vitest": "^2.0.0",
    "@testing-library/react": "^16.0.0",
    "@testing-library/jest-dom": "^6.4.0",
    "jsdom": "^24.0.0"
  }
}
```

### 6.3 Docker Hardening

#### Backend — `backend/Dockerfile`

Add a non-root-safe runtime with healthcheck and container-aware JVM flags:

```dockerfile
# ---- Build stage ----
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q clean package -DskipTests

# ---- Runtime stage ----
FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
LABEL org.opencontainers.image.source="https://github.com/Naveen-Bandi-Dev/core-banking-platform" \
      org.opencontainers.image.title="vaultbank-backend"
RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd -r atm && useradd -r -g atm atm
COPY --from=build /app/target/*.jar app.jar
RUN chown -R atm:atm /app
USER atm
EXPOSE 8080
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+UseG1GC -Djava.security.egd=file:/dev/./urandom"
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
  CMD curl -fsS http://localhost:8080/actuator/health/liveness || exit 1
ENTRYPOINT ["sh","-c","java $JAVA_OPTS -jar app.jar"]
```

#### Frontend — `frontend/Dockerfile`

Use `npm ci`, run nginx as the unprivileged `nginx` user on port 8080, add a
healthcheck:

```dockerfile
# ---- Build stage ----
FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

# ---- Runtime stage ----
FROM nginx:1.27-alpine
RUN apk add --no-cache curl
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
RUN chown -R nginx:nginx /usr/share/nginx/html /var/cache/nginx /var/run \
    && touch /var/run/nginx.pid && chown nginx:nginx /var/run/nginx.pid
USER nginx
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=3s --retries=3 \
  CMD curl -fsS http://localhost:8080/ || exit 1
CMD ["nginx", "-g", "daemon off;"]
```

> Also change `listen 80;` to `listen 8080;` in `frontend/nginx.conf` to match
> the non-root port.

### 6.4 Docker Compose

- **Where:** add a new `docker-compose.prod.yml` (keep the existing dev file).
- **What to change vs. dev:** do **not** publish the DB port, use Docker
  secrets (or env from a secret store), set `DEMO_RESET_PASSWORDS=false`, add
  resource limits and restart policies, and split internal/web networks. See the
  example provided in the project's audit notes; the key differences are:
  - `secrets:` block for `db_password` and `jwt_secret`.
  - `networks: { internal: { internal: true }, web: {} }`.
  - `deploy.resources.limits` per service.
  - No `ports:` mapping on the database service.

### 6.5 CI/CD

#### Extend GitHub Actions — `.github/workflows/`

Add: run frontend tests, enforce JaCoCo coverage, add CodeQL + Trivy scanning,
build and **push** images to a registry (GHCR/ECR/ACR/Artifact Registry) on
`main`, then a gated deploy job.

#### Add a Jenkins pipeline — new file `Jenkinsfile` at repo root

A complete declarative pipeline that: checks out, builds & tests backend,
lints & builds frontend, runs dependency + image scans, builds and pushes both
images, deploys to staging on `main`, and requires a manual `input` approval to
promote to production via `kubectl set image` + `rollout status`. (Full pipeline
text is included in the audit notes and can be dropped in as-is.)

### 6.6 Kubernetes

- **Where:** add a new `k8s/` directory (or a Helm chart under `charts/`).
- **What to add (minimum):**
  - `backend-deployment.yaml`, `backend-service.yaml`
  - `frontend-deployment.yaml`, `frontend-service.yaml`
  - `ingress.yaml` (TLS via cert-manager)
  - `configmap.yaml` (non-secret `app.*` / CORS values)
  - `secret.yaml` (JWT secret, DB password — ideally via External/Sealed Secrets)
  - `hpa.yaml` (CPU-based autoscaling)
  - A Flyway **migration Job or init container** so multiple replicas don't race
    on migrations.

Wire probes to the actuator groups the app **already** supports:

```yaml
livenessProbe:
  httpGet: { path: /actuator/health/liveness, port: 8080 }
  initialDelaySeconds: 60
  periodSeconds: 15
readinessProbe:
  httpGet: { path: /actuator/health/readiness, port: 8080 }
  initialDelaySeconds: 30
  periodSeconds: 10
resources:
  requests: { cpu: "250m", memory: "512Mi" }
  limits:   { cpu: "1",    memory: "1Gi" }
securityContext:
  runAsNonRoot: true
  allowPrivilegeEscalation: false
  readOnlyRootFilesystem: true
  capabilities: { drop: ["ALL"] }
```

### 6.7 Observability

- **Where:** `backend/pom.xml`, `application.yml`, `logback-spring.xml`.
- **What to add:**
  1. Metrics — add the Prometheus registry dependency and expose the endpoint:

```xml
<dependency>
  <groupId>io.micrometer</groupId>
  <artifactId>micrometer-registry-prometheus</artifactId>
  <scope>runtime</scope>
</dependency>
```

```yaml
management:
  endpoints:
    web:
      exposure:
        include: health,info,metrics,prometheus
  metrics:
    tags:
      application: vaultbank-backend
```

  2. Tracing — add Micrometer Tracing + an OTLP exporter so the `traceId`
     already in the log pattern is populated:

```xml
<dependency>
  <groupId>io.micrometer</groupId>
  <artifactId>micrometer-tracing-bridge-otel</artifactId>
</dependency>
<dependency>
  <groupId>io.opentelemetry</groupId>
  <artifactId>opentelemetry-exporter-otlp</artifactId>
</dependency>
```

  3. Logs — switch Logback to a JSON encoder (e.g. logstash-logback-encoder)
     for ingestion by Loki/ELK.
  4. Add Prometheus scrape config + Grafana dashboards (under `monitoring/`).

### 6.8 Cloud & Infrastructure as Code

- **Where:** new `infra/` (Terraform) and `charts/` (Helm) directories.
- **What to add:** Terraform modules for network/VPC, a managed Kubernetes
  cluster (EKS/AKS/GKE), a managed PostgreSQL (RDS/Azure DB/Cloud SQL), a
  container registry (ECR/ACR/Artifact Registry), a secrets manager, and a load
  balancer/Ingress with managed TLS. Externalize secrets via the External
  Secrets Operator or Sealed Secrets.

---

## 7. Target DevOps Architecture

The intended end-to-end flow and how the repo maps onto it today:

```
Developer ──push──▶ GitHub ──▶ CI/CD ──▶ Docker Registry ──▶ Kubernetes ──▶ Load Balancer ──▶ Application ──▶ Database
   DONE            DONE       CI only       MISSING            MISSING        MISSING          DONE          dev only
```

What exists today, step by step:

```
Developer
  └─▶ GitHub (main + feature branches, PR template, CONTRIBUTING)   [DONE]
        └─▶ GitHub Actions CI (build + lint + 1 test + compose build) [PARTIAL]
              └─▶ push image to registry                              [MISSING]
                    └─▶ Kubernetes cluster                            [MISSING]
                          └─▶ Ingress / Load Balancer + TLS           [MISSING]
                                └─▶ App containers (backend+frontend) [DONE - images build]
                                      └─▶ PostgreSQL (compose, dev)   [PARTIAL]
```

The **application + database tiers (right side) are well built**; the
**delivery chain in the middle (registry → Kubernetes → load balancer) is
entirely absent.** Note that the frontend nginx already reverse-proxies `/api`
to `backend:8080`, which maps cleanly onto a Kubernetes Service once manifests
exist.

---

## 8. Implementation Roadmap (6 Phases)

**Phase 1 — Immediate Fixes (security & correctness)**
- Remove the hardcoded JWT secret fallback; fail fast if unset/short. (6.1)
- Default `DEMO_RESET_PASSWORDS=false`; gate `DemoSeedRunner` to non-prod. (6.1)
- Remove weak DB password defaults; require env-supplied values. (6.1)
- Separate seed data from production migrations. (6.1)
- Add a meaningful test baseline (auth, transfer, RBAC) + JaCoCo gate. (6.2)

**Phase 2 — Dockerization hardening**
- Apply the hardened frontend Dockerfile (non-root, `npm ci`, healthcheck). (6.3)
- Add JVM flags + healthcheck to the backend image. (6.3)
- Create a genuine `docker-compose.prod.yml` with secrets + limits. (6.4)
- Add Trivy image scanning. (6.5)

**Phase 3 — CI/CD**
- Extend GitHub Actions or add the `Jenkinsfile`: build → test → scan → push →
  deploy with environment approvals. (6.5)
- Add Dependabot, CodeQL, semantic version tagging + release notes. (3.2)

**Phase 4 — Kubernetes**
- Author Deployments/Services/Ingress/ConfigMap/Secret/HPA with probes. (6.6)
- Package as a Helm chart. (6.6)
- Run Flyway as an init container or pre-deploy Job. (6.6)
- Add NetworkPolicies + pod security context. (6.6)

**Phase 5 — Cloud Deployment**
- Terraform: network, managed K8s, managed PostgreSQL, registry, secrets
  manager, load balancer + managed TLS. (6.8)
- Externalize secrets via External Secrets Operator / Sealed Secrets. (6.8)

**Phase 6 — Monitoring & Observability**
- Add Prometheus metrics + expose endpoint; deploy Prometheus + Grafana. (6.7)
- Add OpenTelemetry tracing and JSON structured logs. (6.7)
- Define SLOs, alerts, and DB backup/restore runbooks.

---

## 9. Final Verdict

| Score | Value |
| --- | --- |
| DevOps Maturity | **52 / 100** |
| Production Readiness | **30 / 100** |
| Kubernetes Readiness | **5 / 100** |
| Cloud Readiness | **20 / 100** |

### Can this repository be deployed to production today? **NO.**

**Hard blockers:**

1. **Critical security defaults** — committed fallback JWT secret, an on-startup
   routine that resets admin passwords to `password`, and weak default DB
   passwords. Any one of these is a full account-takeover risk. *(See 6.1.)*
2. **No Kubernetes artifacts** — nothing to deploy to a cluster. *(See 6.6.)*
3. **No CD / no image registry** — CI builds images but never publishes or
   deploys them. *(See 6.5.)*
4. **No Infrastructure as Code / managed cloud services.** *(See 6.8.)*
5. **Near-zero automated test coverage** for a banking platform. *(See 6.2.)*
6. **No production observability** — health checks only. *(See 6.7.)*

**Conclusion:** The codebase is impressive and above average in design quality —
it is **production-ready as an application**, but **not production-ready as a
deployable cloud system.** Completing Phases 1–4 of the roadmap will move it to
a genuinely deployable state; Phases 5–6 make it operable at production grade.

---

*This document was generated from a direct, file-by-file review of the
repository. A Microsoft Word version (`DEVOPS-READINESS-AND-ROADMAP.docx`) is
available alongside this file in the `docs/` directory.*
