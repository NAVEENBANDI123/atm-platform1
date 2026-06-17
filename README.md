<div align="center">

![VaultBank — Secure Core Banking Platform](.github/assets/banner.svg)

# VaultBank — Secure Core Banking Platform

**A production-grade, full-stack core banking system** that re-engineers a legacy ATM
application into a secure, multi-role banking platform with a clean, layered Spring Boot
backend and a modern React front end.

[![CI](https://github.com/Naveen-Bandi-Dev/core-banking-platform/actions/workflows/ci.yml/badge.svg)](https://github.com/Naveen-Bandi-Dev/core-banking-platform/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)
![Java](https://img.shields.io/badge/Java-21-orange)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3-6DB33F)
![Spring Security](https://img.shields.io/badge/Spring%20Security-JWT-6DB33F)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-Flyway-4169E1)
![React](https://img.shields.io/badge/React-18-61DAFB)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED)

</div>

---

## ✨ Overview

VaultBank turns a fragile, insecure ATM simulation (Java Servlets + JSP + JDBC + MySQL)
into a secure, well-architected core banking platform. It models real banking concerns —
authentication, role-based authorization, money movement with strict integrity,
onboarding/approval workflows, auditing, and notifications — using industry-standard
patterns and tooling.

## 🔑 Key Features

- **Bank-grade security** — Spring Security 6 with **JWT access + refresh tokens**, BCrypt
  password hashing, and **login OTP** for staff.
- **6-role RBAC** — fine-grained, role-based access (admin, cashier, customer and more).
- **Safe money movement** — `BigDecimal` precision, `@Transactional` integrity, and
  **pessimistic + optimistic locking** to prevent double-spend.
- **Rich domain model** — 40+ JPA entities with **Flyway-versioned** PostgreSQL migrations
  and an **append-only transaction ledger**.
- **Workflows** — customer onboarding & approval, card and loan processing.
- **Observability** — full **audit trail** on sensitive actions (JPA auditing + `audit_logs`).
- **Notifications** — asynchronous **email** (SMTP/Gmail) via an outbox workflow.
- **Documented API** — OpenAPI / Swagger UI for every endpoint.
- **Containerized** — one-command **Docker Compose** stack + **GitHub Actions CI**.

## 🧱 Tech Stack

| Layer        | Technologies |
| ------------ | ------------ |
| **Backend**  | Java 21, Spring Boot 3.3, Spring Security 6 (JWT), Spring Data JPA / Hibernate, PostgreSQL, Flyway, MapStruct, Lombok, springdoc OpenAPI |
| **Frontend** | React 18, Vite, Redux Toolkit, React Router, React Hook Form, Material UI, Axios |
| **DevOps**   | Docker, Docker Compose, GitHub Actions CI, environment-based configuration |

## 🖼️ Screenshots

> Add screenshots of the running app here (e.g. the secure employee/staff console
> and the customer dashboard). Drop images in `.github/assets/` and reference them:
>
> `![Staff console](.github/assets/staff-console.png)`

## 🏗️ Architecture

```
core-banking-platform/
├── backend/                # Spring Boot 3 REST API (com.atm.*)
│   ├── controller/         # REST controllers (17)
│   ├── service/            # business logic (17)
│   ├── entity/             # JPA entities (40+)
│   ├── repository/         # Spring Data repositories (20)
│   ├── security/           # JWT, filters, RBAC, sessions
│   ├── dto/ · mapper/      # request/response DTOs + MapStruct mappers
│   └── resources/db/migration/   # Flyway V1..V5
├── frontend/               # React 18 + Vite SPA
├── docs/                   # analysis, ER design, API reference, implementation plan
├── .github/workflows/      # CI (backend tests, frontend build, docker build)
├── docker-compose.yml      # db + api + web
└── Makefile                # common dev commands (make help)
```

**Request flow:** React SPA → `JwtAuthenticationFilter` → role check (RBAC) → controller →
service (`@Transactional`) → repository → PostgreSQL, with audit logging and async email
on relevant actions.

## 🚀 Quick Start (Docker — recommended)

```bash
git clone https://github.com/Naveen-Bandi-Dev/core-banking-platform.git
cd core-banking-platform
cp .env.example .env          # set DB_PASSWORD and a 64+ byte JWT_SECRET
docker compose up --build
```

| Service  | URL |
| -------- | --- |
| Frontend | http://localhost:8081 |
| API      | http://localhost:8080/api/v1 |
| Swagger  | http://localhost:8080/swagger-ui.html |

### Run locally (without Docker)

**Backend**
```bash
cd backend
DB_URL=jdbc:postgresql://localhost:5432/atm DB_USERNAME=atm DB_PASSWORD=atm \
JWT_SECRET="<64+ byte secret>" mvn spring-boot:run
```
Flyway applies the schema and seed migrations automatically.

**Frontend**
```bash
cd frontend
npm install
npm run dev        # http://localhost:5173 (proxies /api to :8080)
```

## 🔌 Key API Endpoints

```
POST /api/v1/auth/register · POST /api/v1/auth/login · POST /api/v1/auth/refresh
GET  /api/v1/accounts/me   · POST /api/v1/accounts/deposit|withdraw|transfer
GET  /api/v1/transactions  · GET  /api/v1/transactions/mini-statement
GET  /api/v1/users/profile · GET  /api/v1/admin/users
```

See [`docs/05-API-REFERENCE.md`](docs/05-API-REFERENCE.md) for the full reference.

## 🛡️ Legacy → VaultBank: what was hardened

| Legacy problem | Resolution |
| -------------- | ---------- |
| Plain-text passwords | BCrypt hashing |
| Hardcoded DB credentials in source | Externalized environment config |
| Password echoed into hidden HTML fields | Stateless JWT; credentials never returned |
| No auth on deposit/withdraw/balance | JWT + role-based access control |
| `int` money + schema bugs | `BigDecimal` / `NUMERIC(19,2)`, single clean schema |
| Non-atomic withdraw (double-spend) | `@Transactional` + pessimistic + optimistic locking |
| No transaction history | Append-only ledger + paged history + mini statement |
| No validation / error handling | Bean Validation + global exception handler |
| No audit trail | `audit_logs` + JPA auditing |

## ✅ Tests

```bash
cd backend && mvn test
```

## 📄 License

Released under the [MIT License](LICENSE).

---

<div align="center">

Built by **Bandi Naveen** — Java &amp; Spring Boot Backend Developer
· [Portfolio](https://naveenbandiportfolio.netlify.app/)
· [LinkedIn](https://www.linkedin.com/in/naveen-bandi-852136237)
· [GitHub](https://github.com/Naveen-Bandi-Dev)

</div>
