#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."

if [ ! -f .env ]; then
  cp .env.example .env
  echo "Created .env from .env.example"
fi

# Detect if port 80 is unavailable or running unprivileged in Cloud Shell/Codespaces
if grep -q '^NGINX_PORT=80$' .env 2>/dev/null && [ "$(id -u)" -ne 0 ]; then
  echo "Tip: If port 80 is restricted in your environment, set NGINX_PORT=8088 in .env or open port 4200 directly."
fi

echo "Starting QuickCharge full stack via Docker Compose..."
docker compose up -d --build

echo ""
echo "QuickCharge services starting!"
echo "  - Web App (Single-Port Entry): http://localhost:4200"
echo "  - Backend API:                 http://localhost:8080/api/v1"
echo "  - Swagger UI:                  http://localhost:8080/swagger-ui.html"
echo "  - IoT Device Simulator:        http://localhost:8095"
echo "  - MinIO Console:               http://localhost:9001"
echo ""
echo "Demo Login (Password: QuickCharge@2026):"
echo "  Admin ERP:      admin@quickcharge.in"
echo "  EV Driver:      driver@quickcharge.in"
echo "  Charging Host:  host@quickcharge.in"
echo "  Field Verifier: verifier@quickcharge.in"
