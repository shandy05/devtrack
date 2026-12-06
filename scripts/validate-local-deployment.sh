#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")/.."

COMPOSE=(
  docker compose
  --env-file deploy/.env
  -f docker-compose.deploy.yml
  -p devtrack-isolated
)

echo "======================================"
echo " DEVTRACK FINAL DEPLOYMENT VALIDATION"
echo "======================================"

echo ""
echo "1. Checking Docker configuration..."

"${COMPOSE[@]}" config --quiet
echo "PASS: Docker Compose configuration"

echo ""
echo "2. Checking container health..."

for service in postgres backend; do
  container=$("${COMPOSE[@]}" ps -q "$service")

  if [ -z "$container" ]; then
    echo "FAIL: $service container missing"
    exit 1
  fi

  health=$(docker inspect \
    --format '{{.State.Health.Status}}' "$container")

  if [ "$health" != "healthy" ]; then
    echo "FAIL: $service is $health"
    exit 1
  fi

  echo "PASS: $service healthy"
done

frontend=$("${COMPOSE[@]}" ps -q frontend)

if [ -z "$frontend" ] || \
   [ "$(docker inspect --format '{{.State.Running}}' "$frontend")" != "true" ]; then
  echo "FAIL: Frontend not running"
  exit 1
fi

echo "PASS: frontend running"

echo ""
echo "3. Checking HTTP endpoints..."

check_http() {
  name="$1"
  path="$2"
  expected="$3"

  actual=$(curl --silent \
    --output /dev/null \
    --max-time 10 \
    --write-out '%{http_code}' \
    "http://127.0.0.1:5175${path}") || {
      echo "FAIL: $name connection error"
      exit 1
    }

  if [ "$actual" != "$expected" ]; then
    echo "FAIL: $name expected $expected, got $actual"
    exit 1
  fi

  echo "PASS: $name HTTP $actual"
}

check_http "Frontend" "/" 200
check_http "Login page" "/login" 200
check_http "Protected API" "/api/users/me" 401
check_http "Blocked Actuator" "/actuator/health" 404

echo ""
echo "4. Checking administrator account..."

admin_count=$("${COMPOSE[@]}" exec -T postgres \
  psql -X -A -t \
  -U devtrack_app \
  -d devtrack_container_db \
  -c "SELECT COUNT(*) FROM app_users WHERE role='ADMIN' AND enabled=TRUE;")

if ! [[ "$admin_count" =~ ^[0-9]+$ ]] || [ "$admin_count" -lt 1 ]; then
  echo "FAIL: No active administrator found"
  exit 1
fi

echo "PASS: Administrator account exists"

echo ""
echo "5. Checking credential protection..."

if ! git check-ignore -q deploy/.env; then
  echo "FAIL: deploy/.env is not ignored by Git"
  exit 1
fi

if git ls-files --error-unmatch deploy/.env >/dev/null 2>&1; then
  echo "FAIL: deploy/.env is tracked by Git"
  exit 1
fi

echo "PASS: Credentials protected from Git"

echo ""
echo "======================================"
echo " ALL DEVTRACK LOCAL DEPLOYMENT CHECKS PASSED"
echo "======================================"
