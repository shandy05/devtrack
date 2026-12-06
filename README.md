# DevTrack

### Defect and Release Management Platform

DevTrack is a full-stack software project management
application built using Java, Spring Boot, React,
TypeScript and PostgreSQL.

It helps development teams track defects, manage
project members, coordinate testing and control
software releases.

## Technology Stack

| Layer | Technology |
|---|---|
| Backend | Java 21, Spring Boot 4.2 |
| Frontend | React, TypeScript, Vite |
| Database | PostgreSQL 16 |
| Security | Spring Security, JWT, RBAC |
| Migrations | Flyway |
| Containers | Docker, Docker Compose |
| Web Server | Nginx |
| CI/CD | GitHub Actions |

## Main Features

- JWT authentication
- Role-based access control
- Administrator dashboard
- User management and audit history
- Project creation and management
- Project membership management
- Defect creation and assignment
- Defect lifecycle tracking
- Developer and tester workflows
- Defect comments and activity history
- Release creation and management
- Release readiness quality gates
- Release lifecycle transitions
- PostgreSQL persistence
- Docker health checks

## User Roles

1. ADMIN
2. PROJECT_MANAGER
3. DEVELOPER
4. TESTER

## Release Lifecycle

DRAFT -> PLANNED -> IN_PROGRESS -> RELEASED

Release finalization is restricted by quality-gate
checks and blocking defects.

## Project Architecture

Browser
   |
   v
React + Nginx
   |
   v
Spring Boot REST API
   |
   v
PostgreSQL 16

All services run in Docker containers.

## Local Deployment

DevTrack runs locally using Docker Compose.

Application:

http://localhost:5175

Start:

    docker compose --env-file deploy/.env \
      -f docker-compose.deploy.yml \
      -p devtrack-isolated up -d

Stop:

    docker compose --env-file deploy/.env \
      -f docker-compose.deploy.yml \
      -p devtrack-isolated down

The application is accessible locally, not through
a public internet URL.

For full instructions:

[Local Deployment Guide](docs/LOCAL_DEPLOYMENT.md)

## Testing

Backend:

- 694 tests passed
- 0 failures
- 0 errors

Additional verification:

- Main end-to-end workflow tested
- Frontend production build verified
- GitHub Actions CI configured
- Docker health checks passed
- JWT authentication verified
- PostgreSQL backup and restore tested

## Final Deployment Validation

Run:

    ./scripts/validate-local-deployment.sh

Expected:

    ALL DEVTRACK LOCAL DEPLOYMENT CHECKS PASSED

## Repository Structure

backend/                  Spring Boot backend
frontend/                 React frontend
deploy/                   Deployment configuration
docs/                     Documentation
scripts/                  Validation scripts
docker-compose.yml        Development database
docker-compose.deploy.yml Local Docker deployment
docker-compose.production.yml Optional cloud configuration
.github/workflows/        GitHub Actions CI

## Security

DevTrack includes JWT authentication, authorization,
password hashing, protected API endpoints, and
local-only Docker port bindings.

Credentials are stored outside Git using environment
files.

The local deployment is intended for development,
demonstration and portfolio use.

## Repository

https://github.com/shandy05/devtrack

## Deployment Status

Local Docker deployment: Verified

Public cloud hosting: Not enabled
