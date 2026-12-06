# Slice 🍕 – a pizza delivery microservices demo

[![CI](https://github.com/wbauer-dev/slice-pizza-microservices/actions/workflows/ci.yml/badge.svg)](https://github.com/wbauer-dev/slice-pizza-microservices/actions/workflows/ci.yml)
[![End-to-end](https://github.com/wbauer-dev/slice-pizza-microservices/actions/workflows/e2e.yml/badge.svg)](https://github.com/wbauer-dev/slice-pizza-microservices/actions/workflows/e2e.yml)
[![License: Apache 2.0](https://img.shields.io/badge/license-Apache%202.0-blue.svg)](LICENSE)
![Java 25](https://img.shields.io/badge/Java-25-orange)
![Spring Boot 4.2](https://img.shields.io/badge/Spring%20Boot-4.2-6db33f)
![React 19](https://img.shields.io/badge/React-19-61dafb)

Order a pizza and watch it travel through payment, kitchen and delivery **in real time**. Slice is a small but
complete microservices system that runs with a single `docker compose up`. It is built to be read, run and
demonstrated: every pattern is visible in the browser, in RabbitMQ and in Grafana.

| The kitchen at work | A courier on the way |
|---|---|
| ![Kitchen board: ovens bake, the queue moves](docs/images/kitchen.gif) | ![Live tracking: the courier rides across the map](docs/images/tracking.gif) |

## What's inside

Seven Spring Boot services, RabbitMQ in between, Keycloak in front, a React frontend, and full
observability:

```mermaid
flowchart LR
  B(["Browser<br/>React SPA"]) -->|session cookie| GW["gateway<br/>BFF · routing"]
  GW -->|OIDC| KC[(Keycloak)]
  GW -->|"REST + JWT"| CAT[catalog] & ORD[order] & KIT[kitchen] & DEL[delivery]
  GW -->|SSE| NOT[notification]
  ORD -->|REST| CAT
  ORD & PAY[payment] & KIT & DEL ---|"commands · events"| MQ{{RabbitMQ}}
  MQ --> NOT
  MQ --> CAT
```

Each service owns its database (PostgreSQL), and all of them send traces, metrics and logs to Grafana.

| Pattern | Where to look |
|---|---|
| **Saga orchestration** with a state machine | [`OrderSaga`](services/order/src/main/java/demo/slice/order/OrderSaga.java), [`OrderStateMachine`](services/order/src/main/java/demo/slice/order/OrderStateMachine.java) |
| **Compensation**: kitchen rejects → refund → cancel | `KitchenRejected` in `OrderSaga`, [`Ovens`](services/kitchen/src/main/java/demo/slice/kitchen/Ovens.java) |
| **Transactional outbox** with publisher confirms | [`libs/platform/…/outbox`](libs/platform/src/main/java/demo/slice/platform/outbox) |
| **Idempotent consumers** | [`ProcessedMessages`](libs/platform/src/main/java/demo/slice/platform/messaging/ProcessedMessages.java) |
| **Retries and dead-letter queues** | [`Topology`](libs/platform/src/main/java/demo/slice/platform/messaging/Topology.java), [`slice-defaults.yml`](libs/platform/src/main/resources/slice-defaults.yml) |
| **Backend for frontend**: OIDC login, token relay, CSRF | [`gateway/SecurityConfig`](services/gateway/src/main/java/demo/slice/gateway/SecurityConfig.java) |
| **Circuit breaker** on the only synchronous call | [`Catalog`](services/order/src/main/java/demo/slice/order/Catalog.java) |
| **Eventual consistency**: stock → menu | [`StockListener`](services/catalog/src/main/java/demo/slice/catalog/StockListener.java) |
| **Server-Sent Events** fan-out per user and role | [`notification`](services/notification/src/main/java/demo/slice/notification) |
| **Distributed tracing across RabbitMQ**, all traces of an order | [`PizzaPublisher`](libs/platform/src/main/java/demo/slice/platform/messaging/PizzaPublisher.java), [Observability](docs/OBSERVABILITY.md) |
| **Database per service** | [`infra/postgres/init.sql`](infra/postgres/init.sql) |

How an order flows (simplified; every arrow over RabbitMQ goes through the outbox):

```mermaid
sequenceDiagram
  autonumber
  participant B as Browser
  participant O as order
  participant P as payment
  participant K as kitchen
  participant D as delivery
  participant N as notification
  B->>O: POST /api/orders (via gateway)
  O-->>B: 201 PAYMENT_PENDING
  O-)P: payment.authorize
  P-)O: payment.authorized
  O-)K: kitchen.prepare
  K-)O: kitchen.started, kitchen.ready
  O-)D: delivery.dispatch
  D-)O: delivery.picked-up, delivery.delivered
  O-)N: order.status-changed
  D-)N: delivery.position (≈1/s)
  N-->>B: Server-Sent Events
```

## Quick start

You need Docker with Compose and about 6 GB of memory for Docker.

```bash
git clone https://github.com/wbauer-dev/slice-pizza-microservices.git
cd slice-pizza-microservices
docker compose up --build
```

The first build takes a few minutes. When `docker compose ps` shows everything healthy, open:

| URL | What | Login |
|---|---|---|
| http://localhost:8080 | **The app** | `anna`, `ben` (customers), `chef` (kitchen), `admin` (everything) – password `pizza` |
| http://localhost:3000 | Grafana: *Dashboards → Slice*, traces, logs | anonymous |
| http://localhost:15672 | RabbitMQ management | `pizza` / `pizza` |
| http://localhost:8180 | Keycloak admin console | `admin` / `admin` |

Then: order as `anna`, watch the kitchen as `chef` in a private window, and press **Rush hour** on the ops panel
as `admin`. The [demo script](docs/DEMO.md) has the full tour: stopping RabbitMQ mid-order, running out of
mozzarella, following an order's traces.

All credentials are demo credentials for local use. See [SECURITY.md](SECURITY.md).

## Screenshots

| | |
|---|---|
| ![Menu](docs/images/menu.jpg) | ![Live tracking with courier and ETA](docs/images/tracking.jpg) |
| **Menu**: pizzas drawn from their topping lists, DE/EN | **Live tracking**: status stepper, courier on the map, ETA |
| ![Compensation](docs/images/compensation.jpg) | ![Ops panel](docs/images/ops.jpg) |
| **Compensation**: paid, rejected by the kitchen, refunded | **Ops panel**: health, outbox backlog, queues, live message bus |
| ![Grafana](docs/images/grafana.jpg) | ![Trace](docs/images/trace.jpg) |
| **Grafana**: business, messaging and service metrics | **Tracing**: one order across gateway, outbox relay, payment, kitchen |

More (checkout, kitchen stock, login theme, mobile) in the [screenshot gallery](docs/README.md#screenshots).

## Tech stack

| Area | Technology |
|---|---|
| Services | Java 25, Spring Boot 4.2, Spring Cloud Gateway 5, Spring AMQP, Spring Data JPA, Flyway |
| Messaging | RabbitMQ 4.4 (topic exchanges, dead-letter queues, publisher confirms) |
| Data | PostgreSQL 18, one database per service |
| Security | Keycloak 26 (OIDC, PKCE, custom login theme), gateway as backend for frontend |
| Observability | OpenTelemetry → Grafana LGTM (Tempo, Prometheus, Loki), provisioned dashboard |
| Frontend | React 19, TypeScript, Vite, Tailwind CSS 4, TanStack Query, react-i18next, Leaflet |
| Tests | JUnit 5, Testcontainers, Spring Security Test, Playwright |
| Runtime | Docker Compose; one shared multi-stage Dockerfile for all Java services |

## Documentation

| | |
|---|---|
| [Getting started](docs/GETTING-STARTED.md) | Prerequisites, first tour, configuration, reset |
| [Demo script](docs/DEMO.md) | A 10-minute walkthrough with talking points |
| [Architecture](docs/ARCHITECTURE.md) | Services, saga, messaging, outbox, security, decisions and lessons learned |
| [Development](docs/DEVELOPMENT.md) | Run services from the IDE, configuration, tests, conventions |
| [Extending](docs/EXTENDING.md) | Add a message, a consumer, an endpoint, a service, a page, a language |
| [API reference](docs/API.md) | REST endpoints with examples, errors, Server-Sent Events |
| [Observability](docs/OBSERVABILITY.md) | Dashboard, traces of an order, logs, metrics, ops panel |
| [Troubleshooting](docs/TROUBLESHOOTING.md) | Ports, memory, login, maps, stuck orders |

## Project layout

```
libs/contracts      message records shared by all services (no dependencies)
libs/platform       shared Spring Boot auto-configuration: defaults, messaging, outbox, observability
services/           gateway, catalog, order, payment, kitchen, delivery, notification
frontend/           React SPA (served by nginx behind the gateway)
infra/              Postgres init, Keycloak realm and theme, RabbitMQ plugins, Grafana dashboard
e2e/                Playwright end-to-end tests
docs/               documentation and screenshots
```

## Tests

```bash
./mvnw verify                                   # unit + integration tests (Docker required)
cd e2e && npm ci && npx playwright install chromium && npx playwright test   # against the running stack
```

## Contributing

Contributions are welcome: bug reports, ideas, documentation and code. Please read
[CONTRIBUTING.md](CONTRIBUTING.md) and our [code of conduct](CODE_OF_CONDUCT.md).

## License

[Apache License 2.0](LICENSE). Bundled fonts (Fraunces, Inter) are under the SIL Open Font License; map data
© OpenStreetMap contributors. See [NOTICE](NOTICE).

All pizzas, people and addresses in this project are fictitious demo data.
