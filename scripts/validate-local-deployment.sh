#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")/.."

COMPOSE=(
  docker compose
  --env-file deploy/.env
  -f docker-compose.deploy.yml
  -f docker-compose.portfolio.yml
  -p devtrack-isolated
)

EXPECTED_DB="devtrack_portfolio_db"

echo "======================================"
echo " DEVTRACK PORTFOLIO DEPLOYMENT CHECK"
echo "======================================"

echo ""
echo "1. Docker configuration"

"${COMPOSE[@]}" config --quiet
echo "PASS: Docker Compose configuration"

echo ""
echo "2. Container health"

for service in postgres backend; do
  container=$("${COMPOSE[@]}" ps -q "$service")

  if [ -z "$container" ]; then
    echo "FAIL: $service container missing"
    exit 1
  fi

  health=$(docker inspect \
    --format '{{.State.Health.Status}}' "$container")

  if [ "$health" != "healthy" ]; then
    echo "FAIL: $service status: $health"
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

echo "PASS: Frontend running"

echo ""
echo "3. Portfolio database connection"

backend=$("${COMPOSE[@]}" ps -q backend)

database_url=$(docker inspect "$backend" \
  --format '{{range .Config.Env}}{{println .}}{{end}}' \
  | grep '^SPRING_DATASOURCE_URL=' || true)

expected_url="SPRING_DATASOURCE_URL=jdbc:postgresql://postgres:5432/${EXPECTED_DB}"

if [ "$database_url" != "$expected_url" ]; then
  echo "FAIL: Backend connected to unexpected database"
  exit 1
fi

echo "PASS: Connected to $EXPECTED_DB"

echo ""
echo "4. Imported database records"

counts=$("${COMPOSE[@]}" exec -T postgres \
  psql -X -A -t \
  -U devtrack_app \
  -d "$EXPECTED_DB" \
  -c "
  SELECT
    (SELECT COUNT(*) FROM app_users),
    (SELECT COUNT(*) FROM projects),
    (SELECT COUNT(*) FROM defects),
    (SELECT COUNT(*) FROM project_releases);
  ")

IFS='|' read -r users projects defects releases <<< "$counts"

for value in "$users" "$projects" "$defects" "$releases"; do
  if ! [[ "$value" =~ ^[0-9]+$ ]]; then
    echo "FAIL: Invalid database count"
    exit 1
  fi
done

echo "Users: $users"
echo "Projects: $projects"
echo "Defects: $defects"
echo "Releases: $releases"

if (( users < 4 || projects < 3 || defects < 4 || releases < 5 )); then
  echo "FAIL: Portfolio records below imported baseline"
  exit 1
fi

echo "PASS: Original portfolio data present"

echo ""
echo "5. HTTP checks"

check_http() {
  label="$1"
  path="$2"
  expected="$3"

  actual=$(curl --silent \
    --output /dev/null \
    --max-time 10 \
    --write-out '%{http_code}' \
    "http://127.0.0.1:5175${path}") || {
      echo "FAIL: $label connection error"
      exit 1
    }

  if [ "$actual" != "$expected" ]; then
    echo "FAIL: $label expected $expected, got $actual"
    exit 1
  fi

  echo "PASS: $label HTTP $actual"
}

check_http "Frontend" "/" 200
check_http "Login page" "/login" 200
check_http "Protected API" "/api/users/me" 401
check_http "Actuator restricted" "/actuator/health" 404

echo ""
echo "6. Credential protection"

if ! git check-ignore -q deploy/.env; then
  echo "FAIL: Deployment credentials not ignored"
  exit 1
fi

if git ls-files --error-unmatch deploy/.env >/dev/null 2>&1; then
  echo "FAIL: Deployment credentials tracked by Git"
  exit 1
fi

echo "PASS: Credentials excluded from Git"

echo ""
echo "======================================"
echo " ALL DEVTRACK PORTFOLIO CHECKS PASSED"
echo "======================================"
