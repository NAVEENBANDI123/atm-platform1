# Setup & Run Guide (from scratch)

This guide takes you from a clean machine to a running ATM Platform — locally
with Docker, locally without Docker, and as a production deployment using the
published container images.

- [1. What you are running](#1-what-you-are-running)
- [2. Prerequisites](#2-prerequisites)
- [3. Get the code](#3-get-the-code)
- [4. Quick start with Docker (recommended)](#4-quick-start-with-docker-recommended)
- [5. Verify it works](#5-verify-it-works)
- [6. Demo login credentials](#6-demo-login-credentials)
- [7. Run locally without Docker](#7-run-locally-without-docker)
- [8. Configuration reference](#8-configuration-reference)
- [9. Everyday commands (Makefile)](#9-everyday-commands-makefile)
- [10. Running the tests](#10-running-the-tests)
- [11. Production deployment](#11-production-deployment)
- [12. Observability (health & metrics)](#12-observability-health--metrics)
- [13. Exposing it beyond localhost](#13-exposing-it-beyond-localhost)
- [14. Troubleshooting](#14-troubleshooting)

---

## 1. What you are running

The platform is three core services that talk to each other on a private Docker
network. The browser only ever talks to the **frontend**, which serves the
React app and reverse-proxies `/api` calls to the backend.

```
                    ┌──────────────────────────────────────────┐
  Browser  ─────►   │  frontend (nginx)        host port 8081   │
  :8081             │   • serves the React SPA                  │
                    │   • proxies /api/  ──►  backend:8080       │
                    └───────────────┬──────────────────────────┘
                                    │  (internal network)
                    ┌───────────────▼──────────────────────────┐
                    │  backend (Spring Boot)   host port 8080   │
                    │   • REST API at /api/v1                    │
                    │   • Flyway migrations on startup           │
                    └───────────────┬──────────────────────────┘
                                    │
                    ┌───────────────▼──────────────────────────┐
                    │  db (PostgreSQL 16)      host port 5432   │
                    └────────────────────────────────────────────┘

  mail (MailHog, dev only)  SMTP 1025 · web inbox 8025
```

| Service  | URL / port (dev)                  | Purpose                          |
|----------|-----------------------------------|----------------------------------|
| Frontend | http://localhost:8081             | The app you open in a browser    |
| Backend  | http://localhost:8080/api/v1      | REST API                         |
| Swagger  | http://localhost:8080/swagger-ui.html | Interactive API docs        |
| Health   | http://localhost:8080/actuator/health | Liveness/readiness          |
| MailHog  | http://localhost:8025             | Catches outgoing dev emails      |
| Postgres | localhost:5432                    | Database (dev only port)         |

---

## 2. Prerequisites

You only need **one** of the two paths below.

### Path A — Docker (recommended, least setup)
- **Docker Engine 24+** with the **Docker Compose v2** plugin
  (`docker compose version` should print a version).
- ~2 GB free RAM and ~2 GB disk for images.
- Git.

### Path B — Local toolchain (no Docker)
- **Java 21** (Temurin/OpenJDK) and **Maven 3.9+**
- **Node.js 22** and npm
- **PostgreSQL 16** running locally
- Git

---

## 3. Get the code

```bash
git clone https://github.com/NAVEENBANDI123/atm-platform1.git
cd atm-platform1
```

---

## 4. Quick start with Docker (recommended)

### 4.1 Create your environment file
```bash
cp .env.example .env
```
Open `.env` and set at least these before exposing the app anywhere real:
- `DB_PASSWORD` — a real database password
- `JWT_SECRET` — a long random string (**64+ bytes**). Generate one:
  ```bash
  openssl rand -base64 64 | tr -d '\n'; echo
  ```
The defaults are fine for a quick local spin-up. Email defaults to the bundled
**MailHog** catcher, so no real SMTP is required to test email flows.

### 4.2 Build and start the stack
```bash
docker compose up --build
```
First run downloads base images and builds the app — give it a few minutes.
Add `-d` to run in the background:
```bash
docker compose up --build -d
```

### 4.3 Stop it
```bash
docker compose down          # stop & remove containers (keeps the DB volume)
docker compose down -v       # also delete the database volume (fresh start)
```

> The same commands are wrapped by the Makefile: `make up`, `make down`, `make logs`.

---

## 5. Verify it works

1. Open **http://localhost:8081** — you should see the login screen.
2. Backend health:
   ```bash
   curl http://localhost:8080/actuator/health
   # {"status":"UP"}
   ```
3. Container status (all should be `healthy`/`running`):
   ```bash
   docker compose ps
   ```
4. Watch logs if something looks off:
   ```bash
   docker compose logs -f backend
   ```

---

## 6. Demo login credentials

On startup the backend seeds demo users. By default
`DEMO_RESET_PASSWORDS=true` resets them to the demo password on every boot, so
these always work in development. **Set `DEMO_RESET_PASSWORDS=false` in any real
deployment.**

| Username      | Password   | Role / area                      |
|---------------|------------|----------------------------------|
| `superadmin`  | `password` | SUPER_ADMIN — full access        |
| `admin`       | `password` | ADMIN                            |
| `accountant`  | `password` | Customer onboarding approvals    |
| `cashier`     | `password` | Cash counter operations          |
| `cardofficer` | `password` | Card application review          |
| `loanofficer` | `password` | Loan application review          |
| `jdoe`        | `password` | CUSTOMER (demo account)          |

The demo password is controlled by `DEMO_DEFAULT_PASSWORD`.

---

## 7. Run locally without Docker

Useful when you want fast backend/frontend reloads.

### 7.1 Database
Start PostgreSQL 16 and create a database and user (defaults the app expects):
```sql
CREATE DATABASE atm;
CREATE USER atm WITH PASSWORD 'atm';
GRANT ALL PRIVILEGES ON DATABASE atm TO atm;
```
(Or run just the DB in Docker: `docker compose up -d db`.)

### 7.2 Backend
```bash
cd backend
DB_URL=jdbc:postgresql://localhost:5432/atm \
DB_USERNAME=atm \
DB_PASSWORD=atm \
JWT_SECRET="$(openssl rand -base64 64 | tr -d '\n')" \
mvn spring-boot:run
```
Flyway applies all `db/migration/V*.sql` files automatically on startup.
The API comes up on http://localhost:8080.

### 7.3 Frontend
```bash
cd frontend
npm ci
npm run dev      # http://localhost:5173
```
The Vite dev server proxies `/api` to `http://localhost:8080`, so leave
`VITE_API_BASE_URL` empty (same-origin). Open **http://localhost:5173**.

---

## 8. Configuration reference

All configuration is via environment variables (see `.env.example` /
`.env.prod.example`). The most important ones:

| Variable | Default | Description |
|----------|---------|-------------|
| `DB_NAME` | `atm` | Database name |
| `DB_USERNAME` / `DB_PASSWORD` | `atm` / *(set me)* | DB credentials |
| `DB_URL` | `jdbc:postgresql://localhost:5432/atm` | Used for non-Docker runs |
| `JWT_SECRET` | *(placeholder)* | **Must** be a 64+ byte random secret |
| `JWT_ACCESS_EXP_MS` | `900000` | Access-token lifetime (15 min) |
| `JWT_REFRESH_EXP_MS` | `604800000` | Refresh-token lifetime (7 days) |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:8081,...` | Allowed browser origins (only needed for cross-origin API calls) |
| `SERVER_PORT` | `8080` | Backend HTTP port |
| `MANAGEMENT_ENDPOINTS` | `health,info,prometheus,metrics` | Exposed actuator endpoints |
| `MAIL_ENABLED` | `true` | Turn email sending on/off |
| `MAIL_HOST` / `MAIL_PORT` | `mail` / `1025` (MailHog) | SMTP server |
| `MAIL_*` (auth/tls/from) | see `.env.example` | Real SMTP settings |
| `DEMO_RESET_PASSWORDS` | `true` | Reset demo passwords on boot — **`false` in prod** |
| `DEMO_DEFAULT_PASSWORD` | `password` | Demo password value |
| `JAVA_OPTS` | container-aware GC/heap | JVM flags for the backend image |

To send **real** email via Gmail, see the commented block in `.env.example`
(requires a Google "App password").

---

## 9. Everyday commands (Makefile)

```bash
make help            # list every target
# --- dev (builds from source) ---
make up              # docker compose up --build
make down            # stop & remove containers
make logs            # tail all logs
make ps              # show containers
make build           # build all images
make backend-test    # mvn -B verify
make frontend-build  # npm ci + lint + build
make clean           # remove build artifacts
# --- production (pulls published images; needs .env.prod) ---
make prod-pull       # pull images from GHCR
make prod-up         # start prod stack in background
make prod-down       # stop prod stack
make prod-logs       # tail prod logs
# --- security ---
make scan            # Trivy scan of locally-built images (needs Trivy)
```

---

## 10. Running the tests

```bash
# Backend (unit + integration, uses an in-memory H2 DB for tests)
cd backend && mvn -B verify

# Frontend (lint + production build)
cd frontend && npm ci && npm run lint && npm run build
```
These same checks run automatically in CI on every pull request.

---

## 11. Production deployment

Production runs the **pre-built images** that the CD pipeline publishes to the
GitHub Container Registry (GHCR) — you do not build on the server.

### 11.1 How images get published
The `.github/workflows/cd.yml` pipeline builds and pushes images automatically:
- **Push to `main`** → tags `edge` and `sha-<short>`
- **Push a release tag** `vX.Y.Z` → tags `X.Y.Z`, `X.Y`, and `latest`

Cut a release:
```bash
git tag v1.0.0
git push origin v1.0.0
```
Images land at:
```
ghcr.io/<owner>/atm-platform1-backend:<tag>
ghcr.io/<owner>/atm-platform1-frontend:<tag>
```
> If the GHCR packages are private, log in on the server first:
> `echo $GITHUB_TOKEN | docker login ghcr.io -u <user> --password-stdin`

### 11.2 Deploy on a server
```bash
# 1. Get the compose + env template onto the server
cp .env.prod.example .env.prod

# 2. Edit .env.prod — set OWNER (lowercase), TAG, DB_PASSWORD, JWT_SECRET, mail, etc.

# 3. Pull and start
docker compose -f docker-compose.prod.yml --env-file .env.prod pull
docker compose -f docker-compose.prod.yml --env-file .env.prod up -d
```
What the prod compose does differently from dev:
- Runs published GHCR images instead of building locally.
- **Does not expose the database port** to the host.
- Sets `restart: unless-stopped`, memory limits, and log rotation.
- Forces `DEMO_RESET_PASSWORDS=false` and drops the MailHog dev mailbox.

### 11.3 Upgrade to a new version
```bash
# bump TAG in .env.prod, then:
docker compose -f docker-compose.prod.yml --env-file .env.prod pull
docker compose -f docker-compose.prod.yml --env-file .env.prod up -d
```

> For a public site, terminate TLS in front of the frontend (e.g. a reverse
> proxy / load balancer or Cloudflare) and point your domain at it. The app is
> served same-origin, so no extra API URL configuration is needed.

---

## 12. Observability (health & metrics)

| Endpoint | What it gives you |
|----------|-------------------|
| `/actuator/health` | Overall UP/DOWN |
| `/actuator/health/readiness` | Ready to serve traffic (includes DB) — used by the container healthcheck |
| `/actuator/health/liveness` | Process is alive |
| `/actuator/info` | Build version & metadata |
| `/actuator/prometheus` | Prometheus-format metrics for scraping |
| `/actuator/metrics` | Individual metric values |

Point Prometheus at `http://<backend-host>:8080/actuator/prometheus`. Restrict
or authenticate this endpoint on public deployments.

---

## 13. Exposing it beyond localhost

The app is **origin-agnostic** — the browser loads the SPA from whatever host
it used and calls `/api` on that same origin (nginx proxies it internally), so
switching from `localhost` to an IP or domain needs **no rebuild**.

- **Other devices on your LAN:** find your machine IP (`hostname -I` /
  `ipconfig`), allow port `8081` in the firewall, then browse
  `http://<your-ip>:8081`.
- **A public link without router config:** add a tunnel container (e.g.
  Cloudflare quick tunnel) pointed at `frontend:80`, or run a reverse proxy with
  a real domain + TLS.

Keep `VITE_API_BASE_URL` **empty** so the SPA stays same-origin everywhere.

---

## 14. Troubleshooting

**Port already in use** (`bind: address already in use`)
Something else is on 8080/8081/5432. Stop it, or change the host port mapping in
the compose file (e.g. `"9090:80"` for the frontend), or set `FRONTEND_PORT` in
the prod compose.

**Backend keeps restarting / won't become healthy**
Check logs: `docker compose logs backend`. Common causes:
- DB not ready yet — the backend waits for the `db` healthcheck; give it time.
- Bad `JWT_SECRET` (too short). It must be 64+ bytes.
- A Flyway migration error — usually means a leftover/incompatible volume. For a
  clean dev reset: `docker compose down -v` then `up` again.

**Login fails with the demo users**
Make sure `DEMO_RESET_PASSWORDS=true` (dev) so passwords are seeded to
`password`. In prod this is intentionally off.

**`/api/...` returns 500 right after login**
Ensure you are on the latest `main` (the audit-logging read-only-transaction fix
must be present). Check `docker compose logs backend` for the stack trace.

**Frontend loads but every API call fails**
Confirm you did **not** set `VITE_API_BASE_URL` to a hardcoded host. Leave it
empty so calls stay same-origin and flow through the nginx `/api` proxy.

**Emails don't arrive (dev)**
They are caught by MailHog — open **http://localhost:8025** to read them. Real
delivery needs `MAIL_*` configured against an SMTP provider.

**Database connection refused (local, no Docker)**
Verify PostgreSQL is running and `DB_URL`/`DB_USERNAME`/`DB_PASSWORD` match your
local instance, and that the `atm` database exists.
