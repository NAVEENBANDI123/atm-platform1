# ATM Platform — Enterprise Banking System
## Complete Software Project Documentation

> A production-grade rebuild of a legacy ATM/banking simulation into a secure,
> role-based core-banking platform using **Java 21 + Spring Boot 3.3** (REST API)
> and **React 18 + Vite** (SPA), backed by **PostgreSQL**, containerized with
> **Docker**, and delivered through **GitHub Actions CI**.

| | |
|---|---|
| **Repository** | https://github.com/NAVEENBANDI123/atm-platform1 |
| **Backend** | Java 21, Spring Boot 3.3.4, Spring Security 6, Spring Data JPA, PostgreSQL, Flyway |
| **Frontend** | React 18, Vite, Redux Toolkit, React Router, MUI, Axios |
| **Auth** | JWT (access + refresh), optional email OTP (2FA), single active session, idle timeout |
| **Delivery** | Docker, Docker Compose, GitHub Actions |
| **Document version** | 1.0 |

---

## Table of Contents

1. [Project Overview](#1-project-overview)
2. [Functional Requirements](#2-functional-requirements)
3. [Non-Functional Requirements](#3-non-functional-requirements)
4. [Technology Stack](#4-technology-stack)
5. [Advanced Concepts (Used / Recommended)](#5-advanced-concepts-used--recommended)
6. [Project Structure](#6-project-structure)
7. [Database Design](#7-database-design)
8. [API Documentation](#8-api-documentation)
9. [Spring Boot Request Flow](#9-spring-boot-request-flow)
10. [Authentication & Authorization](#10-authentication--authorization)
11. [Exception Handling](#11-exception-handling)
12. [Logging Strategy](#12-logging-strategy)
13. [Validation Strategy](#13-validation-strategy)
14. [Docker Documentation](#14-docker-documentation)
15. [CI/CD Documentation](#15-cicd-documentation)
16. [Testing Documentation](#16-testing-documentation)
17. [Security Documentation](#17-security-documentation)
18. [Performance Optimization](#18-performance-optimization)
19. [Deployment Guide](#19-deployment-guide)
20. [Monitoring & Observability](#20-monitoring--observability)
21. [Future Enhancements](#21-future-enhancements)
22. [Interview Questions](#22-interview-questions)
23. [Resume Description](#23-resume-description)
24. [Architecture Diagrams](#24-architecture-diagrams)
25. [Conclusion](#25-conclusion)

---

# 1. Project Overview

## 1.1 Project Name
**ATM Platform — Enterprise Banking System** (`atm-platform1`).

## 1.2 Problem Statement
The legacy application (`AtmSimulation`) was built on Java Servlets + JSP + JDBC + MySQL and carried a number of dangerous defects typical of older codebases:

- Passwords stored in plain text and echoed back into hidden HTML fields.
- Database credentials hard-coded in source.
- No authentication/authorization on money-moving operations (deposit/withdraw/balance).
- Money modeled as `int`, with a column mismatch bug between `amount` and `balance`.
- Non-atomic withdrawals allowing double-spend.
- No transaction ledger, validation, error handling, or audit trail.

These issues make the legacy system unsuitable for any real banking workload.

## 1.3 Business Requirement
Deliver a secure, auditable, multi-role banking back office and customer self-service portal that supports the day-to-day operations of a small bank: customer onboarding with approvals, account and balance management, fund transfers, cash-counter operations, card and loan workflows, fixed/recurring deposits, beneficiaries/nominees, support tickets, notifications, and an immutable audit log.

## 1.4 Objective
Re-engineer the legacy ATM app into a modern, layered, cloud-ready platform that is **secure by default**, **transactionally correct for money**, **observable**, and **easy to operate and extend**.

## 1.5 Scope

**In scope**
- Customer self-registration with staff approval workflow.
- JWT-based authentication with refresh tokens; optional email OTP (2FA); single active session; idle auto-logout.
- 6 employee roles + customer role (RBAC).
- Accounts, transfers, cashier deposit/withdraw, transaction history & statements.
- Card and loan application → review → approve/reject lifecycle.
- Fixed and recurring deposits.
- Beneficiaries, nominees, support tickets, in-app notifications, async email.
- Audit logging of security/business events.
- REST API documented with OpenAPI/Swagger.
- Containerized deployment (Docker Compose) and CI.

**Out of scope (current release)**
- Real payment-network/card-rail integration, real KYC providers, SMS gateway, and true microservices decomposition (documented as future work).

## 1.6 Features

| Area | Capabilities |
|------|--------------|
| Authentication | Login (customer/employee portals), JWT access + refresh, optional email OTP, single session, idle timeout, forgot/reset password |
| Customer | Register, dashboard, balance, transfers, mini-statement, CSV statement, profile, change password |
| Banking ops | Cashier deposit/withdraw, account lookup by number |
| Products | Card application/review/approve; loan application/review/approve; fixed & recurring deposits |
| Relationships | Beneficiaries (verified), nominees |
| Service | Support tickets (raise/resolve), in-app notifications, async transactional email |
| Admin | Customer onboarding approvals, employee management, audit log query |
| Cross-cutting | Global exception handling, bean validation, audit trail, OpenAPI docs |

## 1.7 Benefits
- **Security**: BCrypt hashing, stateless JWT, RBAC, 2FA, session controls.
- **Correctness**: `BigDecimal` money, `@Transactional` + pessimistic/optimistic locking — no double-spend.
- **Auditability**: append-only `audit_logs` for compliance.
- **Operability**: Docker Compose one-command stack, health checks, CI.
- **Extensibility**: clean layered architecture, DTO boundaries, profiles.

## 1.8 Target Users

| User | Role(s) | Uses |
|------|---------|------|
| Bank customer | `CUSTOMER` | Self-service portal: accounts, transfers, cards, loans, deposits, tickets |
| Super admin / admin | `SUPER_ADMIN`, `ADMIN` | Employee management, approvals, audit |
| Accountant | `ACCOUNTANT` | Customer onboarding approvals |
| Cashier | `CASHIER` | Cash-counter deposit/withdraw |
| Card officer | `CARD_OFFICER` | Card application review |
| Loan officer | `LOAN_OFFICER` | Loan application review |

## 1.9 Project Goals
1. Eliminate every class of defect present in the legacy system.
2. Provide a real RBAC core-banking workflow (onboarding, products, approvals).
3. Be production-deployable via containers with externalized configuration.
4. Be demonstrable end-to-end (seeded demo users, MailHog mailbox, Swagger).

---

# 2. Functional Requirements

Each functionality below lists **Description, Input, Output, Validation Rules, and Business Logic**. Endpoints are grouped by domain; full request/response tables are in [Section 8](#8-api-documentation).

## 2.1 Customer Registration
- **Description:** Self-service account opening request; lands in `PENDING_APPROVAL` until staff approves.
- **Input:** `username`, `email`, `mobile`, `password`, full name and KYC fields (Aadhaar/PAN/DOB/address).
- **Output:** Registration acknowledgement with a generated customer reference; no tokens issued.
- **Validation:** Unique username/email/mobile; password strength; required KYC fields (Bean Validation).
- **Business Logic:** Creates a `User` (type `CUSTOMER`, status `PENDING_APPROVAL`) + `CustomerProfile`; queues an "awaiting approval" email to admins.

## 2.2 Login (Customer / Employee) + OTP
- **Description:** Two portals (`/auth/customer`, `/auth/employee`). Step 1 verifies password; when OTP is enabled it emails a 6-digit code and returns a signed challenge; step 2 verifies the code and issues tokens.
- **Input:** Step 1 `{username, password}`; Step 2 `{otpToken, code}`.
- **Output:** Step 1 → `{otpRequired, otpToken, otpDestination, otpExpiresInSeconds}` or tokens directly (OTP off); Step 2 → `{accessToken, refreshToken, user}`.
- **Validation:** Credentials valid; account enabled/unlocked; correct portal (customer vs employee); customer must be `ACTIVE` (not pending/rejected/suspended); OTP not expired and within attempt limit.
- **Business Logic:** Failed attempts increment a counter and lock after threshold; on success a new **session id** is minted (single active session) and prior refresh tokens revoked.

## 2.3 Token Refresh & Logout
- **Description:** Exchange a valid refresh token for a new access token; logout revokes the refresh token and clears the session.
- **Input:** `{refreshToken}`.
- **Output:** New `accessToken` (refresh) / 200 OK (logout).
- **Validation:** Refresh token exists, not revoked, not expired; session not idle-expired.
- **Business Logic:** Refresh re-binds the access token to the current session id and updates last-activity; idle beyond the limit terminates the session.

## 2.4 Balance Inquiry
- **Description:** Customer views their account balance.
- **Input:** Authenticated request (`GET /accounts/me/balance`).
- **Output:** `{accountNumber, balance, currency}`.
- **Validation:** Caller has `CUSTOMER` role and an account.
- **Business Logic:** Loads the account and records a `VIEW_BALANCE` audit event (in an isolated transaction so auditing never breaks the read).

## 2.5 Fund Transfer
- **Description:** Move money between accounts (by beneficiary or account number).
- **Input:** `{beneficiaryId | targetAccountNumber, amount, description?}`.
- **Output:** Transaction response (reference, type, amount, balance-after).
- **Validation:** Positive amount; source ≠ target; both accounts `ACTIVE`; sufficient balance; daily transfer limit not exceeded; beneficiary must be verified.
- **Business Logic:** Locks both accounts in deterministic id order (deadlock-safe), debits/credits, writes two ledger rows (`TRANSFER_OUT`/`TRANSFER_IN`), sends email + notification to both parties, and audits the transfer with before/after balances.

## 2.6 Cashier Deposit / Withdraw
- **Description:** Staff cash-counter operations against a customer account.
- **Input:** `{accountNumber, amount, remarks?}`.
- **Output:** Transaction response.
- **Validation:** Role in `{SUPER_ADMIN, ADMIN, CASHIER}`; account active; withdraw requires sufficient balance.
- **Business Logic:** Atomic balance update + ledger entry + notification + audit.

## 2.7 Transaction History / Statements
- **Description:** Paginated transaction history, mini-statement, and CSV statement export.
- **Input:** `page`, `size` (history); none (mini); date range (statement).
- **Output:** Paged list / last-N list / `text/csv` download.
- **Validation:** `CUSTOMER` role; bounded page size.
- **Business Logic:** Reads the append-only ledger ordered by date.

## 2.8 Card Lifecycle
- **Description:** Customer applies for a card; card officer reviews; admin approves/rejects; an active `Card` is issued.
- **Input:** Apply `{cardType, ...}`; review/approve/reject `{remarks}`.
- **Output:** Application/card responses.
- **Validation:** Role-gated transitions; status machine `PENDING → REVIEWED → APPROVED/REJECTED`.
- **Business Logic:** Approval creates a masked `Card`; emails/notifications at each step.

## 2.9 Loan Lifecycle
- **Description:** Customer applies; loan officer reviews; admin approves; a `LoanAccount` with an amortization `loan_schedule` is created.
- **Input:** Apply `{loanType, amount, tenure, ...}`; review/approve/reject.
- **Output:** Loan application/account + schedule responses.
- **Validation:** Role-gated; positive amount/tenure; configured interest rates per loan type.
- **Business Logic:** On approval, generates the repayment schedule and the loan account.

## 2.10 Fixed & Recurring Deposits
- **Description:** Open FD/RD products.
- **Input:** `{principal, tenure, ...}`.
- **Output:** Deposit product response.
- **Validation:** `CUSTOMER` role; positive principal/tenure.
- **Business Logic:** Applies configured FD/RD interest rates; emails confirmation.

## 2.11 Beneficiaries & Nominees
- **Description:** Manage payees (beneficiaries) and nominees.
- **Input:** Create `{name, accountNumber, ...}`.
- **Output:** Beneficiary/nominee responses.
- **Validation:** Ownership scoping; uniqueness per owner; beneficiary verification before transfer.
- **Business Logic:** Beneficiaries gate transfers (only verified ones are payable).

## 2.12 Support Tickets & Notifications
- **Description:** Customers raise tickets; staff resolve them; users receive in-app notifications.
- **Input:** Create `{subject, message}`; resolve `{resolution}`.
- **Output:** Ticket responses; notification list + unread count.
- **Validation:** Customer raises; staff resolves (role-gated).
- **Business Logic:** Status transitions + notification fan-out.

## 2.13 Admin: Onboarding, Employees, Audit
- **Description:** Approve/reject pending customers; CRUD/enable/disable employees; query the audit log.
- **Input:** Approve/reject; employee create/update; audit filters.
- **Output:** Customer/employee/audit responses (paged).
- **Validation:** `SUPER_ADMIN`/`ADMIN` (employees, audit); `+ACCOUNTANT` for onboarding.
- **Business Logic:** Approval activates the customer and opens their account; all sensitive actions are audited.

---

# 3. Non-Functional Requirements

| NFR | Approach in this project |
|-----|--------------------------|
| **Security** | BCrypt password hashing; stateless JWT (HS512); RBAC via `@PreAuthorize`; optional email OTP (2FA); single active session + idle timeout; CORS allow-list; input validation; CSRF disabled safely (stateless API); audit logging |
| **Performance** | HikariCP connection pool; pagination; lazy associations; indexed lookups; `open-in-view: false`; async email via outbox |
| **Scalability** | Stateless API horizontally scalable behind a load balancer; externalized config; DB as the single source of truth; session/idle state in DB (movable to Redis) |
| **Availability** | Container health checks (`/actuator/health`), restart policies; readiness/liveness probes; dependency ordering in Compose |
| **Reliability** | ACID transactions for money; deterministic lock ordering; optimistic `@Version` on accounts; Flyway migrations; idempotent additive migrations |
| **Maintainability** | Strict layering (controller/service/repository/entity/dto/mapper); DTO boundaries; MapStruct mappers; Lombok; consistent `ApiResponse` envelope |
| **Portability** | 12-factor config via env vars; Docker images; runs on any Docker host or locally with JDK 21 + Node 22 + PostgreSQL |
| **Logging** | SLF4J + Logback (`logback-spring.xml`), structured levels, request context |
| **Monitoring** | Spring Boot Actuator (health/info); Prometheus metrics recommended/available via Micrometer |

---

# 4. Technology Stack

## 4.1 Layered Stack Table

| Layer | Technology | Purpose |
|-------|-----------|---------|
| Language | Java 21 (LTS) | Backend implementation language |
| Framework | Spring Boot 3.3.4 | Application framework / auto-config / embedded Tomcat |
| Web | Spring Web (MVC) | REST controllers |
| Security | Spring Security 6 + jjwt 0.12.6 | Authentication, RBAC, JWT |
| Persistence | Spring Data JPA + Hibernate 6 | ORM / repositories |
| Database | PostgreSQL 16 | Relational datastore |
| Migrations | Flyway 10 | Versioned schema management |
| Mapping | MapStruct 1.6 | Entity ↔ DTO mapping |
| Boilerplate | Lombok 1.18 | Getters/builders/constructors |
| Validation | Jakarta Bean Validation (Hibernate Validator) | Request validation |
| Email | Spring Mail + Thymeleaf | Templated transactional email |
| API Docs | springdoc-openapi 2.6 (Swagger UI) | Interactive API documentation |
| Build | Maven 3.9 | Backend build/dependency management |
| Frontend | React 18 + Vite | Single-page application |
| FE State/UI | Redux Toolkit, React Router, MUI, Axios, React Hook Form | State, routing, UI, HTTP, forms |
| Web server (FE) | nginx | Serves SPA, reverse-proxies `/api` |
| Containerization | Docker + Docker Compose | Packaging & local orchestration |
| CI | GitHub Actions | Build/test/lint/image build |
| Dev mail | MailHog | Catches outbound email in dev |

## 4.2 Java Topics Used

| Topic | Where / How |
|-------|-------------|
| OOP, classes, objects | Entire domain model (entities, services) |
| Encapsulation | Private fields + accessors (Lombok), package boundaries |
| Inheritance | `BaseEntity` (auditing fields) extended by entities; exception hierarchy (`ApiException`) |
| Polymorphism | Service interface + `*Impl`; Spring `UserDetails`, `OncePerRequestFilter` |
| Abstraction | Service/Repository interfaces hide implementation |
| Interfaces | `AccountService`, `AuthService`, Spring Data repositories |
| Collections | `List`, `Map`, `Set` (roles, DTOs) |
| Streams API | Mapping roles to authorities, filtering, joining |
| Optional | `findByUsername(...).orElseThrow(...)` throughout |
| Exception handling | Custom exceptions + `@RestControllerAdvice` |
| Multithreading | `@Async` email dispatch, `@Scheduled` outbox flush, thread pool config |
| Generics | `ApiResponse<T>`, `PageResponse<T>`, repositories |
| Functional interfaces | `Supplier`/`Function` via lambdas in `orElseThrow`, stream ops |
| Lambda expressions | Stream pipelines, `ifPresent`, comparators |
| Records | DTOs (e.g., `LoginRequest`, `VerifyOtpRequest`, `LoginInitResponse`) |
| Enums | `RoleName`, `AccountStatus`, `TransactionType`, `UserType`, etc. |

## 4.3 Spring Boot Topics Used

| Topic | Where / How |
|-------|-------------|
| Spring Boot architecture | Auto-config, embedded Tomcat, starter dependencies |
| Dependency Injection / IoC | Constructor injection (`@RequiredArgsConstructor`) everywhere |
| Bean lifecycle | `@Component`/`@Service`/`@Configuration`; `CommandLineRunner` (demo seed) |
| REST API | `@RestController` + `@RequestMapping` controllers |
| Service layer | `service` + `service/impl` |
| Repository layer | Spring Data JPA interfaces |
| Entity layer | JPA `@Entity` classes |
| DTO | `dto/request`, `dto/response` records |
| Validation | `@Valid` + Jakarta constraints |
| Global exception handling | `GlobalExceptionHandler` (`@RestControllerAdvice`) |
| Spring Data JPA / Hibernate | Repositories, derived queries, `@Query`, locking |
| Transactions | `@Transactional`, `REQUIRES_NEW` for audit isolation |
| Pagination & sorting | `Pageable`, `PageResponse<T>` |
| Profiles | `application.yml` + `application-docker.yml` |
| Configuration properties | `@ConfigurationProperties` (`AppProperties`) |
| Spring Security | Filter chain, `@PreAuthorize`, method security |
| JWT authentication | `JwtTokenProvider`, `JwtAuthenticationFilter` |
| Swagger/OpenAPI | springdoc + `OpenApiConfig` |
| Scheduling | `@Scheduled` outbox flush; `@EnableScheduling` |
| Event-driven (async) | `@Async` email, outbox pattern |
| Caching | Not enabled (recommended via Spring Cache + Redis) |

---

# 5. Advanced Concepts (Used / Recommended)

| Concept | Status | Notes |
|--------|--------|-------|
| JWT | **Used** | Access (short-lived) + refresh tokens, HS512 |
| Refresh tokens | **Used** | Stored in `refresh_tokens`, revocable |
| OAuth2 | Recommended | Could add social/enterprise SSO via Spring Authorization Server |
| OTP / 2FA | **Used** | Email OTP at login (config-gated) |
| Single active session / idle timeout | **Used** | DB-backed session id + last-activity |
| Redis | Recommended | Cache + move session/idle state off the DB |
| Kafka / RabbitMQ | Recommended | Replace in-DB email outbox / emit domain events |
| API Gateway | Recommended | Spring Cloud Gateway when splitting services |
| Service discovery | Recommended | Eureka/Consul for microservices |
| Microservices | Recommended | Currently a well-layered modular monolith |
| Circuit breaker / Resilience4j | Recommended | For outbound integrations (SMTP, card rails) |
| Docker | **Used** | Multi-stage images, Compose stack |
| Kubernetes | Recommended | Probes already exist; add manifests/Helm |
| Jenkins | Recommended (alt) | GitHub Actions is the current CI |
| GitHub Actions | **Used** | Backend test, frontend build, Docker build |
| SonarQube | Recommended | Static analysis / quality gate |
| Prometheus / Grafana | Available/Recommended | Actuator + Micrometer metrics |
| ELK Stack | Recommended | Centralized logs |
| Distributed tracing | Recommended | Micrometer Tracing + OpenTelemetry |
| Cloud deployment | Recommended | Any Docker/K8s cloud (AWS ECS/EKS, Azure, GCP) |

---

# 6. Project Structure

```text
atm-platform1/
├── backend/                         # Spring Boot REST API
│   ├── src/main/java/com/atm/
│   │   ├── AtmApplication.java       # Spring Boot entry point
│   │   ├── audit/                    # Audit aspect + isolated audit writer
│   │   ├── common/                   # ApiResponse, PageResponse, Constants
│   │   ├── config/                   # AppProperties, Async, OpenAPI, JPA auditing, seed
│   │   ├── controller/               # REST endpoints (17 controllers)
│   │   ├── dto/request|response/     # Request/response records
│   │   ├── entity/                   # JPA entities + enums (~24 tables)
│   │   ├── exception/                # Custom exceptions + GlobalExceptionHandler
│   │   ├── mapper/                   # MapStruct entity↔DTO mappers
│   │   ├── repository/               # Spring Data JPA repositories
│   │   ├── security/                 # JWT, filter, SecurityConfig, SessionService
│   │   └── service/ + service/impl/  # Business logic
│   └── src/main/resources/
│       ├── application.yml            # Base config
│       ├── application-docker.yml     # Docker profile overrides
│       ├── db/migration/V1..V5*.sql   # Flyway migrations
│       ├── email-templates/*.html     # Thymeleaf email templates
│       └── logback-spring.xml         # Logging config
├── frontend/                         # React 18 + Vite SPA (nginx in prod)
├── docs/                             # Design docs + this document
├── docker-compose.yml                # db + mail + backend + frontend
├── .github/workflows/ci.yml          # CI pipeline
├── Makefile                          # Common dev commands
└── README.md
```

## 6.1 Package Responsibilities

| Package | Responsibility |
|---------|----------------|
| `controller` | HTTP boundary: parse/validate requests, delegate to services, return `ApiResponse<T>`. No business logic. |
| `service` / `service.impl` | Business logic, transactions, orchestration of repositories, email, audit. |
| `repository` | Data access via Spring Data JPA (derived queries, `@Query`, locking). |
| `entity` | JPA-mapped domain model + enums. |
| `dto.request` / `dto.response` | Immutable API contracts (records); decouple API from entities. |
| `mapper` | MapStruct converters between entities and DTOs. |
| `security` | Authentication/authorization: JWT provider, filter, config, session enforcement. |
| `audit` | Cross-cutting audit logging (aspect + isolated writer). |
| `exception` | Custom exceptions + global handler producing consistent error bodies. |
| `config` | Typed configuration, async/scheduling, OpenAPI, JPA auditing, demo seeding. |
| `common` | Shared envelopes (`ApiResponse`, `PageResponse`) and constants. |

---

# 7. Database Design

PostgreSQL with Flyway-managed schema (`V1`–`V5`). ~24 tables. Money is `NUMERIC(19,2)`; timestamps in UTC; surrogate `BIGSERIAL` PKs; `@Version` optimistic locking on `accounts`.

## 7.1 Core Tables (selected)

| Table | Key columns | Notes |
|-------|-------------|-------|
| `users` | id (PK), username/email/mobile (unique), password_hash, user_type, status, branch_id (FK), failed_attempts, otp_*, session_id, session_last_active_at | Customers + employees |
| `roles` | id (PK), name (unique) | `ROLE_*` |
| `user_roles` | user_id (FK), role_id (FK), PK(user_id,role_id) | M:N join |
| `accounts` | id (PK), account_number (unique), user_id (FK), balance (≥0), currency, status, account_type, daily_transfer_limit, version | 1:1 with user |
| `transactions` | id (PK), reference (unique), account_id (FK), counterparty_account_id (FK), type, amount, balance_after, created_at | Append-only ledger |
| `refresh_tokens` | id (PK), token (unique), user_id (FK), expiry_date, revoked | JWT refresh |
| `audit_logs` | id (PK), username, user_role, action, entity_type, entity_id, details, old_value, new_value, ip_address, created_at | Append-only audit |
| `customer_profiles` / `employee_profiles` | id (PK), user_id (FK, unique), KYC / HR fields | 1:1 with user |
| `branches` | id (PK), code, name | Org units |
| `card_applications` / `cards` | id (PK), account/user (FK), status/type | Card workflow |
| `loan_applications` / `loan_accounts` / `loan_schedule` | id (PK), FK chain, amounts/rates/due dates | Loan workflow |
| `beneficiaries` / `nominees` | id (PK), owner/user (FK) | Payees/nominees |
| `deposits` | id (PK), account (FK), type (FD/RD), principal, rate | Term deposits |
| `notifications` / `complaints` / `service_requests` / `scheduled_transfers` / `login_history` / `email_outbox` | id (PK) + FKs | Supporting features |

## 7.2 ER Diagram (core)

```mermaid
erDiagram
    USERS ||--o{ USER_ROLES : has
    ROLES ||--o{ USER_ROLES : assigned
    USERS ||--|| CUSTOMER_PROFILES : "1:1"
    USERS ||--|| EMPLOYEE_PROFILES : "1:1"
    USERS ||--o| ACCOUNTS : owns
    USERS ||--o{ REFRESH_TOKENS : issues
    BRANCHES ||--o{ USERS : employs
    ACCOUNTS ||--o{ TRANSACTIONS : records
    ACCOUNTS ||--o{ BENEFICIARIES : "payees"
    ACCOUNTS ||--o{ NOMINEES : "nominees"
    ACCOUNTS ||--o{ CARD_APPLICATIONS : requests
    CARD_APPLICATIONS ||--o| CARDS : issues
    ACCOUNTS ||--o{ LOAN_APPLICATIONS : requests
    LOAN_APPLICATIONS ||--o| LOAN_ACCOUNTS : opens
    LOAN_ACCOUNTS ||--o{ LOAN_SCHEDULE : amortizes
    ACCOUNTS ||--o{ DEPOSITS : holds
    USERS ||--o{ NOTIFICATIONS : receives
    USERS ||--o{ COMPLAINTS : raises

    USERS {
      bigint id PK
      varchar username UK
      varchar email UK
      varchar password_hash
      varchar user_type
      varchar status
      varchar session_id
    }
    ACCOUNTS {
      bigint id PK
      varchar account_number UK
      bigint user_id FK
      numeric balance
      varchar status
      bigint version
    }
    TRANSACTIONS {
      bigint id PK
      varchar reference UK
      bigint account_id FK
      varchar type
      numeric amount
      numeric balance_after
    }
```

## 7.3 Constraints & Indexes
- **PKs:** `BIGSERIAL` on every table.
- **Unique:** `users(username/email/mobile)`, `accounts(account_number)`, `transactions(reference)`, `refresh_tokens(token)`, `roles(name)`.
- **FKs:** `accounts.user_id→users`, `transactions.account_id→accounts`, `user_roles→users/roles`, loan/card/deposit chains, `users.branch_id→branches`.
- **Checks:** `accounts.balance >= 0`.
- **Indexes:** `accounts(user_id)`, `transactions(account_id)`, `transactions(created_at)`, `refresh_tokens(user_id)`, `audit_logs(username)`, `audit_logs(created_at)`, `users(session_id)`.

---

# 8. API Documentation

**Base URL:** `/api/v1` · **Auth:** `Authorization: Bearer <accessToken>` (except auth endpoints) · **Envelope:** all responses use `ApiResponse<T>` `{ success, message, data, timestamp }`.

## 8.1 Endpoint Catalogue

| Domain | Method | Path | Access |
|--------|--------|------|--------|
| Customer auth | POST | `/auth/customer/register` | public |
| | POST | `/auth/customer/login` | public |
| | POST | `/auth/customer/verify-otp` | public |
| | POST | `/auth/customer/forgot-password` | public |
| | POST | `/auth/customer/reset-password` | public |
| | POST | `/auth/customer/refresh` | public |
| | POST | `/auth/customer/logout` | public |
| Employee auth | POST | `/auth/employee/login` · `/verify-otp` · `/forgot-password` · `/reset-password` · `/refresh` · `/logout` | public |
| Account | GET | `/accounts/me` | CUSTOMER |
| | GET | `/accounts/me/dashboard` | CUSTOMER |
| | GET | `/accounts/me/balance` | CUSTOMER |
| | POST | `/accounts/transfer` | CUSTOMER |
| Transactions | GET | `/transactions?page=&size=` | CUSTOMER |
| | GET | `/transactions/mini-statement` | CUSTOMER |
| | GET | `/transactions/statement` (CSV) | CUSTOMER |
| Beneficiaries | POST/GET/DELETE | `/beneficiaries` · `/{id}` | CUSTOMER |
| Nominees | POST/GET/DELETE | `/nominees` · `/{id}` | CUSTOMER |
| Cards | POST | `/cards/applications` | CUSTOMER |
| | GET | `/cards/applications/me` · `/cards/me` | CUSTOMER |
| | GET | `/cards/applications/pending` | CARD_OFFICER/ADMIN |
| | POST | `/cards/applications/{id}/review|approve|reject` | CARD_OFFICER/ADMIN |
| Loans | POST | `/loans/applications` | CUSTOMER |
| | GET | `/loans/applications/me` · `/loans/me` · `/loans/applications/pending` | CUSTOMER / LOAN_OFFICER |
| | POST | `/loans/applications/{id}/review|approve|reject` | LOAN_OFFICER/ADMIN |
| Deposits | POST | `/deposits/fd` · `/deposits/rd` · GET `/deposits/me` | CUSTOMER |
| Cashier | GET | `/cashier/accounts/{accountNumber}` | CASHIER/ADMIN |
| | POST | `/cashier/deposit` · `/cashier/withdraw` | CASHIER/ADMIN |
| Profile | GET | `/customer/profile` · POST `/customer/profile/change-password` | CUSTOMER |
| Tickets | POST/GET | `/tickets` · `/tickets/me` · POST `/tickets/{id}/resolve` | CUSTOMER / staff |
| Notifications | GET | `/notifications` · `/notifications/unread-count` · POST `/mark-all-read` | authenticated |
| Admin onboarding | GET/POST | `/admin/customers` · `/{id}` · `/{id}/approve|reject` | ADMIN/ACCOUNTANT |
| Admin employees | GET/POST/PATCH | `/admin/employees` · `/{id}` · `/{id}/disable|enable` | SUPER_ADMIN/ADMIN |
| Audit | GET | `/admin/audit` | SUPER_ADMIN/ADMIN |

## 8.2 Example — Login + OTP

**Step 1 Request** `POST /api/v1/auth/customer/login`
```json
{ "username": "jdoe", "password": "password" }
```
**Step 1 Response** `200`
```json
{
  "success": true,
  "message": "A verification code has been sent to j***@atm.local",
  "data": { "otpRequired": true, "otpToken": "eyJ...", "otpDestination": "j***@atm.local", "otpExpiresInSeconds": 300 },
  "timestamp": "2026-06-16T10:00:00Z"
}
```
**Step 2 Request** `POST /api/v1/auth/customer/verify-otp`
```json
{ "otpToken": "eyJ...", "code": "428913" }
```
**Step 2 Response** `200`
```json
{
  "success": true,
  "message": "Login successful",
  "data": {
    "accessToken": "eyJhbGciOiJIUzUxMiJ9...",
    "refreshToken": "f1a2...",
    "tokenType": "Bearer",
    "expiresInMs": 900000,
    "user": { "username": "jdoe", "fullName": "John Doe", "userType": "CUSTOMER", "roles": ["ROLE_CUSTOMER"] }
  }
}
```

## 8.3 Example — Transfer

**Request** `POST /api/v1/accounts/transfer`
```json
{ "targetAccountNumber": "1000000000", "amount": 250.00, "description": "Rent" }
```
**Response** `200`
```json
{ "success": true, "message": "Transfer successful",
  "data": { "reference": "TXN-9F2C...", "type": "TRANSFER_OUT", "amount": 250.00, "balanceAfter": 4750.00 } }
```

## 8.4 Status Codes

| Code | Meaning |
|------|---------|
| 200 | Success |
| 201 | Created (registration) |
| 400 | Validation / business rule violation (e.g., insufficient balance, bad OTP) |
| 401 | Missing/invalid/expired token, terminated/idle session |
| 403 | Authenticated but lacking the required role |
| 404 | Resource not found |
| 409 | Duplicate resource (unique constraint) |
| 500 | Unexpected server error |

---

# 9. Spring Boot Request Flow

```mermaid
flowchart LR
    A[Client / React SPA] -->|HTTPS JSON + Bearer| B[nginx /api proxy]
    B --> C[JwtAuthenticationFilter]
    C -->|valid token + session| D[DispatcherServlet]
    D --> E[Controller]
    E --> F[Service @Transactional]
    F --> G[Repository - Spring Data JPA]
    G --> H[(PostgreSQL)]
    F --> I[Mapper - MapStruct]
    F --> J[AuditService / EmailService]
    E -->|ApiResponse&lt;T&gt;| A
```

**Step-by-step**
1. **Client** sends a JSON request with `Authorization: Bearer <jwt>`.
2. **nginx** serves the SPA and proxies `/api/*` to the backend (same-origin → no CORS).
3. **JwtAuthenticationFilter** validates the token signature/expiry, enforces single-session + idle timeout (`SessionService`), and populates the `SecurityContext`.
4. **DispatcherServlet** routes to the matching **Controller** method; `@PreAuthorize` enforces the role.
5. **Controller** validates the body (`@Valid`) and delegates to the **Service**.
6. **Service** runs business logic inside `@Transactional`, calling **Repositories**, **Mappers**, and cross-cutting **Audit/Email**.
7. **Repository/Hibernate** executes SQL against **PostgreSQL**.
8. The result is mapped to a DTO and returned as a uniform `ApiResponse<T>`.

---

# 10. Authentication & Authorization

## 10.1 Mechanisms
- **Password encryption:** BCrypt (`PasswordEncoder`), with failed-attempt lockout.
- **JWT:** stateless access token (HS512, issuer-bound, carries roles + session id `sid`); opaque refresh token stored in DB.
- **OTP (2FA):** optional email code at login (BCrypt-hashed, expiring, attempt-limited).
- **RBAC:** path rules in `SecurityConfig` + `@PreAuthorize` per handler.
- **Session controls:** single active session (sid match) + idle timeout (last-activity), enforced in the filter and on refresh.

## 10.2 Login + OTP Sequence

```mermaid
sequenceDiagram
    participant U as User
    participant FE as React SPA
    participant API as Auth API
    participant DB as PostgreSQL
    participant Mail as Email/MailHog

    U->>FE: username + password
    FE->>API: POST /login
    API->>DB: verify credentials, check status
    API->>DB: store OTP hash + expiry, new session pending
    API->>Mail: send 6-digit code
    API-->>FE: otpRequired + otpToken (challenge)
    U->>FE: enters code
    FE->>API: POST /verify-otp {otpToken, code}
    API->>DB: validate code, mint session id, revoke old refresh tokens
    API-->>FE: accessToken + refreshToken + user
    FE->>FE: store tokens, redirect to dashboard
```

## 10.3 Authorized Request + Session Enforcement

```mermaid
sequenceDiagram
    participant FE as SPA
    participant F as JwtAuthenticationFilter
    participant S as SessionService
    participant C as Controller

    FE->>F: GET /accounts/me/balance (Bearer)
    F->>F: validate signature/expiry
    F->>S: validateAndTouch(username, sid)
    alt sid mismatch or idle exceeded
      S-->>F: false
      F-->>FE: 401 (session terminated)
    else valid
      S->>S: update last-activity (throttled)
      S-->>F: true
      F->>C: authenticated request
      C-->>FE: 200 + data
    end
```

## 10.4 Role → Capability Matrix (summary)

| Capability | CUSTOMER | CASHIER | CARD_OFFICER | LOAN_OFFICER | ACCOUNTANT | ADMIN/SUPER_ADMIN |
|-----------|:--:|:--:|:--:|:--:|:--:|:--:|
| Own accounts/transfers | ✔ | | | | | |
| Cashier deposit/withdraw | | ✔ | | | | ✔ |
| Review cards | | | ✔ | | | ✔ |
| Review loans | | | | ✔ | | ✔ |
| Approve onboarding | | | | | ✔ | ✔ |
| Manage employees / audit | | | | | | ✔ |



---

# 11. Exception Handling

## 11.1 Custom Exceptions

| Exception | HTTP | Used for |
|-----------|------|----------|
| `ApiException` (base) | varies | Carries a status + message |
| `BadRequestException` | 400 | Validation / business rule violations |
| `ResourceNotFoundException` | 404 | Missing entities |
| `DuplicateResourceException` | 409 | Unique-constraint conflicts |
| `InsufficientBalanceException` | 400/422 | Debit exceeds balance |

## 11.2 Global Exception Handler
A single `@RestControllerAdvice` (`GlobalExceptionHandler`) maps exceptions to a consistent body, so controllers never build error responses themselves:

```java
@ExceptionHandler(MethodArgumentNotValidException.class)
public ResponseEntity<ApiResponse<Object>> handleValidation(MethodArgumentNotValidException ex) {
    Map<String, String> fields = new HashMap<>();
    ex.getBindingResult().getFieldErrors()
      .forEach(f -> fields.put(f.getField(), f.getDefaultMessage()));
    return ResponseEntity.badRequest()
        .body(ApiResponse.error("Validation failed", fields));
}

@ExceptionHandler(Exception.class)
public ResponseEntity<ApiResponse<Object>> handleGeneric(Exception ex) {
    return ResponseEntity.status(500)
        .body(ApiResponse.error("An unexpected error occurred"));
}
```

## 11.3 Error Response Structure
```json
{
  "success": false,
  "message": "Insufficient balance for this transfer",
  "data": null,
  "timestamp": "2026-06-16T10:05:00Z"
}
```
Validation errors include a field→message map in `data`. Stack traces are never leaked (`server.error.include-stacktrace: never`).

---

# 12. Logging Strategy

| Aspect | Choice |
|--------|--------|
| Facade | SLF4J (`@Slf4j` via Lombok) |
| Implementation | Logback (`logback-spring.xml`) |
| Levels | `root: INFO`, `com.atm: INFO`, `org.springframework.security: WARN` |
| What is logged | Startup/config, audit summaries, email dispatch, warnings on recoverable failures (e.g., audit write) |
| Sensitive data | Passwords/codes are never logged; emails masked in audit |

**Log levels:** `ERROR` (failures needing attention) ▸ `WARN` (recoverable) ▸ `INFO` (lifecycle/business milestones) ▸ `DEBUG`/`TRACE` (diagnostics, off in prod).

**Log rotation:** Logback rolling policy (size/time-based) for file appenders; in containers, logs go to stdout and are rotated by the Docker `json-file` driver (`max-size`/`max-file`) or shipped to a centralized stack (ELK — future).

---

# 13. Validation Strategy

- **Bean Validation (Jakarta):** DTOs annotated with `@NotBlank`, `@Email`, `@Positive`, `@Size`, `@Pattern`, etc.; controllers use `@Valid` so invalid bodies are rejected before the service runs.
- **Layered checks:** Bean Validation handles shape/format; the **service layer** enforces business invariants (sufficient balance, daily limit, status transitions, OTP attempts) and throws domain exceptions.
- **Custom validation:** purpose-built checks (e.g., source ≠ target account, beneficiary verified) live in services; custom annotations/validators can be added for cross-field rules.

```java
public record VerifyOtpRequest(
    @NotBlank(message = "Challenge token is required") String otpToken,
    @NotBlank(message = "Verification code is required") String code) {}
```

---

# 14. Docker Documentation

## 14.1 What Docker Is
Docker packages an application and all its dependencies into a portable **image** that runs identically in any environment as a **container**, isolating it from the host.

## 14.2 Why It Is Used / Benefits
- **Consistency:** "works on my machine" disappears — same image dev→prod.
- **Isolation:** each service runs in its own container/network.
- **One-command stack:** Compose brings up DB + mail + API + web together.
- **Scalability/portability:** images run on any Docker/Kubernetes host.

## 14.3 Backend Dockerfile (multi-stage)
```dockerfile
# Build stage
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q clean package -DskipTests

# Runtime stage
FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
RUN groupadd -r atm && useradd -r -g atm atm
COPY --from=build /app/target/*.jar app.jar
USER atm
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
```

## 14.4 Frontend Dockerfile (build + nginx)
```dockerfile
FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json* ./
RUN npm ci
COPY . .
RUN npm run build

FROM nginx:1.27-alpine
COPY --from=build /app/dist /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf
EXPOSE 80
```

## 14.5 Docker Compose (services)
```yaml
services:
  db:        # PostgreSQL 16 + healthcheck + volume
  mail:      # MailHog (SMTP 1025, UI 8025) for dev email
  backend:   # Spring Boot API on 8080, depends_on db healthy
  frontend:  # nginx serving SPA on 8081 -> proxies /api to backend
volumes:
  atm-db-data:
```

## 14.6 Commands Explained

| Command | What it does |
|---------|--------------|
| `docker build -t atm-backend ./backend` | Builds an image from the Dockerfile in `./backend` and tags it `atm-backend`. |
| `docker run -p 8080:8080 atm-backend` | Runs the image, mapping container port 8080 to host 8080. |
| `docker compose up --build` | Builds (if needed) and starts the whole stack (db+mail+backend+frontend). |
| `docker compose up -d` | Same, detached (background). |
| `docker compose ps` | Lists running services and health. |
| `docker compose logs -f backend` | Tails backend logs. |
| `docker compose down` | Stops and removes containers (keeps the DB volume). |
| `docker compose down -v` | Also deletes the DB volume (fresh start). |

## 14.7 Container Architecture
```mermaid
flowchart TD
    subgraph Host
      subgraph net[atm docker network]
        FE[frontend nginx :8081]
        BE[backend Spring Boot :8080]
        DB[(postgres :5432)]
        ML[mailhog :8025]
      end
    end
    Browser((Browser)) -->|8081| FE
    FE -->|/api -> 8080| BE
    BE -->|JDBC| DB
    BE -->|SMTP 1025| ML
```

---

# 15. CI/CD Documentation

## 15.1 GitHub Actions (current)
`.github/workflows/ci.yml` runs on push/PR to `main`:

```mermaid
flowchart LR
    P[Push / PR] --> B[Backend job: setup JDK21 + mvn -B verify]
    P --> F[Frontend job: setup Node22 + npm install + lint + build]
    B --> D[Docker job: docker compose build]
    F --> D
```

| Job | Steps |
|-----|-------|
| Backend | Checkout → JDK 21 (Maven cache) → `mvn -B verify` |
| Frontend | Checkout → Node 22 → `npm install` → `npm run lint` → `npm run build` |
| Docker | Needs backend+frontend → `docker compose build` |

## 15.2 Build / Test / Deploy Process
- **Build:** Maven packages the backend jar (multi-stage Docker for the runtime image); Vite builds the SPA bundle served by nginx.
- **Test:** `mvn verify` runs unit tests (JUnit 5); frontend lint + build act as a smoke gate.
- **Deploy:** images can be published to a registry (e.g., GHCR) and deployed via Compose/Kubernetes (a CD pipeline + production compose is documented as the next step).

## 15.3 Jenkins Pipeline (alternative)
```groovy
pipeline {
  agent any
  stages {
    stage('Backend')  { steps { dir('backend')  { sh 'mvn -B verify' } } }
    stage('Frontend') { steps { dir('frontend') { sh 'npm ci && npm run build' } } }
    stage('Images')   { steps { sh 'docker compose build' } }
    stage('Publish')  { steps { sh 'docker compose push' } }   // to a registry
  }
}
```

---

# 16. Testing Documentation

| Type | Tooling | Focus |
|------|---------|-------|
| Unit | JUnit 5 + AssertJ | Pure logic (e.g., `JwtTokenProviderTest`) |
| Mocking | Mockito | Isolate services from repositories/email |
| Web slice | Spring MockMvc | Controller request/response, validation, security |
| Integration | `@SpringBootTest` + H2 | Wiring, repositories, transactions |

**Existing test:** `JwtTokenProviderTest` validates token generation, subject extraction, and tamper rejection.

**Sample unit test (Mockito):**
```java
@ExtendWith(MockitoExtension.class)
class AccountServiceImplTest {
  @Mock AccountRepository accountRepository;
  @Mock UserRepository userRepository;
  @InjectMocks AccountServiceImpl service;

  @Test
  void balance_isReturned_forCustomer() {
    var user = User.builder().id(1L).username("jdoe").build();
    var acct = Account.builder().accountNumber("100").balance(new BigDecimal("5000.00")).currency("USD").build();
    when(userRepository.findByUsername("jdoe")).thenReturn(Optional.of(user));
    when(accountRepository.findByUserId(1L)).thenReturn(Optional.of(acct));

    var res = service.getMyBalance("jdoe");

    assertThat(res.balance()).isEqualByComparingTo("5000.00");
  }
}
```

**Sample MockMvc test:**
```java
@WebMvcTest(CustomerAuthController.class)
class CustomerAuthControllerTest {
  @Autowired MockMvc mvc;
  @MockBean AuthService authService;

  @Test
  void login_returns200() throws Exception {
    mvc.perform(post("/api/v1/auth/customer/login")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"username\":\"jdoe\",\"password\":\"password\"}"))
       .andExpect(status().isOk());
  }
}
```

---

# 17. Security Documentation

| Threat / Concern | Mitigation in this project |
|------------------|----------------------------|
| **SQL Injection** | JPA/Hibernate parameterized queries; no string-concatenated SQL |
| **XSS** | React escapes by default; nginx security headers (`X-Content-Type-Options`, `X-Frame-Options`); JSON API (no server-rendered HTML) |
| **CSRF** | Disabled deliberately for a **stateless** token API (no cookies/sessions); tokens sent via `Authorization` header |
| **Authentication** | BCrypt + JWT + optional OTP (2FA); failed-attempt lockout |
| **Authorization** | RBAC via `SecurityConfig` path rules + `@PreAuthorize`; portal separation (customer vs employee) |
| **Password storage** | BCrypt one-way hashing; never returned or logged |
| **JWT security** | HS512 signing, issuer check, short access TTL, refresh revocation, `sid` binding for single-session, idle timeout |
| **Secrets** | Externalized via env vars; `.env*` git-ignored |
| **Transport** | TLS terminated at the proxy/load balancer in production |
| **Audit** | Append-only `audit_logs` capture who/what/when + before/after values |

---

# 18. Performance Optimization

| Technique | Usage |
|-----------|-------|
| **Lazy loading** | `FetchType.LAZY` on associations; `open-in-view: false` to avoid N+1 in views |
| **Pagination** | `Pageable` + `PageResponse<T>` on history/admin lists |
| **Query optimization** | Targeted derived queries / `@Query`; indexes on hot columns (FKs, `created_at`, `session_id`) |
| **Connection pooling** | HikariCP (Spring Boot default) |
| **Async / non-blocking work** | `@Async` email dispatch + `@Scheduled` outbox flush keep request threads fast |
| **Throttled writes** | Session "last-activity" is persisted at most once per throttle window, not on every request |
| **Stateless scaling** | No server session affinity → easy horizontal scale |
| **Caching (recommended)** | Spring Cache + Redis for reference data and hot reads |

---

# 19. Deployment Guide

## 19.1 Local (Docker — recommended)
```bash
git clone https://github.com/NAVEENBANDI123/atm-platform1.git
cd atm-platform1
cp .env.example .env            # set DB_PASSWORD, JWT_SECRET (64+ bytes)
docker compose up --build
# Frontend  http://localhost:8081
# API       http://localhost:8080/api/v1
# Swagger   http://localhost:8080/swagger-ui.html
# MailHog   http://localhost:8025
```

## 19.2 Local (without Docker)
```bash
# 1) PostgreSQL: create db 'atm', user/pass atm/atm
# 2) Backend
cd backend
DB_URL=jdbc:postgresql://localhost:5432/atm DB_USERNAME=atm DB_PASSWORD=atm \
JWT_SECRET="$(openssl rand -base64 64 | tr -d '\n')" mvn spring-boot:run
# 3) Frontend
cd frontend && npm ci && npm run dev   # http://localhost:5173
```

## 19.3 Windows Setup
- Install **Docker Desktop** (WSL2 backend) → run the Docker steps above, or
- Install **JDK 21**, **Maven**, **Node 22**, **PostgreSQL 16**; set env vars in PowerShell (`$env:JWT_SECRET="..."`) and run the non-Docker steps. Generate a secret with Git Bash `openssl` or any 64+ char random string.

## 19.4 Linux Setup
- `sudo apt install docker.io docker-compose-plugin` (or distro equivalent) → run Compose, or install JDK 21 / Node 22 / PostgreSQL via the package manager and follow the non-Docker steps.

## 19.5 Production Deployment
- Build images and push to a registry (e.g., GHCR); run with a production compose/orchestrator.
- Set strong `JWT_SECRET`, `DB_PASSWORD`; `DEMO_RESET_PASSWORDS=false`; configure a real SMTP provider; do **not** expose the DB port; put TLS + a reverse proxy in front of the frontend.

## 19.6 Cloud Deployment
- **Containers anywhere:** AWS ECS/Fargate or EKS, Azure Container Apps/AKS, GCP Cloud Run/GKE.
- **Managed DB:** Amazon RDS / Azure Database / Cloud SQL for PostgreSQL.
- **Config/secrets:** environment variables + a secrets manager.
- Health probes already exist (`/actuator/health`) for load-balancer/K8s readiness & liveness.

---

# 20. Monitoring & Observability

| Tool | Role | Status |
|------|------|--------|
| **Spring Boot Actuator** | `/actuator/health`, `/actuator/info`; readiness/liveness probes | **Present** |
| **Micrometer + Prometheus** | Expose `/actuator/prometheus` metrics for scraping | Available/Recommended |
| **Grafana** | Dashboards over Prometheus metrics | Recommended |
| **ELK / Loki** | Centralized log aggregation & search | Recommended |
| **Distributed tracing** | Micrometer Tracing + OpenTelemetry across services | Recommended (with microservices) |

Container `HEALTHCHECK` + Compose `depends_on: condition: service_healthy` ensure ordered, health-gated startup.

---

# 21. Future Enhancements

| Enhancement | Value |
|-------------|-------|
| **Microservices migration** | Split auth, accounts, cards, loans into independently deployable services behind an API gateway |
| **Kubernetes** | Manifests/Helm with HPA, probes, rolling updates |
| **Redis cache** | Cache reference/hot data; move session & idle-state out of the DB |
| **Kafka events** | Emit domain events (transfer, approval) for async consumers and a real notification pipeline |
| **Notification service** | Dedicated multi-channel (email/SMS/push) service |
| **Audit service** | Centralized, tamper-evident audit store with retention policies |
| **OAuth2 / SSO** | Enterprise login via Spring Authorization Server |
| **Observability stack** | Prometheus + Grafana + ELK + tracing wired by default |

```mermaid
flowchart LR
    subgraph Now[Current: Modular Monolith]
      M[Spring Boot API]
    end
    subgraph Future[Target: Microservices]
      G[API Gateway]
      A1[Auth Svc]
      A2[Account Svc]
      A3[Card Svc]
      A4[Loan Svc]
      N[Notification Svc]
      K[(Kafka)]
      R[(Redis)]
    end
    M -.evolves to.-> G
    G --> A1 & A2 & A3 & A4
    A2 -- events --> K --> N
    A1 --- R
```

---

# 22. Interview Questions

## Java
1. Explain `BigDecimal` vs `double` for money — why does this project use `BigDecimal`?
2. What are Java **records** and where are they used here (DTOs)?
3. How do `Optional` and `orElseThrow` improve null-safety?
4. Streams vs loops — give an example (mapping roles → authorities).
5. How do `@Async` and thread pools work; what are the risks?

## Spring Boot
6. Explain the layered architecture (controller/service/repository).
7. What is dependency injection and why constructor injection?
8. How does `@Transactional` work; what is `REQUIRES_NEW` and why use it for audit writes?
9. How does `@RestControllerAdvice` centralize error handling?
10. What are profiles and `@ConfigurationProperties`?

## JPA / Hibernate
11. Lazy vs eager fetching; what is the N+1 problem and how is it avoided (`open-in-view: false`)?
12. Optimistic (`@Version`) vs pessimistic locking — where is each used (transfers)?
13. How does Flyway manage schema; why versioned migrations?
14. Derived queries vs `@Query`.

## Security
15. How is a JWT structured and validated; why stateless?
16. Why is CSRF disabled here but XSS still mitigated?
17. How does RBAC work via `@PreAuthorize` + `SecurityConfig`?
18. How are single-session and idle-timeout enforced on a stateless API?

## Docker / DevOps
19. What does a multi-stage Dockerfile achieve?
20. Explain `docker compose up` vs `docker run`.
21. How do health checks and `depends_on` ensure ordered startup?

## System Design
22. How would you scale this to millions of users (stateless API, DB read replicas, caching, queues)?
23. How would you decompose this monolith into microservices?
24. How would you guarantee exactly-once money movement across services (outbox/saga)?

---

# 23. Resume Description

**2-line version**
> Built a secure, role-based core-banking platform (Java 21, Spring Boot 3.3, PostgreSQL, React) with JWT + email-OTP auth, transactional money transfers, and an approval-driven onboarding/cards/loans workflow. Containerized with Docker and delivered via GitHub Actions CI.

**5-line version**
> Designed and developed a full-stack enterprise banking platform: a Spring Boot 3 REST API (Spring Security 6, Spring Data JPA, Flyway, PostgreSQL) and a React 18 SPA.
> Implemented JWT access/refresh authentication with optional email OTP (2FA), single active session, and idle auto-logout.
> Modeled money with `BigDecimal` and made transfers atomic using `@Transactional` with deterministic locking to prevent double-spend.
> Delivered RBAC (6 staff roles + customer), customer onboarding approvals, card/loan lifecycles, deposits, tickets, notifications, async email, and an append-only audit trail.
> Containerized the stack with Docker Compose and automated build/test via GitHub Actions; documented with OpenAPI/Swagger.

**ATS-friendly version**
> Java, Spring Boot, Spring Security, JWT, OAuth-style refresh tokens, Spring Data JPA, Hibernate, PostgreSQL, Flyway, REST API, RBAC, Bean Validation, MapStruct, Lombok, React, Redux Toolkit, Docker, Docker Compose, GitHub Actions CI/CD, OpenAPI/Swagger, Microservices-ready architecture. Built a production-grade banking platform featuring secure authentication (JWT + email OTP), transactional fund transfers, approval workflows, audit logging, and containerized deployment.

---

# 24. Architecture Diagrams

## 24.1 High-Level Architecture
```mermaid
flowchart TD
    U((User)) --> FE[React SPA - nginx]
    FE -->|/api| BE[Spring Boot REST API]
    BE --> SEC[Spring Security + JWT + RBAC]
    BE --> SVC[Service Layer @Transactional]
    SVC --> REPO[Spring Data JPA]
    REPO --> DB[(PostgreSQL)]
    SVC --> MAIL[Email Outbox -> SMTP]
    SVC --> AUD[Audit Log]
```

## 24.2 Component Diagram
```mermaid
flowchart LR
    subgraph Web
      C1[Auth Controllers]
      C2[Account/Txn Controllers]
      C3[Card/Loan/Deposit Controllers]
      C4[Admin Controllers]
    end
    subgraph Services
      S1[AuthService]
      S2[AccountService]
      S3[Card/Loan/DepositService]
      S4[Onboarding/EmployeeMgmt]
      X[Audit + Email + Notification]
    end
    subgraph Data
      R[(Repositories)]
      DB[(PostgreSQL)]
    end
    C1-->S1; C2-->S2; C3-->S3; C4-->S4
    S1-->X; S2-->X; S3-->X; S4-->X
    S1-->R; S2-->R; S3-->R; S4-->R
    R-->DB
```

## 24.3 Class Diagram (auth slice)
```mermaid
classDiagram
    class AuthService {
      <<interface>>
      +customerLogin(LoginRequest) LoginInitResponse
      +customerVerifyOtp(VerifyOtpRequest) AuthResponse
      +refresh(RefreshTokenRequest) AuthResponse
      +logout(RefreshTokenRequest) void
    }
    class AuthServiceImpl
    class JwtTokenProvider {
      +generateAccessToken(user, roles, sid) String
      +isValid(token) boolean
      +getUsername(token) String
      +getSessionId(token) String
    }
    class SessionService {
      +validateAndTouch(username, sid) boolean
    }
    class User
    class RefreshToken
    AuthService <|.. AuthServiceImpl
    AuthServiceImpl --> JwtTokenProvider
    AuthServiceImpl --> RefreshToken
    SessionService --> User
```

## 24.4 Sequence Diagram (cashier deposit)
```mermaid
sequenceDiagram
    participant CA as Cashier
    participant API as CashierController
    participant SVC as CashierService
    participant DB as PostgreSQL
    CA->>API: POST /cashier/deposit {accountNumber, amount}
    API->>SVC: deposit(...)
    SVC->>DB: lock account, balance += amount
    SVC->>DB: insert transaction (DEPOSIT)
    SVC->>DB: insert audit + notification
    SVC-->>API: TransactionResponse
    API-->>CA: 200 ApiResponse
```

## 24.5 Deployment Diagram
```mermaid
flowchart TD
    subgraph Client
      B((Browser))
    end
    subgraph Server[Docker Host / Cloud]
      LB[Reverse Proxy / TLS]
      FE[frontend nginx]
      BE[backend Spring Boot]
      DB[(PostgreSQL)]
    end
    B --> LB --> FE --> BE --> DB
```

---

# 25. Conclusion

**What was built.** A secure, role-based **core-banking platform** that replaces a defect-ridden legacy ATM simulation with a clean, layered Spring Boot REST API and a React SPA — covering customer onboarding with approvals, accounts and transfers, cashier operations, card/loan lifecycles, deposits, beneficiaries/nominees, tickets, notifications, async email, and an immutable audit trail.

**Technologies used.** Java 21, Spring Boot 3.3, Spring Security 6, Spring Data JPA/Hibernate, PostgreSQL, Flyway, MapStruct, Lombok, JWT, springdoc OpenAPI, React 18 + Vite + Redux Toolkit + MUI, Docker/Compose, and GitHub Actions.

**Challenges solved.** Eliminated plaintext passwords, unauthenticated money operations, integer-money bugs, and non-atomic withdrawals; introduced BCrypt + JWT + OTP, RBAC, `BigDecimal` money with deadlock-safe locking, validation, global error handling, and auditing — plus optional 2FA, single active session, and idle auto-logout.

**Business value.** A demonstrable, deployable, auditable banking back office and customer portal that is safe to operate and straightforward to extend.

**Future scope.** Microservices + API gateway, Kubernetes, Redis caching, Kafka-driven events and a dedicated notification/audit service, and a full Prometheus/Grafana/ELK observability stack.

---

*Document generated from the source of `NAVEENBANDI123/atm-platform1`. Some advanced items are explicitly marked **Recommended** where they are designed-for but not yet enabled in the current release.*
