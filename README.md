# Slice 🍕 – pizza delivery microservices demo

Order a pizza and watch it move through payment, kitchen and delivery in real time.
Spring Boot 4 · RabbitMQ · Keycloak · PostgreSQL · OpenTelemetry/Grafana · React + Tailwind.

Architecture and decisions: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)

## Quick start

```bash
docker compose up --build
```

The first build downloads all dependencies and takes a few minutes. When everything is healthy
(`docker compose ps`), open:

| URL | What | Login |
|---|---|---|
| http://localhost:8080 | **The app** | see demo users below |
| http://localhost:8180 | Keycloak admin console | `admin` / `admin` |
| http://localhost:15672 | RabbitMQ management | `pizza` / `pizza` |
| http://localhost:3000 | Grafana (traces, metrics) | anonymous |

**Demo users** (realm `pizza`, all with password `pizza`):

| User | Roles |
|---|---|
| `anna`, `ben` | customer |
| `chef` | customer, kitchen |
| `admin` | customer, kitchen, admin |

All credentials in this repository are demo credentials for local use only.

## Status

| Milestone | |
|---|---|
| M1 Foundation: gateway (BFF + Keycloak login), catalog, frontend shell | ✅ |
| M2 Ordering core: order, kitchen, notification (SSE), checkout, live tracking | next |
| M3 Payment and compensation | |
| M4 Delivery and live map | |
| M5 Ops panel and observability | |

## Development

```bash
docker compose up -d postgres rabbitmq keycloak lgtm   # infrastructure only
./mvnw -pl services/catalog spring-boot:run           # each service in its own terminal / IDE
./mvnw -pl services/gateway spring-boot:run
cd frontend && npm install && npm run dev             # http://localhost:5173
```

Service configs default to `localhost`, and Compose overrides them with environment variables.
Tests use Testcontainers, so Docker must be running: `./mvnw verify`.

## Things to try

- Switch the language (DE/EN). The Keycloak login page follows the app language.
- Log in as `anna` and look at the traces in Grafana → Explore → Tempo: one request spans gateway → catalog.
- `docker compose stop catalog`: the menu shows a friendly error. Run `docker compose start catalog`,
  then press *Try again*.
