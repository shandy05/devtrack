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

case "${1:-}" in
  start)
    "${COMPOSE[@]}" up -d --wait
    ;;
  stop)
    "${COMPOSE[@]}" down
    ;;
  status)
    "${COMPOSE[@]}" ps
    ;;
  logs)
    "${COMPOSE[@]}" logs --tail=100 backend
    ;;
  validate)
    ./scripts/validate-local-deployment.sh
    ;;
  *)
    echo "Usage: $0 {start|stop|status|logs|validate}"
    exit 1
    ;;
esac
