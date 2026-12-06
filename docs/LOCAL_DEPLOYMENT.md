# DevTrack Local Deployment Guide

## 1. Prerequisites

- Docker Desktop
- Git
- Available local port 5175

Docker builds the Java and React applications,
so a local Java or Node installation is not required
for the containerized deployment.

## 2. Clone the Repository

    git clone https://github.com/shandy05/devtrack.git
    cd devtrack

## 3. Configure Environment

Create a private environment file:

    mkdir -p deploy

    umask 077

    printf 'DEPLOY_DB_PASSWORD=%s\n' \
      "$(openssl rand -hex 32)" > deploy/.env

    printf 'DEPLOY_JWT_SECRET=%s\n' \
      "$(openssl rand -base64 48 | tr -d '\n')" \
      >> deploy/.env

Run these commands only for a new installation.

Do not overwrite existing credentials when reusing
an established database.

Do not commit deploy/.env to Git.

## 4. Build Docker Images

    docker build \
      -t devtrack-backend:local ./backend

    docker build \
      -t devtrack-frontend:local ./frontend

## 5. Start DevTrack

    docker compose \
      --env-file deploy/.env \
      -f docker-compose.deploy.yml \
      -p devtrack-isolated \
      up -d

## 6. Access the Application

Open:

http://localhost:5175

A fresh installation requires an initial administrator
account to be provisioned securely.

Public registration creates a developer account
and cannot assign administrator privileges.

## 7. Check Container Status

    docker compose \
      --env-file deploy/.env \
      -f docker-compose.deploy.yml \
      -p devtrack-isolated \
      ps

Expected:

- postgres: healthy
- backend: healthy
- frontend: running

## 8. Run Validation

    ./scripts/validate-local-deployment.sh

Expected:

    ALL DEVTRACK LOCAL DEPLOYMENT CHECKS PASSED

The validation checks Docker services, HTTP endpoints,
administrator presence and credential protection.

## 9. Stop DevTrack

    docker compose \
      --env-file deploy/.env \
      -f docker-compose.deploy.yml \
      -p devtrack-isolated \
      down

This preserves the database volume.

WARNING: Do not use down -v unless intentionally
deleting persistent database data.

## 10. View Backend Logs

    docker compose \
      --env-file deploy/.env \
      -f docker-compose.deploy.yml \
      -p devtrack-isolated \
      logs --tail=100 backend

## 11. Database Backup

Create a private backup folder:

    mkdir -p "$HOME/devtrack-backups"
    chmod 700 "$HOME/devtrack-backups"

Create a backup:

    umask 077

    docker compose \
      --env-file deploy/.env \
      -f docker-compose.deploy.yml \
      -p devtrack-isolated \
      exec -T postgres \
      pg_dump -U devtrack_app \
      -d devtrack_container_db -Fc \
      > "$HOME/devtrack-backups/devtrack-backup.dump"

Backups should be stored outside the Git repository.

A recovery test using a separate PostgreSQL 16
container has been completed successfully.

## 12. Port Configuration

Development frontend: 5174
Development backend: 8083
Development PostgreSQL: 5434

Docker deployment frontend: 5175
Docker backend: Internal 8083
Docker PostgreSQL: Internal 5432

The databases use separate persistent volumes.

## 13. Security Notes

- JWT is required for authenticated API requests.
- PostgreSQL is not publicly exposed.
- Internal Actuator endpoints are blocked by Nginx.
- Deployment credentials must remain private.
- The frontend binds to 127.0.0.1 only.
- The application does not require paid cloud hosting.

Public deployment requires additional security
hardening and HTTPS configuration.

## 14. Verified Results

- Backend: 694 tests passed
- PostgreSQL: Healthy
- Backend: Healthy
- Frontend: HTTP 200
- Protected API: HTTP 401 without authentication
- Public Actuator: HTTP 404
- Administrator login: Verified
- JWT issuer: Verified
- Database restore: Verified
