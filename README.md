# DevTrack
### Defect & Release Management Platform

DevTrack is a Java full-stack application for managing
software projects, defects, development teams, testing,
and release readiness.

## Technology Stack

| Layer | Technology |
|---|---|
| Backend | Java 21, Spring Boot 4.2 |
| Frontend | React, TypeScript, Vite |
| Database | PostgreSQL 16 |
| Authentication | Spring Security, JWT |
| Authorization | Role-based access control |
| Database migrations | Flyway |
| Deployment | Docker Compose, Nginx |
| CI | GitHub Actions |

## Features

- User authentication and role-based permissions
- Administrator dashboard and audit history
- Project creation and management
- Project membership management
- Defect creation and assignment
- Defect lifecycle and activity history
- Developer and tester workflows
- Defect comments
- Release management
- Release readiness and quality gates
- Persistent PostgreSQL storage

## Roles

ADMIN, PROJECT_MANAGER, DEVELOPER, TESTER

## Release Lifecycle

DRAFT -> PLANNED -> IN_PROGRESS -> RELEASED

## Architecture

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

## Free Local Deployment

DevTrack uses Docker Compose on a local computer.

Application URL:

http://localhost:5175

The portfolio deployment uses two Compose files:

- docker-compose.deploy.yml
- docker-compose.portfolio.yml

It connects to the PostgreSQL database:

devtrack_portfolio_db

### Start

    ./scripts/portfolio.sh start

### Stop

    ./scripts/portfolio.sh stop

### Check status

    ./scripts/portfolio.sh status

### Validate

    ./scripts/portfolio.sh validate

An existing deployment requires the private deploy/.env
file, built Docker images, and the portfolio database.

A fresh clone requires database initialization or
restoration. Demo data is not included in Git.

See [Local Deployment Guide](docs/LOCAL_DEPLOYMENT.md).

## Portfolio Dataset

The validated local portfolio database contains:

| Data | Records |
|---|---:|
| Users | 4 |
| Projects | 3 |
| Defects | 4 |
| Releases | 5 |

These records were restored from the development
database and are not stored in this repository.

## Testing

- 694 backend tests passed
- Frontend lint and production build verified
- Main application workflow manually tested
- JWT authentication verified
- PostgreSQL backup and restore verified
- Docker container health checks verified

## Security

- JWT-based authentication
- Protected REST endpoints
- Role and project membership authorization
- Password hashing
- Database not exposed publicly
- Actuator restricted by Nginx
- Private environment files excluded from Git
- Separate JWT signing key for portfolio deployment

## Deployment Status

Local Docker deployment: Verified

Public cloud hosting: Not enabled

Hosting subscription cost: None

## Repository

https://github.com/shandy05/devtrack
