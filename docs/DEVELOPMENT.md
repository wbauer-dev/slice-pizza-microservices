# Development guide

Everything you need to work on Slice: toolchain, repository layout, running services from your IDE,
configuration, tests and conventions.

## Toolchain

| Tool | Version | Used for |
|---|---|---|
| JDK | 25 (e.g. Temurin) | All backend services |
| Maven | via `./mvnw` (3.10) | Build; no local Maven install needed |
| Node.js | 24 | Frontend (`frontend/`) and end-to-end tests (`e2e/`) |
| Docker + Compose | recent | Infrastructure, Testcontainers in tests, the full stack |

IDE: any Java IDE that understands Maven multi-module projects (IntelliJ IDEA, VS Code with the Java
extensions, Eclipse). The frontend is plain Vite + TypeScript.

## Repository layout

```
pom.xml                    Maven reactor: Spring Boot 4.2 parent, Spring Cloud BOM, module list
libs/
  contracts/               Message records shared by all services – no dependencies at all
  platform/                Spring Boot auto-configuration every service gets (see below)
services/
  gateway/                 Spring Cloud Gateway (WebFlux): BFF login, routing, CSRF, ops endpoints
  catalog/                 Menu + sold-out state (JPA, Flyway, consumes stock events)
  order/                   Order aggregate, saga orchestrator, REST API, catalog client
  payment/                 Mock payment provider (RabbitMQ only, no public API)
  kitchen/                 Tickets, oven simulation, ingredient stock, board API
  delivery/                Courier pool, route simulation, position stream
  notification/            WebFlux: RabbitMQ → Server-Sent Events per user/role
frontend/                  React 19 + Vite + Tailwind 4 SPA, served by nginx in Compose
e2e/                       Playwright end-to-end tests against the running stack
infra/
  postgres/init.sql        One database + user per service (runs on a fresh volume only)
  keycloak/                Realm import (realm-pizza.json) and the "slice" login theme
  rabbitmq/enabled_plugins Management + shovel plugins
  grafana/                 Provisioned "Slice" dashboard
docker/service.Dockerfile  One multi-stage image definition for all Java services (build arg MODULE)
docker-compose.yml         The whole system
docs/                      This documentation and screenshots
```

Inside a service, code is organised by feature in a single package (`demo.slice.<service>`), with
package-private classes wherever possible. A typical service has: an aggregate/entity, a repository, a
listener or controller, a small `*Configuration` class (queues, security, `Clock`), Flyway migrations and an
`application.yml` that only contains what differs from the platform defaults.

### `libs/contracts`

Plain Java records for every message, grouped in two sealed interfaces, `Command` and `Event`. Because they are
sealed, a `switch` over them is checked for exhaustiveness by the compiler: add a message type and every
consumer that has to decide about it stops compiling until it does. `MessageTypes` maps each record to its
type name, which is also the routing key and the `__TypeId__` header, e.g. `kitchen.started`.

### `libs/platform`

Auto-configured into every service that depends on it:

| Piece | What it does |
|---|---|
| `slice-defaults.yml` + `SliceDefaultsEnvironmentPostProcessor` | Shared defaults (JWT validation, RabbitMQ, retries, OTLP endpoints, actuator, histograms) at the *lowest* precedence; a service's `application.yml` or environment variables override them |
| `MessagingAutoConfiguration` | JSON converter with logical type ids, the three exchanges, `PizzaPublisher` |
| `Topology` | Canonical queue declarations (`workQueue(...)` with dead-letter queue), used by producers and consumers alike |
| `PizzaPublisher` | The only way to send. With a database it writes to the transactional outbox; otherwise it sends after commit. Every send is a `pizza.publish` span tagged with the order id |
| `OutboxStore` / `OutboxRelay` | Transactional outbox: rows written in the business transaction, published with publisher confirms, backoff while RabbitMQ is down |
| `ProcessedMessages` | Idempotent consumers: `firstDelivery(messageId)` inside the consumer's transaction |
| `logback-spring.xml` + `LogExportAutoConfiguration` | Console logs plus OTLP export to Loki with trace ids |
| `ObservabilityAutoConfiguration` | Drops `/actuator/**` spans from traces |

## Build

```bash
./mvnw verify                          # all modules, all tests (Docker required for Testcontainers)
./mvnw -pl services/order -am verify   # one service plus the libs it depends on
./mvnw -DskipTests package             # just build the jars
./mvnw clean verify                    # if the IDE and Maven ever disagree about compiled classes

cd frontend && npm ci && npm run build # type check (tsc) + production build
cd frontend && npm run dev             # Vite dev server on :5173
```

Always build modules through the reactor (`-am`) so that `libs/contracts` and `libs/platform` are compiled
with them. If you run a single module without `-am`, install the libraries first: `./mvnw install -DskipTests`.

## Running services locally

### Option A: everything in Docker

`docker compose up --build`, then rebuild what you changed:

```bash
docker compose up -d --build order      # one Java service
docker compose up -d --build frontend   # the SPA
```

The Java image builds the whole reactor once and caches it (BuildKit cache mount for `~/.m2`), so rebuilding a
second service is fast.

### Option B: infrastructure in Docker, services from the IDE

```bash
docker compose up -d postgres rabbitmq keycloak keycloak-config lgtm
./mvnw install -DskipTests               # once: puts the shared libs into ~/.m2
./mvnw -pl services/catalog spring-boot:run
./mvnw -pl services/order spring-boot:run
# … payment, kitchen, delivery, notification, gateway – or the *Application classes from the IDE
cd frontend && npm run dev               # http://localhost:5173
```

Every service's configuration defaults to `localhost`, so no environment variables are needed:

| Service | Port | Database |
|---|---|---|
| gateway | 8080 | – |
| catalog | 8081 | `catalog` |
| order | 8082 | `orders` |
| payment | 8083 | `payment` |
| kitchen | 8084 | `kitchen` |
| delivery | 8085 | `delivery` |
| notification | 8086 | – |
| Vite dev server | 5173 | proxies `/api`, `/sse`, `/oauth2`, `/login/oauth2`, `/logout` to the gateway |

Keycloak's client allows redirects to both `:8080` and `:5173`, so logging in works through the Vite dev
server. When the browser and the services both use `localhost:8180` for Keycloak, the issuer split described
in [ARCHITECTURE.md §7.2](ARCHITECTURE.md#72-downstream-services--resource-servers) does not matter.

### Option C: one service from the IDE, the rest in Docker

Stop the container and run the service locally; it reaches Postgres and RabbitMQ through the published ports.
The other containers still call `http://order:8082`, though. To route the gateway to your IDE instead, add a
`docker-compose.override.yml` (not committed):

```yaml
services:
  gateway:
    environment:
      ORDER_URL: http://host.docker.internal:8082
    extra_hosts:
      - "host.docker.internal:host-gateway"
```

```bash
docker compose stop order
docker compose up -d gateway
./mvnw -pl services/order spring-boot:run
```

Payment has no HTTP API and needs no override at all; for catalog, kitchen, delivery or notification set the
corresponding `CATALOG_URL`, `KITCHEN_URL`, `DELIVERY_URL` or `NOTIFICATION_URL` the same way.

## Configuration model

From lowest to highest precedence:

1. `libs/platform/src/main/resources/slice-defaults.yml` – shared defaults for all services
2. `services/<name>/src/main/resources/application.yml` – what differs for this service (port, datasource,
   service-specific settings)
3. Environment variables – set by `docker-compose.yml` (`DB_URL`, `RABBITMQ_HOST`, `KEYCLOAK_INTERNAL_URL`, …)

Important properties:

| Property | Where | Meaning |
|---|---|---|
| `slice.simulation.speed` | all | Global speed factor (`SIMULATION_SPEED`) |
| `slice.messaging.outbox.enabled` | publishing services | Transactional outbox on/off (catalog sets `false`) |
| `slice.kitchen.*` | kitchen | `ovens`, `bake-time`, `per-extra-pizza` |
| `slice.delivery.*` | delivery | `couriers`, `speed-kmh`, `time-lapse`, `handover`, `pizzeria.lat/lng`, `names` |
| `slice.payment.*` | payment | `latency`, `decline-rate` |
| `slice.ops.*` | gateway | Health probe URLs and RabbitMQ management credentials for the ops panel |
| `slice.frontend.map.*` | gateway | Tile URL and attribution handed to the SPA (`GET /api/config`) |

## Database migrations

Each service owns its schema and migrates it with Flyway (`src/main/resources/db/migration`).

- Never edit a migration that has been released; add a new one (`V4__…`).
- Services that consume messages need `processed_message`; services that publish need `outbox_message`
  (copy the DDL from an existing service).
- New databases have to be created in Postgres. `infra/postgres/init.sql` only runs on a fresh volume, so for an
  existing setup create the database and user by hand or run `docker compose down -v`.

Look into a database:

```bash
docker compose exec postgres psql -U orders orders
orders=> select status, count(*) from customer_order group by 1;
```

## Tests

| Kind | Where | Run | Notes |
|---|---|---|---|
| Unit | `*Tests` without Spring (`OrderStateMachineTests`, `OvensTests`, `DispatcherTests`, `RouteTests`, `AudienceTests`) | `./mvnw verify` | Simulation logic is kept free of Spring so it can be tested directly |
| Integration | `*Tests` with `@SpringBootTest` | `./mvnw verify` | Real PostgreSQL and RabbitMQ via Testcontainers (`@ServiceConnection`); JWTs from `spring-security-test`, no Keycloak |
| Gateway | `GatewaySecurityTests`, `OpsTests`, `DownstreamIsolationTests` | `./mvnw -pl services/gateway -am verify` | BFF contract: 401 vs redirect, CSRF, PKCE, cookies never cross the gateway |
| End-to-end | `e2e/tests/*.spec.ts` | see below | Real browser against the running Compose stack |

Writing integration tests:

- Name test classes `*Tests` (Surefire picks them up; there is no Failsafe phase).
- Disable telemetry export: `properties = {"management.tracing.export.enabled=false", "management.otlp.metrics.export.enabled=false"}`.
- Play the other services through RabbitMQ: publish with `PizzaPublisher`, read with
  `RabbitTemplate.receiveAndConvert(queue, timeout)` from a probe queue declared with `Topology.workQueue(...)`.
- Services with schedulers (kitchen, delivery) declare their containers as `@Bean`s in a `@TestConfiguration`,
  so Spring stops the scheduler before the database goes away.

End-to-end tests:

```bash
docker compose up -d --build            # the stack must be running
cd e2e && npm ci
npx playwright install chromium         # or use an installed Chrome: PW_CHANNEL=chrome
npx playwright test                     # ~1–2 minutes
npx playwright show-report              # HTML report with traces of failed tests
```

They log in through Keycloak like a user and change shared state (ingredient stock), so they run serially.
Waits are generous on purpose: a rush hour in progress legitimately delays an order.

## Conventions

**Java**
- Java 25: records for DTOs and messages, sealed interfaces, pattern-matching `switch`.
- Constructor injection, no field injection, no Lombok. Inject a `Clock` where time matters.
- Package-private by default; `public` only for what Spring or other modules need.
- Errors as RFC 9457 `ProblemDetail` with a stable `type` (`urn:slice:<service>:<problem>`); the frontend maps
  types to translated messages.
- Every state change that others care about is an event published through `PizzaPublisher` inside the same
  transaction.
- Consumers: `@Transactional`, `processed.firstDelivery(messageId)` first, state machine guards second.

**TypeScript / React**
- Strict TypeScript; one feature per folder in `frontend/src/features/` (`menu`, `checkout`, `orders`,
  `kitchen`, `delivery`, `ops`).
- Server state with TanStack Query; live updates via `useEventStream` (SSE) invalidate or update queries.
- Session loss is handled centrally (`lib/queryClient.ts`, `useEventStream`): a 401 or a refused stream re-checks
  `/api/me`; gate role-specific queries with `enabled` so they stop when the user is logged out.
- Every user-visible string goes through i18next, **in both** `de.json` and `en.json`.
- Styling with Tailwind utility classes; shared primitives in `components/ui`.
- Pages other than the menu are lazy-loaded routes (`main.tsx`).

**Commits**
- Imperative subject line, ≤ 72 characters, body explaining the why.
- Keep the docs in `docs/` in sync with behaviour changes.

## Debugging tips

| Question | Where to look |
|---|---|
| What happened to order X? | Ops panel → *Trace* link, or Grafana Explore → Tempo: `{span.order.id="X"}` |
| Logs of one service | `docker compose logs -f order`, or Grafana → Loki: `{service_name="order"}` |
| Is a message stuck? | Ops panel queue table (yellow = waiting without consumer, red = dead letters) or the RabbitMQ UI |
| Is a service holding back messages? | Ops panel → *Outbox: n*, or `curl` inside the network: `/actuator/health/outbox` |
| Who am I, which roles? | `GET /api/me` in the browser |
| What does the menu say? | `curl http://localhost:8080/api/menu` |

More in [OBSERVABILITY.md](OBSERVABILITY.md) and [TROUBLESHOOTING.md](TROUBLESHOOTING.md).
