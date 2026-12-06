# DevTrack — Defect & Release Management Platform

A full-stack defect tracking and release management platform built with
Java 21, Spring Boot, React, TypeScript, and PostgreSQL.

DevTrack enables project managers to organize projects, manage team memberships,
assign defects, monitor development progress, and evaluate release readiness.
Developers can update defect status and collaborate through comments; testers
can verify fixes; and administrators can manage users and review audit history.

**Current release:** The application has been validated in a **local Docker Compose**
environment using a restored portfolio database. Public hosting is not part of
this release; additional hardening is required before exposing the system to
the internet.

## Technology Stack

### Backend

- Java 21
- Spring Boot 4.2
- Spring Security
- JWT Authentication and Role-Based Access Control (RBAC)
- Spring Data JPA / Hibernate
- PostgreSQL 16
- Flyway Database Migrations
- Maven
- JUnit 5 and Spring Boot integration tests

### Frontend

- React
- TypeScript
- Vite
- React Router
- Lucide Icons
- Fetch-based REST API clients

### DevOps

- Docker
- Docker Compose
- Nginx
- Git
- GitHub Actions
- PostgreSQL backup and restore validation

## Main Features

### Authentication and Authorization

- User registration and JWT-based login
- Password hashing and account-enabled checks
- ADMIN, PROJECT_MANAGER, DEVELOPER, and TESTER roles
- Protected application routes
- Backend role and project-membership authorization
- Separate JWT signing keys for local portfolio and base Docker configurations

### Admin Portal

- Administration dashboard and user directory
- Account enable/disable management
- Controlled user-role changes
- Protected administrator accounts
- Administrative audit history
- Project, defect, and release oversight

### Project Manager Portal

- Project dashboard and workspace metrics
- Project creation, editing, and membership management
- Defect reporting and developer assignment
- Defect status and activity monitoring
- Release creation and lifecycle management
- Linking defects to releases
- Release readiness and blocking-defect review

### Developer Portal

- Assigned defect tracking
- Defect workflow transitions
- Investigation and resolution comments
- Defect activity history
- Project-scoped access controls

### Tester Portal

- Defect verification workflow
- Retest and verification comments
- Verification-aware release readiness
- Controlled actions based on role and defect status

### Defect and Release Workflows

DevTrack maintains defect activity history and enforces allowed status changes.
The tested developer-to-tester workflow includes assignment, work in progress,
resolution, and verification.

Release lifecycle:

```text
DRAFT  -->  PLANNED  -->  IN_PROGRESS  -->  RELEASED
  |            |               |
  +------------+---------------+----> CANCELLED
```

A release can be finalized only from an eligible lifecycle state when the
release readiness quality gate passes. Defects in `VERIFIED`, `CLOSED`, or
`REJECTED` states are considered release-ready by the current rules.

## System Architecture

```text
                      Browser
                         |
                         v
                   React Frontend
                         |
                         v
                    Nginx Server
                         |
                         v
                   Spring Boot API
                         |
              +----------+----------+
              |          |          |
              v          v          v
          Security   Projects &   Release
           / JWT      Defects    Readiness
              |          |          |
              +----------+----------+
                         |
                         v
                      JPA / Flyway
                         |
                         v
                    PostgreSQL 16
```

The local deployment uses a separate Docker network and persistent PostgreSQL
volume. Nginx serves the React application and proxies `/api/` requests to the
Spring Boot service. The database and backend ports are not published to the
host in the isolated portfolio deployment.

## Project Structure

```text
devtrack/
|
|-- backend/
|   |-- src/main/java/
|   |-- src/main/resources/db/migration/
|   |-- src/test/
|   |-- Dockerfile
|   |-- pom.xml
|
|-- frontend/
|   |-- src/
|   |   |-- features/
|   |   |   |-- admin/
|   |   |   |-- auth/
|   |   |   |-- defects/
|   |   |   |-- projects/
|   |   |   |-- releases/
|   |   |   |-- tester/
|   |   |-- services/
|   |-- Dockerfile
|   |-- nginx.conf
|   |-- package.json
|
|-- docs/
|   |-- screenshots/
|   |-- LOCAL_DEPLOYMENT.md
|
|-- scripts/
|   |-- portfolio.sh
|   |-- validate-local-deployment.sh
|
|-- .github/workflows/ci.yml
|-- docker-compose.yml
|-- docker-compose.deploy.yml
|-- docker-compose.portfolio.yml
|-- docker-compose.production.yml
|-- README.md
```

## Prerequisites

For the verified Docker deployment:

- Docker Desktop (or compatible Docker Engine with Compose)
- Git
- A private `deploy/.env` with deployment credentials
- Existing portfolio PostgreSQL database, or a private backup to restore

Docker builds the Java and React applications, so a separate local Java/Node
installation is not required to run the containerized images.

For development without the application containers, use Java 21, Node.js 22,
and the Maven wrapper.

## Running with Docker

The Docker deployment includes:

1. PostgreSQL 16
2. Spring Boot backend
3. React frontend served by Nginx

### Configure Environment Variables

The local deployment uses a **Git-ignored** `deploy/.env` file with:

```dotenv
DEPLOY_DB_PASSWORD=YOUR_EXISTING_DATABASE_PASSWORD
DEPLOY_JWT_SECRET=YOUR_EXISTING_BASE_DOCKER_JWT_SECRET
DEPLOY_PORTFOLIO_JWT_SECRET=YOUR_EXISTING_PORTFOLIO_JWT_SECRET
```

The JWT secrets must be Base64-encoded random values containing at least
32 bytes of key material. Do not commit secrets or replace credentials
for an existing PostgreSQL volume.

A fresh clone does **not** contain the imported portfolio data or any passwords.
Initialize the database or restore a private, verified archive before expecting
the existing demo users, projects, defects, and releases to appear.

### Start the Application (Local Docker)

Use **both** Compose configurations. The portfolio override selects the
`devtrack_portfolio_db` database and its separate JWT signing key.

```bash
./scripts/portfolio.sh start
```

Equivalent Compose command:

```bash
docker compose \
  --env-file deploy/.env \
  -f docker-compose.deploy.yml \
  -f docker-compose.portfolio.yml \
  -p devtrack-isolated \
  up -d --wait
```

Check status:

```bash
./scripts/portfolio.sh status
```

### Application URLs

| Service | Local Address |
|---|---|
| React + Nginx | http://127.0.0.1:5175 |
| Spring Boot API | Internal Docker port `8083`, routed through Nginx |
| PostgreSQL | Internal Docker port `5432` |
| Actuator health | Internal only; blocked from public Nginx routes |

### Verify Container Health

```bash
./scripts/portfolio.sh validate
```

The validation confirms PostgreSQL and backend health, the selected database,
imported record counts, frontend responses, API authentication enforcement,
Actuator restrictions, and Git exclusion of private credentials.

### Stop Containers

```bash
./scripts/portfolio.sh stop
```

This stops the containers and **preserves the PostgreSQL volume**. Do not run
`docker compose down -v` unless you intentionally want to delete persistent data.

## Running in Development Mode

The separate development environment uses:

| Service | Local Address |
|---|---|
| React / Vite | http://localhost:5174 |
| Spring Boot | http://localhost:8083 |
| PostgreSQL | localhost:5434 |

Run `docker compose up -d postgres` with the development database credentials,
then start the backend with the Maven wrapper and frontend with `npm run dev`.
The development database is separate from `devtrack_portfolio_db`.

## API Overview

### Authentication and Users

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/api/auth/register` | Register a user |
| POST | `/api/auth/login` | Authenticate and issue a JWT |
| GET | `/api/users/me` | Authenticated user profile |
| GET | `/api/admin/users` | Administrator user directory |
| PATCH | `/api/admin/users/{userId}/role` | Change a permitted user role |
| PATCH | `/api/admin/users/{userId}/status` | Enable or disable an account |
| GET | `/api/admin/audit-logs` | Administrator audit history |

### Projects and Defects

| Method | Endpoint | Purpose |
|---|---|---|
| GET / POST | `/api/projects` | List or create projects |
| GET / PUT | `/api/projects/{projectId}` | Read or update a project |
| GET / POST | `/api/projects/{projectId}/members` | List or assign project members |
| GET / POST | `/api/projects/{projectId}/defects` | List or create defects |
| PUT | `/api/projects/{projectId}/defects/{defectId}/assignee` | Assign a developer |
| PATCH | `/api/projects/{projectId}/defects/{defectId}/status` | Transition a defect |
| GET | `/api/projects/{projectId}/defects/{defectId}/activities` | Defect activity history |
| GET / POST | `/api/projects/{projectId}/defects/{defectId}/comments` | Defect discussion |

### Release Management

| Method | Endpoint | Purpose |
|---|---|---|
| GET / POST | `/api/projects/{projectId}/releases` | List or create releases |
| GET / PUT | `/api/projects/{projectId}/releases/{releaseId}` | Read or edit a release |
| PATCH | `/api/projects/{projectId}/releases/{releaseId}/status` | Change lifecycle status |
| GET / POST | `/api/projects/{projectId}/releases/{releaseId}/defects` | List or link defects |
| GET | `/api/projects/{projectId}/releases/{releaseId}/readiness` | Release readiness and quality gate |
| GET | `/api/projects/{projectId}/releases/{releaseId}/readiness/blockers` | Blocking defects |
| GET | `/api/dashboard/stats` | Workspace statistics |

Protected endpoints require a valid JWT and appropriate role or membership.

## Database Management

DevTrack uses PostgreSQL and Flyway migrations. Hibernate validates the
migrated schema with `spring.jpa.hibernate.ddl-auto=validate`.

The portfolio deployment uses the `devtrack_portfolio_db` database inside
the isolated PostgreSQL container. A different database,
`devtrack_container_db`, preserves the earlier administrator-only setup.

The previously imported portfolio dataset was verified with:

| Data | Records |
|---|---:|
| Users | 4 |
| Projects | 3 |
| Defects | 4 |
| Releases | 5 |

Backups are stored **outside Git**. Custom-format `pg_dump` archives were
validated with `pg_restore`, including a successful restore into a separate
PostgreSQL 16 instance. See [Local Deployment Guide](docs/LOCAL_DEPLOYMENT.md).

## Authentication Security

The backend includes:

- Stateless JWT authentication and issuer validation
- BCrypt password verification
- Database-backed enabled-account checks
- Role-based endpoint access control
- Project membership and role checks in application services
- Protected administrator accounts and restricted role assignment
- Defect and release transition validation
- Local-only Nginx port binding (`127.0.0.1:5175`)
- Nginx blocking of external `/actuator/` access
- Private database and JWT credentials excluded from Git

Public internet deployment would require additional controls, including
HTTPS, rate limiting, secure bootstrap and registration policy, monitoring,
and operational secret management.

## Testing

### Backend Tests

```bash
cd backend

DEVTRACK_TEST_PM_PASSWORD='YOUR_LOCAL_TEST_PM_PASSWORD' \
DEVTRACK_TEST_DEV_PASSWORD='YOUR_LOCAL_TEST_DEV_PASSWORD' \
./mvnw clean test
```

Integration tests require an available development or CI PostgreSQL database
with the corresponding fixtures and credentials. The GitHub Actions workflow
provisions its own PostgreSQL integration-test environment.

Last locally verified result (6 December 2026):

```text
Tests run: 694
Failures: 0
Errors: 0
Skipped: 0

BUILD SUCCESS
```

### Frontend Checks

```bash
cd frontend
npm ci
npm run lint
npm run build
```

### Manual End-to-End and Security Checks

Verified using the local application and Docker deployment:

- Administrator login, user directory, and protected accounts
- Project creation, project editing, and membership assignment
- Project Manager assigning a defect to a Developer
- Developer moving an assigned defect through work and resolution
- Defect activity audit trail and threaded comments
- Tester verification workflow
- Linking a verified defect to a release
- Release readiness with zero blocking defects and a passing quality gate
- Release lifecycle transitions through `RELEASED`
- Local Docker administrator login and JWT issuer verification
- PostgreSQL backup inspection and actual restore testing
- Frontend `200`, unauthenticated API `401`, and blocked Actuator `404`

These are manually confirmed workflows, not a substitute for a dedicated
automated browser end-to-end suite or external security assessment.

## Continuous Integration

DevTrack includes `.github/workflows/ci.yml` for pushes and pull requests
targeting `main`.

The workflow checks:

- Java 21 compilation and Spring Boot tests
- PostgreSQL 16 integration tests
- Frontend ESLint
- TypeScript compilation
- Vite production build

GitHub Actions:

https://github.com/shandy05/devtrack/actions

## Deployment Notes

The verified release is **local-only and free**, using Docker Compose on a
Mac or another Docker-capable machine. The GitHub repository contains source
code, Compose files, tests, documentation, and these screenshots, but **not**
the private PostgreSQL records, backups, or credentials.

An optional Caddy / Compose configuration exists for future public hosting,
but the current application is not hosted on a public domain.

## Future Improvements

- Public HTTPS deployment and hosted portfolio demo
- Automated browser end-to-end tests
- Authentication rate limiting and hardened registration policy
- Pagination, search, and performance tuning
- Additional reporting and analytics
- Production monitoring, alerting, and backup automation

## Repository

GitHub:

https://github.com/shandy05/devtrack

## Project Status

DevTrack's core Admin, Project Manager, Developer, and Tester workflows are
implemented and have been exercised in local testing. The backend test suite
(694 passing tests), frontend build, container health checks, portfolio-data
restore, and major manual release workflow have been verified.

The portfolio release is **complete for its intended local deployment scope**.
Public cloud hosting is not part of this release.

## Application Screenshots

These are screenshots of the actual DevTrack application from the local
end-to-end walkthrough; they are not generated interface mockups.

### Admin User Management

![DevTrack Admin User Management](docs/screenshots/admin-user-management.png)

### Project Manager Dashboard

![DevTrack Project Manager Dashboard](docs/screenshots/project-manager-dashboard.png)

### Project Members

![DevTrack Project Members](docs/screenshots/project-members.png)

### Developer Defect Workflow & Activity History

![DevTrack Defect Workflow and Comments](docs/screenshots/defect-workflow.png)

### Release Readiness & Quality Gate

![DevTrack Release Readiness](docs/screenshots/release-readiness.png)

### Release Lifecycle — Finalized

![DevTrack Released Status](docs/screenshots/release-finalized.png)
