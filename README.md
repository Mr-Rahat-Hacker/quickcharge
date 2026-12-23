# QuickCharge — Peer-to-Peer EV Charging Marketplace

**Founder:** Rahat Jamal Beldar  
**Initial Market:** Pune, Maharashtra, India  
**Stack:** Angular 20 · Java 21 · Spring Boot 3.5.16 · PostgreSQL 16 + PostGIS · Flyway · Redis · MinIO · Eclipse Mosquitto MQTT · Docker Compose

> **No Firebase / Supabase / BaaS used anywhere.** PostgreSQL 16 + PostGIS is the single source of truth.  
> **Development Mode Safety:** Local development uses simulated MQTT virtual EV chargers and a Mock Payment Gateway. No real money, real payment credentials, or real electrical hardware are used.

## Architecture Overview

```
quickcharge/
├── frontend/               # Angular 20 (Standalone, Signals, Tailwind, Leaflet, ECharts, PWA)
├── backend/                # Java 21 + Spring Boot 3.5.16 Modular Monolith + Flyway + MQTT + OpenPDF
├── device-simulator/       # Python FastAPI + Paho MQTT + SQLite Offline Queue Virtual Charger
├── infrastructure/
│   ├── nginx/              # Reverse proxy configuration
│   ├── mqtt/               # Eclipse Mosquitto config
│   └── postgres/           # PostGIS + pgcrypto + btree_gist initialization
├── docs/
│   ├── architecture/
│   ├── database/           # Mermaid ER Diagram
│   ├── api/                # REST API overview
│   └── user-guides/
├── tests/e2e/              # End-to-end verification script
├── .devcontainer/          # GitHub Codespaces configuration
├── docker-compose.yml
├── .env.example
└── DEVELOPMENT_STATUS.md
```

## Quick Start (Docker Compose)

```bash
cp .env.example .env
docker compose up --build
```

Default ports (configurable in `.env`):
- **Frontend Web App:** `http://localhost:4200`
- **Backend API:** `http://localhost:8080/api/v1`
- **OpenAPI / Swagger UI:** `http://localhost:8080/swagger-ui.html`
- **Virtual IoT Device Simulator:** `http://localhost:8095`
- **PostgreSQL 16 + PostGIS:** `localhost:5432`
- **Redis 7:** `localhost:6379`
- **Eclipse Mosquitto MQTT:** `localhost:1883` (WS `9002`)
- **MinIO API / Console:** `localhost:9000` / `localhost:9001`

## Development Demo Accounts (`dev` profile only)

All seeded accounts authenticate through real Spring Security BCrypt + JWT + HttpOnly refresh cookie rotation.  
**Password for all demo accounts:** `QuickCharge@2026`

| Role | Email | Default Portal |
|---|---|---|
| Super Admin | `superadmin@quickcharge.in` | `/admin/dashboard` |
| Operations Admin | `admin@quickcharge.in` | `/admin/dashboard` |
| Field Verifier | `verifier@quickcharge.in` | `/field/inspections` |
| Technician | `technician@quickcharge.in` | `/field/inspections` |
| Finance Executive | `finance@quickcharge.in` | `/admin/transactions` |
| Support Executive | `support@quickcharge.in` | `/admin/dashboard` |
| EV Driver | `driver@quickcharge.in` | `/driver/dashboard` |
| Charging Host | `host@quickcharge.in` | `/host/dashboard` |

## Seeded Pune / Maharashtra Dataset (`V100__dev_seed_data.sql`)

- 50 EV drivers + 20 charging hosts + 6 staff role accounts
- 40 charging stations across Pune, Pimpri, Chinchwad, Akurdi, Nigdi, Hinjawadi, Wakad, Baner, Kharadi, Chakan, Talegaon, Lonavala, Rural Pune, Pune–Mumbai Highway & Pune–Nashik Highway
- 60 charging ports & 40 virtual devices (including 5 offline & 2 faulted devices)
- 15 Indian EV models (2W, 3W, Cars, Commercial) & 7 connector standards
- 100 bookings, 75 completed charging sessions, 75 payments, invoices, ledger entries & host earnings
- 10 pending host applications, 5 field inspection requests, 5 support tickets, 3 disputes, 2 anomaly alerts
