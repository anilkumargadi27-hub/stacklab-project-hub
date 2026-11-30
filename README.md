# Stacklab Project Hub

Internal project, task assignment, workflow automation, audit history, and analytics platform built with **Java 21**, **Spring Boot 3.5.16**, **Spring Security**, **Spring Data JPA**, **PostgreSQL 16**, **Flyway**, **Maven Wrapper**, **OpenAPI / Swagger UI**, and a **React + Vite** frontend served as static assets from a single application origin.

---

## Table of Contents

1. [Tech Stack & Architecture](#tech-stack--architecture)
2. [Prerequisites](#prerequisites)
3. [Local Setup & Run Commands](#local-setup--run-commands)
4. [Docker Compose Setup](#docker-compose-setup)
5. [First-Admin Bootstrap & Optional Demo Seeding](#first-admin-bootstrap--optional-demo-seeding)
6. [Running Automated Tests & Production Build](#running-automated-tests--production-build)
7. [API Documentation & Quick Walkthrough](#api-documentation--quick-walkthrough)
8. [Role-Permission Matrix](#role-permission-matrix)
9. [Database Design, Indexes, Transactions & Workflows](#database-design-indexes-transactions--workflows)
10. [Concurrent Edits & Optimistic Locking](#concurrent-edits--optimistic-locking)
11. [Analytics & Reporting Rules](#analytics--reporting-rules)
12. [Preparing for ~1,000 Simultaneous Users (Proposed Plan)](#preparing-for-1000-simultaneous-users-proposed-plan)
13. [Architectural Decisions, Assumptions & Limitations](#architectural-decisions-assumptions--limitations)
14. [Demo Walkthrough & AI-Use Disclosure](#demo-walkthrough--ai-use-disclosure)

---

## Tech Stack & Architecture

| Layer | Technology |
| --- | --- |
| Backend Runtime | Java 21 (Eclipse Temurin), Spring Boot 3.5.16 |
| Security | Spring Security 6 (stateless), JWT (`jjwt` 0.12.6, HS256), BCrypt (`BCryptPasswordEncoder`) |
| Persistence & Migrations | Spring Data JPA / Hibernate 6 (`open-in-view: false`, `ddl-auto: validate`), PostgreSQL 16, Flyway |
| API Documentation | `springdoc-openapi-starter-webmvc-ui` 2.10.1 (Swagger UI + OpenAPI 3 JSON) & Postman collection |
| Frontend | React 19, React Router 7, Vite 6 (built into `frontend/dist` and packaged under `static/` by Maven) |
| Build & Packaging | Maven Wrapper (`./mvnw`, `./mvnw.cmd`), multi-stage `Dockerfile`, `docker-compose.yml`, `render.yaml` |
| CI & Testing | JUnit 5, AssertJ, Spring Boot `TestRestTemplate` against real PostgreSQL 16 (external test DB or Testcontainers), GitHub Actions |

The application runs as **one unified web service** on a single URL:
- API endpoints live under `/api/**` and always return structured JSON errors.
- Swagger UI lives at `/swagger-ui.html` and OpenAPI JSON at `/v3/api-docs`.
- Unprivileged health readiness lives at `/api/health` (and `/actuator/health` with `show-details: never`) and exposes no secrets.
- The React SPA is bundled into Spring Boot static resources, with explicit client-side route forwarding in `SpaForwardController`.

---

## Prerequisites

For native local development:
- **Java 21** JDK (`java -version`)
- **PostgreSQL 16+** running locally (`psql` / database server)
- **Node.js 20+** and **npm** (to build the React frontend)

Or using containers:
- **Docker** and **Docker Compose**

---

## Local Setup & Run Commands

### 1. Environment configuration

Copy `.env.example` to `.env` (never commit `.env` or real secrets) and supply placeholder-free local values:

```bash
cp .env.example .env
```

Key environment variables:

| Variable | Purpose |
| --- | --- |
| `PORT` | HTTP port (`8080` default; e.g., `8090` if port `8080` is occupied locally) |
| `SPRING_DATASOURCE_URL` | JDBC URL (`jdbc:postgresql://localhost:5432/stacklabs`) |
| `SPRING_DATASOURCE_USERNAME` | PostgreSQL username |
| `SPRING_DATASOURCE_PASSWORD` | PostgreSQL password |
| `DATABASE_URL` | Optional `postgresql://user:pass@host:port/db` URI (automatically converted to JDBC by `DatabaseUrlEnvironmentPostProcessor`) |
| `JWT_SECRET` | Random secret **>= 32 bytes** for HS256 token signing |
| `JWT_EXPIRATION_SECONDS` | JWT lifetime in seconds (default `3600`) |
| `APP_BOOTSTRAP_ADMIN_NAME` | Optional initial Admin display name |
| `APP_BOOTSTRAP_ADMIN_EMAIL` | Optional initial Admin email (idempotent startup bootstrap) |
| `APP_BOOTSTRAP_ADMIN_PASSWORD` | Optional initial Admin password (8–72 chars) |
| `APP_SEED_DEMO` | `false` by default; set `true` with `APP_DEMO_USER_PASSWORD` for opt-in local demo data |

### 2. Create the local PostgreSQL databases

Create an application database (`stacklabs`) and an isolated test database (`stacklabs_test`):

```bash
createdb -U postgres stacklabs
createdb -U postgres stacklabs_test
```

Flyway runs automatically on application startup and executes:
- `src/main/resources/db/migration/V1__init_schema.sql`
- `src/main/resources/db/migration/V2__indexes.sql`

### 3. Build frontend and run the Spring Boot service

**Linux / macOS:**

```bash
cd frontend && npm ci && npm run build && cd ..
export SPRING_DATASOURCE_URL="jdbc:postgresql://localhost:5432/stacklabs"
export SPRING_DATASOURCE_USERNAME="postgres"
export SPRING_DATASOURCE_PASSWORD=""
export JWT_SECRET="$(python3 -c 'import secrets; print(secrets.token_hex(48))')"
export APP_BOOTSTRAP_ADMIN_EMAIL="admin@stacklab.local"
export APP_BOOTSTRAP_ADMIN_PASSWORD="<choose-strong-local-password>"
./mvnw spring-boot:run
```

**Windows PowerShell:**

```powershell
cd frontend; npm ci; npm run build; cd ..
$env:SPRING_DATASOURCE_URL = "jdbc:postgresql://localhost:5432/stacklabs"
$env:SPRING_DATASOURCE_USERNAME = "postgres"
$env:SPRING_DATASOURCE_PASSWORD = ""
$env:JWT_SECRET = (python -c "import secrets; print(secrets.token_hex(48))")
$env:APP_BOOTSTRAP_ADMIN_EMAIL = "admin@stacklab.local"
$env:APP_BOOTSTRAP_ADMIN_PASSWORD = "<choose-strong-local-password>"
.\mvnw.cmd spring-boot:run
```

Open `http://localhost:8080` in a browser (or `http://localhost:<PORT>` if `PORT` was customized).

---

## Docker Compose Setup

```bash
cp .env.example .env
# Edit .env and replace POSTGRES_PASSWORD, JWT_SECRET, and optional bootstrap admin values
docker compose up --build
```

`docker-compose.yml` starts:
- `postgres`: `postgres:16-alpine` with persistent volume `stacklabs_pgdata` and healthcheck.
- `app`: Multi-stage Docker build (Node 22 Vite build + JDK 21 Maven package + non-root `eclipse-temurin:21-jre-alpine` runtime).

### Cloud Deployment (Render + Neon PostgreSQL)

[render.yaml](render.yaml) provisions the single free Docker web service (`stacklab-project-hub`) with health check `/api/health` and generated `JWT_SECRET`, configured to connect Spring Boot and Flyway directly to a dedicated external Neon PostgreSQL database over TLS (`SPRING_DATASOURCE_URL=jdbc:postgresql://<neon-host>:5432/<db>?sslmode=require`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`), alongside `APP_BOOTSTRAP_ADMIN_EMAIL` and `APP_BOOTSTRAP_ADMIN_PASSWORD` stored in Render environment settings.

---

## First-Admin Bootstrap & Optional Demo Seeding

- **Zero hardcoded credentials:** No default Admin password exists in code, migrations, or config files.
- **Safe first-Admin setup:** Set `APP_BOOTSTRAP_ADMIN_EMAIL` and `APP_BOOTSTRAP_ADMIN_PASSWORD` in the environment (or hosting secret manager). `BootstrapService` creates the `ADMIN` account on startup only if that email does not yet exist (idempotent across restarts), hashes the password with BCrypt, and logs no credentials.
- **Public reviewer access:** Anyone can self-register an `EMPLOYEE` account from `/register` (`POST /api/auth/register`).
- **Opt-in demo dataset:** `APP_SEED_DEMO` defaults to `false`. When explicitly set to `true` together with `APP_DEMO_USER_PASSWORD` against an empty `projects` table, `BootstrapService` seeds sample Manager/Employee users, two projects, overdue/upcoming/completed tasks, notifications, and audit logs for local demonstration.

---

## Running Automated Tests & Production Build

Integration tests execute against real PostgreSQL 16 (using `TEST_DB_URL` when provided, or falling back automatically to Testcontainers `postgres:16-alpine` when Docker is available). Never point `TEST_DB_URL` at a production database.

```powershell
# 1. Build production frontend bundle (copied into target/classes/static by Maven)
cd frontend; npm ci; npm run build; cd ..

# 2. Run unit + PostgreSQL integration tests and package executable JAR
$env:TEST_DB_URL = "jdbc:postgresql://localhost:5432/stacklabs_test"
$env:TEST_DB_USERNAME = "postgres"
$env:TEST_DB_PASSWORD = ""
.\mvnw.cmd -B clean package
```

On a machine with Docker (without setting `TEST_DB_URL`), simply run:

```bash
./mvnw -B verify
```

---

## API Documentation & Quick Walkthrough

- **Swagger UI:** `/swagger-ui.html` (click **Authorize** and paste the `accessToken` from `/api/auth/login` or `/api/auth/register`)
- **OpenAPI 3 JSON:** `/v3/api-docs`
- **Postman Collection:** [docs/postman_collection.json](docs/postman_collection.json)

### Key Endpoints

| Area | Endpoints |
| --- | --- |
| Health | `GET /api/health` |
| Auth | `POST /api/auth/register`, `POST /api/auth/login`, `GET /api/auth/me` |
| Users | `POST /api/users`, `GET /api/users`, `GET /api/users/{id}`, `PATCH /api/users/{id}`, `GET /api/users/assignees` |
| Projects | `POST /api/projects`, `GET /api/projects`, `GET /api/projects/{id}`, `PATCH /api/projects/{id}` |
| Tasks | `POST /api/tasks`, `GET /api/tasks`, `GET /api/tasks/{id}`, `PATCH /api/tasks/{id}`, `DELETE /api/tasks/{id}?version=N`, `GET /api/tasks/{id}/activity` |
| Notifications | `GET /api/notifications`, `PATCH /api/notifications/{id}/read`, `POST /api/notifications/read-all` |
| Activity | `GET /api/activity` |
| Analytics | `GET /api/analytics/overview`, `GET /api/analytics/summary`, `GET /api/analytics/employees` |

All list endpoints validate bounded pagination (`page >= 0`, `1 <= size <= 100`), allowlisted `sortBy` keys, `sortDir` (`asc` / `desc`), and deterministic `id` tie-breakers.

---

## Role-Permission Matrix

Server-side authorization is enforced on both list queries and direct individual-record endpoints:

| Capability | Admin | Manager | Employee |
| --- | --- | --- | --- |
| Public registration (`POST /api/auth/register`) | N/A | N/A | Always creates `EMPLOYEE` (`403` on privileged role) |
| Manage users (`POST/GET/PATCH /api/users/**`) | All users | `403 Forbidden` (may call `GET /api/users/assignees`) | `403 Forbidden` |
| Create projects (`POST /api/projects`) | Any manager (or self) | Self-owned only (`403` if assigning another manager) | `403 Forbidden` |
| View / update / archive projects | All projects; can reassign manager | Owned projects only (`403` on other managers' projects) | `403 Forbidden` |
| Create, edit, reassign, delete tasks | All projects | Owned projects only (`403` across project boundaries) | Cannot create/delete; cannot change title/assignee/project/deadline/priority (`403`) |
| Read & update task status | All tasks | Tasks in owned projects | Assigned tasks only (`403` on other employees' tasks); status updates only |
| Notifications (`/api/notifications/**`) | Own inbox only (`403` on others) | Own inbox only (`403` on others) | Own inbox only (`403` on others) |
| Activity logs (`/api/activity`, `/api/tasks/{id}/activity`) | Organization-wide | Owned projects only | Assigned tasks only |
| Analytics (`/api/analytics/**`) | Organization-wide | Owned projects only | `403 Forbidden` |

**Deactivated accounts:** `JwtAuthenticationFilter` reloads the active status from PostgreSQL on every request. Deactivating a user immediately rejects existing, unexpired JWTs with `401 Unauthorized` (`ACCOUNT_DEACTIVATED`).

---

## Database Design, Indexes, Transactions & Workflows

### Schema & Relationships (`V1__init_schema.sql`)

- **`users`**: `id`, `full_name`, `email`, `password_hash`, `role` (`ADMIN | MANAGER | EMPLOYEE`), `active`, `created_at`, `updated_at`. Case-insensitive email uniqueness enforced by `ux_users_email_lower`.
- **`projects`**: `id`, `name`, `description`, `manager_id -> users(id)`, `archived`, `created_at`, `updated_at`. Archived projects are read-only for tasks (task create/edit/delete returns `409 ARCHIVED_PROJECT`).
- **`tasks`**: `id`, `title`, `description`, `project_id -> projects(id)`, `assignee_id -> users(id)`, `deadline` (`TIMESTAMPTZ` UTC), `priority` (`LOW | MEDIUM | HIGH | CRITICAL`), `status` (`TODO | IN_PROGRESS | REVIEW | COMPLETED`), `version` (`>= 1`), `created_at`, `updated_at`, `completed_at`. A DB `CHECK` constraint enforces `completed_at IS NOT NULL` iff `status = 'COMPLETED'`.
- **`notifications`**: `id`, `recipient_id -> users(id)`, `task_id -> tasks(id) ON DELETE SET NULL`, `title`, `message`, `is_read`, `created_at`, `read_at`. Preserves delivered notifications even if the underlying task is later deleted.
- **`activity_logs`**: `id`, `actor_id -> users(id)`, `project_id -> projects(id) ON DELETE SET NULL`, `task_id` (historical identifier without cascading FK), `entity_type`, `entity_id`, `action`, `summary`, `details`, `created_at`. Retains audit entries after task deletion and never persists passwords or JWTs.

### Indexes & Query Efficiency (`V2__indexes.sql`)

- `ux_users_email_lower` & `ix_users_role_active_id` — case-insensitive login/uniqueness & user directory filters.
- `ix_projects_manager_archived_id` & `ix_projects_archived_id` — Manager scope & archive filtering.
- `ix_tasks_project_status_id`, `ix_tasks_assignee_status_id`, `ix_tasks_priority_status_id`, and partial index `ix_tasks_open_deadline_id` (`WHERE status <> 'COMPLETED'`) — task list filters, Employee inbox, and overdue scans.
- `ix_notifications_recipient_read_created` — user inbox & unread badge count.
- `ix_activity_logs_created_id`, `ix_activity_logs_project_created`, `ix_activity_logs_task_created` — audit history feeds.
- **N+1 prevention:** List/detail queries use `@EntityGraph` (`project`, `project.manager`, `assignee`) on `@ManyToOne` associations so each page loads in 1 SQL query (+ count) with `open-in-view: false`; analytics run directly in grouped PostgreSQL queries (`AnalyticsRepository`).

### Transaction Boundaries & Automated Workflows

- **Task creation & edits (`@Transactional` in `TaskService`):** Task persistence/update, notification insertion, and activity log insertion execute within a single database transaction. Any validation failure, authorization failure, or `409` conflict rolls back the entire transaction—zero orphaned notifications or activity logs are ever committed.
- **Assignment notifications:** Created when a task is created or when `assigneeId` changes. Unrelated edits (such as priority or description changes) do not trigger duplicate notifications.
- **Completion & reopening:** Moving a task to `COMPLETED` sets UTC `completed_at` and logs `TASK_COMPLETED`. Editing an already-completed task preserves the original `completed_at` without duplicating `TASK_COMPLETED`. Reopening (`COMPLETED -> TODO | IN_PROGRESS | REVIEW`) clears `completed_at` to `NULL` and logs `TASK_REOPENED` while preserving earlier completion history.
- **Why calculated overdue satisfies automation without a scheduled job:** Every task deadline is stored in UTC (`TIMESTAMPTZ`), and overdue is evaluated identically in SQL (`t.deadline < :now AND t.status <> 'COMPLETED'`) and response mapping (`Task.isOverdue(now)`) using a shared UTC `Clock` bean. Because overdue state is derived directly from `deadline` and `status` at read/query time, tasks become overdue the exact millisecond their deadline passes—avoiding stale persisted flags, cron lag, and missed updates across timezones or restarts.

---

## Concurrent Edits & Optimistic Locking

1. Reading a task (`GET /api/tasks/{id}`) returns its current `version` (starting at `1`).
2. `PATCH /api/tasks/{id}` requires `version` in the JSON body; `DELETE /api/tasks/{id}?version=N` requires `version` as a query parameter.
3. In `TaskService`, after verifying permissions and performing a fast version check, persistence executes an atomic native SQL conditional write:
   ```sql
   UPDATE tasks
   SET ..., version = version + 1
   WHERE id = :id AND version = :expectedVersion
   ```
   (and `DELETE FROM tasks WHERE id = :id AND version = :expectedVersion` for deletes).
4. Under PostgreSQL `READ COMMITTED`, if two concurrent transactions read `version = 1` simultaneously and submit conflicting updates, PostgreSQL serializes the row lock: Transaction A succeeds (`1` row affected, advancing to `version = 2`), while Transaction B re-evaluates `WHERE version = 1` against the committed row (`0` rows affected) and throws `OptimisticConflictException`.
5. Transaction B rolls back completely and returns **HTTP `409 Conflict`** (`code: "OPTIMISTIC_LOCK_CONFLICT"`, including `currentVersion: 2`).
6. In the React UI (`TaskDetailPage`), each tab retains its `loadedVersion` in component state and renders a **Concurrent Edit Conflict (HTTP 409)** alert with a **Reload Latest Task** button so the user can inspect the winning change before choosing whether to resubmit.

---

## Analytics & Reporting Rules

- Endpoints `/api/analytics/overview`, `/api/analytics/summary`, and `/api/analytics/employees` execute grouped SQL queries directly against PostgreSQL.
- **Pending definition:** All tasks where `status <> 'COMPLETED'` (`To Do`, `In Progress`, `Review`).
- **Archived projects:** Included in `totalProjects` (with `activeProjects` / `archivedProjects` split) and their tasks remain counted in totals so historical delivery metrics do not silently disappear when projects are archived.
- **Zero-task employees:** `LEFT JOIN` from `users` ensures active `EMPLOYEE` accounts with zero assigned tasks appear cleanly with `assignedCount: 0`, `completedCount: 0`, and `completionPercentage: 0.0`.
- **Manager isolation:** Manager analytics join only tasks inside projects where `projects.manager_id = :managerId`, preventing cross-manager data leakage.

---

## Preparing for ~1,000 Simultaneous Users (Proposed Plan)

> **Important distinction:** The numbers and architecture below represent a **proposed capacity and scaling plan** for ~1,000 simultaneous users—**no 1,000-user load test was executed** in this assessment. Verified results in this submission are limited to the 16 automated unit/integration tests (including the 2-thread concurrent PostgreSQL race test) and live local browser/HTTP verification.

1. **Bounded Connection Pooling:** Keep HikariCP pool sizing tuned per API replica (`maximum-pool-size: 15–25` across e.g. 4 replicas = 60–100 DB connections, comfortably below typical PostgreSQL `max_connections` or routed through **PgBouncer** in transaction-pooling mode). Set tight `connection-timeout` (`3–5s`) and PostgreSQL `statement_timeout` (`5–10s`) to fail fast under saturation.
2. **Stateless Horizontal Scaling:** API instances hold zero HTTP session state (JWT validation + active-user check against indexed PK lookup on `users(id)`). Scale replicas behind a TLS-terminating load balancer with `/api/health` readiness probes and shared `JWT_SECRET` from a secret manager.
3. **Query Plans & Index Verification:** Run `EXPLAIN (ANALYZE, BUFFERS)` on realistic datasets (`100k+` tasks) to confirm index-only/index scans on `ix_tasks_project_status_id`, `ix_tasks_assignee_status_id`, and partial index `ix_tasks_open_deadline_id`. Keep `open-in-view: false` and `@EntityGraph` joins.
4. **Pagination Evolution & Read Scaling:** Offset pagination (`page/size`) degrades on very deep offsets; migrate high-volume list endpoints (`/api/tasks`, `/api/activity`) to **keyset / cursor pagination** (`WHERE (created_at, id) < (:cursorTs, :cursorId)`) if lists grow large, and add a short-TTL cache or PostgreSQL read replica for read-heavy analytics dashboards.
5. **Auth & CPU Protection:** Apply edge/gateway rate limiting on `/api/auth/login` and `/api/auth/register`. Keep BCrypt cost balanced (`10` rounds) and never hold database transactions open across BCrypt hashing (`AuthService.login` runs under `readOnly = true` and `register` hashes before write-lock contention).
6. **Observability & Load Testing:** Export Micrometer/Prometheus metrics (`hikaricp.connections.active`, JVM GC, p95/p99 HTTP latency, `409` conflict rate) and structured JSON logs with correlation IDs. Before production launch, execute a repeatable **k6** or **Gatling** script modeling realistic ratios (e.g., 70% reads, 20% status updates, 5% logins, 5% contended concurrent writes) to measure true p95 latency, connection wait time, and conflict rates.

---

## Architectural Decisions, Assumptions & Limitations

- **Decisions:** Chose Java 21 + Spring Boot 3.5.16 + PostgreSQL 16 + Flyway + React/Vite bundled into one origin to eliminate CORS complexity in production and match the target architecture. Used native conditional SQL `UPDATE`/`DELETE ... WHERE id = ? AND version = ?` instead of relying purely on Java comparison so concurrent PostgreSQL transactions cannot overwrite each other.
- **Assumptions:** Public reviewers test self-service registration (`/register`) and Employee flows on the deployed app, while Admin/Manager accounts are provisioned via environment bootstrap variables or an administrator. Deadlines are submitted as timezone-aware ISO-8601 timestamps and normalized to UTC.
- **Known Limitations / Out of Scope:** External email/SMS/Slack delivery is omitted (in-app notifications are persisted transactionally; future external delivery would use a transactional outbox table + idempotent worker). Refresh tokens / token revocation lists (other than account deactivation) and cursor-based pagination are left as future scaling enhancements.

---

## Demo Walkthrough & AI-Use Disclosure

- **Step-by-step Demo Script:** [DEMO.md](DEMO.md)
- **Recorded Demo Video:** [BDE_Assessment_AnilkumarGadi.mp4](BDE_Assessment_AnilkumarGadi.mp4) (verified Playwright browser recording against the live Spring Boot + PostgreSQL 16.6 application covering all 5 steps).

**AI-Use Disclosure:** **Antigravity** assisted with designing the Spring Boot / PostgreSQL architecture, generating the Flyway migrations, backend services/controllers, React/Vite frontend, unit and PostgreSQL integration tests, Docker/Render deployment files, `README.md`, `DEMO.md`, and running/recording the automated verification and walkthrough. All generated code and outputs were inspected and verified via compilation, test execution, and live HTTP/browser checks.
