# DevTrack — Local Deployment Guide

## 1. Overview

DevTrack runs locally using:

- PostgreSQL 16
- Java 21 / Spring Boot
- React / Nginx
- Docker Compose

Application:

http://localhost:5175

The application binds to 127.0.0.1 and is not
publicly hosted.

## 2. Required Files

Deployment configuration:

- docker-compose.deploy.yml
- docker-compose.portfolio.yml

Private credentials:

- deploy/.env

The environment file must provide:

- DEPLOY_DB_PASSWORD
- DEPLOY_JWT_SECRET
- DEPLOY_PORTFOLIO_JWT_SECRET

All secrets must remain outside Git.

Do not overwrite credentials for an existing database.

For a fresh installation, create unique random
credentials before starting the deployment.

## 3. Database Configuration

The deployment has two PostgreSQL databases:

devtrack_container_db
  Original isolated Docker database

devtrack_portfolio_db
  Restored development project data

The portfolio database contains the original
development users, projects, defects and releases.

The administrator created in devtrack_container_db
is separate and is not automatically present in
devtrack_portfolio_db.

Existing development account passwords are retained
through their imported password hashes.

## 4. Build Docker Images

From the repository root:

    docker build \
      -t devtrack-backend:local ./backend

    docker build \
      -t devtrack-frontend:local ./frontend

## 5. Start the Portfolio Application

    ./scripts/portfolio.sh start

This command uses both Docker Compose files.

Do not start the portfolio deployment using only
docker-compose.deploy.yml, because that configuration
selects the original isolated Docker database.

## 6. Open DevTrack

URL:

http://localhost:5175

Sign in using an account that exists in the
portfolio database.

Do not assume the original isolated Docker
administrator account exists in this database.

## 7. Check Container Status

    ./scripts/portfolio.sh status

Expected:

postgres: healthy
backend: healthy
frontend: running

## 8. Validate the Deployment

    ./scripts/portfolio.sh validate

Expected:

ALL DEVTRACK PORTFOLIO CHECKS PASSED

The validation checks:

- Docker configuration
- PostgreSQL and Spring Boot health
- Frontend availability
- Correct portfolio database connection
- Imported record counts
- Protected API behavior
- Actuator restrictions
- Git protection of deployment credentials

The dataset counts are a baseline for this
particular restored portfolio installation.

## 9. Stop DevTrack

    ./scripts/portfolio.sh stop

This stops the containers while preserving
PostgreSQL's persistent volume.

Never use docker compose down -v unless you
intend to delete the persistent database volume.

## 10. View Logs

    ./scripts/portfolio.sh logs

## 11. Back Up the Portfolio Database

From the repository root:

    mkdir -p "$HOME/devtrack-backups"
    chmod 700 "$HOME/devtrack-backups"
    umask 077

    docker compose \
      --env-file deploy/.env \
      -f docker-compose.deploy.yml \
      -f docker-compose.portfolio.yml \
      -p devtrack-isolated \
      exec -T postgres \
      pg_dump \
      -U devtrack_app \
      -d devtrack_portfolio_db \
      -Fc \
      > "$HOME/devtrack-backups/devtrack-portfolio.dump"

This saves a custom-format PostgreSQL archive.

Keep backups private and outside the repository.
Test restoration periodically.

## 12. Restore on Another Installation

A GitHub clone does not include the portfolio data.

First configure Docker credentials and start the
PostgreSQL service.

Create an empty database named:

devtrack_portfolio_db

Then restore a verified PostgreSQL archive into
that empty database with pg_restore.

Do not restore into an already populated database
without a separate recovery plan.

After restoration, start the application using
both Compose files.

## 13. Ports

Development frontend: 5174
Development backend: 8083
Development PostgreSQL: 5434

Docker frontend: 5175
Docker backend: Internal 8083
Docker PostgreSQL: Internal 5432

## 14. Security

- Database ports are not exposed publicly.
- JWT authentication protects application APIs.
- Nginx blocks public access to Actuator.
- Portfolio JWT signing credentials are separate.
- Secrets are stored in ignored environment files.
- The frontend is bound to localhost.

This configuration is intended for local development
and portfolio demonstrations.

Public exposure requires additional security work.

## 15. Verified Baseline

Backend tests: 694 passed

Imported data:
- Users: 4
- Projects: 3
- Defects: 4
- Releases: 5

Docker health: Passed
JWT verification: Passed
API security checks: Passed
Database restore test: Passed
