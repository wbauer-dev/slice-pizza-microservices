# Slice – Pizza Delivery Microservices Demo

A small but realistic microservices system you can run with a single `docker compose up`. A customer
orders pizza, and the order moves through payment, kitchen and delivery while the browser follows it live:
a progress tracker, a kitchen board and a courier moving on a map.

This document records the architecture decisions. Implementation status is tracked in
[Milestones](#14-milestones). All other documentation: [docs/README.md](README.md).

---

## 1. Goals and non-goals

**Goals**

- Show the core microservice patterns in a codebase small enough to read in an afternoon:
  database per service, sync and async communication, saga orchestration with compensation,
  idempotent consumers, dead-lettering, central authentication, distributed tracing.
- Make the behaviour *visible*: every step of an order shows up live in the UI, in RabbitMQ and in Grafana.
- Support resilience demos: stop a container, watch messages queue up, start it again and watch them drain.
- Run with one command on a developer laptop (about 6 GB of RAM for Docker).

**Non-goals**

- Production hardening (HA, secrets management, TLS, Kubernetes manifests).
- Real payment, real routing or geocoding, real customer data. All data is synthetic demo data.

---

## 2. Technology stack

| Area | Choice | Version |
|---|---|---|
| Language / runtime | Java (Temurin) | 25 LTS |
| Backend framework | Spring Boot | 4.2.0 |
| Spring Cloud | Release train | 2026.0.0 |
| Build | Maven multi-module + Maven Wrapper | 3.10 |
| API gateway / BFF | Spring Cloud Gateway Server WebFlux | 5.1 (via BOM) |
| Messaging | RabbitMQ with Spring AMQP (`spring-boot-starter-rabbitmq`; in Boot 4.2 `-starter-amqp` is the AMQP 1.0 client) | 4.4 / 4.2 |
| Database | PostgreSQL, Flyway, Spring Data JPA | 18 |
| Identity | Keycloak | 26.8 |
| Observability | OpenTelemetry (Spring Boot starter) → `grafana/otel-lgtm` (Grafana, Tempo, Prometheus, Loki) | 0.42 |
| API docs | springdoc-openapi | 3.2 |
| Resilience | Spring Cloud CircuitBreaker (Resilience4j) | via BOM |
| Tests | JUnit 5, Testcontainers 2, Spring Security Test | |
| Frontend | React 19, TypeScript, Vite, Tailwind CSS 4 | |
| Frontend libs | React Router, TanStack Query, Zustand, react-i18next, react-leaflet, lucide-react | |
| UI components | shadcn/ui-style components (cva + tailwind-merge), written in the repo | |

---

## 3. System overview

```
                      ┌─────────────────────────────────────────────┐
  Browser ───────────►│ gateway  :8080  (Spring Cloud Gateway, BFF) │◄── OIDC login ──► keycloak :8180
  (session cookie)    │ session · CSRF · TokenRelay · routing       │
                      └──┬──────────┬──────────┬──────────┬─────────┘
            /api/menu/** │  /api/orders/**     │ /api/kitchen/**   /sse/**        /** (SPA)
                 ┌───────▼──┐ ┌─────▼────┐ ┌───▼──────┐ ┌─▼────────────┐ ┌────────────┐
                 │ catalog  │ │  order   │ │ kitchen  │ │ notification │ │  frontend  │
                 │  :8081   │ │  :8082   │ │  :8084   │ │    :8086     │ │ nginx :80  │
                 └────┬─────┘ └──┬───▲───┘ └──▲───┬───┘ └──────▲───────┘ └────────────┘
                      │   REST   │   │        │   │            │
                      ◄──────────┘   │ cmds   │   │ events     │ events
                                     │/events │   │            │
                 ┌───────────────────▼────────┴───▼────────────┴───────────┐
                 │                 RabbitMQ  (pizza.commands / pizza.events) │
                 └──────────▲──────────────────────────────▲───────────────┘
                     ┌──────┴─────┐                  ┌─────┴──────┐
                     │  payment   │                  │  delivery  │   (+ /api/delivery/** via gateway)
                     │   :8083    │                  │   :8085    │
                     └────────────┘                  └────────────┘

   PostgreSQL :5432 – one database per service (catalog, orders, payment, kitchen, delivery) + keycloak
   otel-lgtm  :3000 – traces, metrics, logs from every service
```

---

## 4. Services

| Service | Port | Database | Responsibility | REST / SSE (via gateway) |
|---|---|---|---|---|
| **gateway** | 8080 | – (in-memory session) | Single entry point. BFF: OIDC login, session, CSRF, token relay, routing, `/api/me`; backend of the ops panel | `/api/me`, `/api/config` (public), `/oauth2/**`, `/logout`, `/api/ops/health`, `/api/ops/queues`, `POST /api/ops/queues/{name}.dlq/purge` |
| **catalog** | 8081 | `catalog` | Menu (pizzas, prices, toppings, translations); sold-out state from kitchen stock events | `GET /api/menu`, `GET /api/menu/{id}` |
| **order** | 8082 | `orders` | Order lifecycle, **saga orchestrator**, price snapshot via catalog | `POST /api/orders`, `GET /api/orders`, `GET /api/orders/{id}` |
| **payment** | 8083 | `payment` | Mock payment: authorize and refund | – |
| **kitchen** | 8084 | `kitchen` | Kitchen tickets, oven simulation, ingredient stock | `GET /api/kitchen/tickets`, `GET /api/kitchen/ingredients`, `PUT /api/kitchen/ingredients/{name}` |
| **delivery** | 8085 | `delivery` | Courier pool, route simulation, position stream | `GET /api/delivery/pizzeria` (public), `GET /api/delivery/orders/{orderId}`, `GET /api/delivery/couriers` |
| **notification** | 8086 | – (stateless) | Fans RabbitMQ events out to browsers via Server-Sent Events | `GET /sse/me`, `GET /sse/kitchen`, `GET /sse/ops` |
| **frontend** | 80 | – | Static React build served by nginx | `/**` |

**Deliberately absent:** Eureka and Spring Cloud Config. Docker Compose DNS (`http://catalog:8081`)
and environment variables are enough at this size. Adding them would be the classic over-engineering trap.

Services keep the `/api/...` prefix in their own controllers, so the gateway routes by path without
rewriting.

---

## 5. Order flow – saga orchestration

The **order service is the orchestrator**. It owns the order state machine, sends commands to
participants and reacts to their events. Every state change is published as `order.status-changed`.

### 5.1 State machine

```
            POST /api/orders
                  │
                  ▼
   ┌──────── PAYMENT_PENDING ────────┐
   │ payment.authorized              │ payment.declined
   ▼                                 ▼
  PAID ──kitchen.rejected──► REFUND_PENDING ──payment.refunded──► CANCELLED
   │ kitchen.started                                                  ▲
   ▼                                                                  │
 PREPARING                                       (payment.declined) ──┘
   │ kitchen.ready
   ▼
 BAKED ──delivery.picked-up──► OUT_FOR_DELIVERY ──delivery.delivered──► DELIVERED
```

A cancelled order keeps a `cancelReason`: `PAYMENT_DECLINED` or `KITCHEN_REJECTED`.

### 5.2 Happy path

```
Browser ──POST /api/orders──► order ──GET /api/menu?ids=…──► catalog         (sync, circuit breaker)
order ──payment.authorize──► payment ──payment.authorized──► order
order ──kitchen.prepare────► kitchen ──kitchen.accepted / started / ready──► order
order ──delivery.dispatch──► delivery ──delivery.assigned / picked-up / delivered──► order
order ──order.status-changed──► notification ──SSE──► browser
delivery ──delivery.position (≈1/s)──► notification ──SSE──► map
```

The **only synchronous service-to-service call** is order → catalog, used to validate pizzas and take
a price snapshot. It is protected by a timeout and a circuit breaker. If catalog is down, order
creation fails fast with `503`, and orders that are already running are not affected.

### 5.3 Compensation scenarios (deterministic, for demos)

| Trigger | Flow |
|---|---|
| Customer selects test card **"declined"** at checkout | `payment.declined` → order `CANCELLED (PAYMENT_DECLINED)` |
| Kitchen staff mark an ingredient **out of stock** on the kitchen board | Every order needing it is rejected, whether it arrives now (`kitchen.prepare`) or is still *queued* when its oven slot comes up: kitchen sends `kitchen.rejected` (with `missingIngredients`) → order goes to `REFUND_PENDING` and sends `payment.refund` → `payment.refunded` → `CANCELLED (KITCHEN_REJECTED)`. Orders already in the oven finish. |

An optional random decline rate (`PAYMENT_DECLINE_RATE`, default `0`) is available for load demos.

**Eventual consistency, second integration:** the kitchen also announces `kitchen.stock.changed`. The
catalog consumes it into its own `ingredient_status` table and marks affected pizzas as sold out
(`available: false`, `missingIngredients`). New orders for them fail fast with 422 at the order service.
The menu lags behind the kitchen by one message, and the kitchen stays the source of truth: anything that
slips through is compensated as above. Late or redelivered stock events cannot undo newer state, because
each event carries its timestamp.

---

## 6. Messaging (RabbitMQ)

### 6.1 Topology

| Exchange | Type | Purpose |
|---|---|---|
| `pizza.commands` | topic | Commands from the orchestrator to one participant |
| `pizza.events` | topic | Facts that happened; any service may subscribe |
| `pizza.dlx` | topic | Dead-letter exchange; every durable queue has a `<queue>.dlq` |

| Queue | Bound to | Routing keys |
|---|---|---|
| `payment.commands` | `pizza.commands` | `payment.*` |
| `kitchen.commands` | `pizza.commands` | `kitchen.*` |
| `delivery.commands` | `pizza.commands` | `delivery.*` |
| `order.events` | `pizza.events` | `payment.*`, `kitchen.*`, `delivery.assigned`, `delivery.picked-up`, `delivery.delivered` |
| `kitchen.events` | `pizza.events` | `delivery.picked-up` (clears the ticket from the board) |
| `catalog.events` | `pizza.events` | `kitchen.stock.changed` (three words on purpose: `kitchen.*` bindings don't match it) |
| `notification.<instance>` | `pizza.events` | `#` (everything; filtered per stream). Exclusive and auto-delete, one per instance, so `--scale notification=2` works |

Topology is declared in code (Spring AMQP `Declarables`) using the canonical factories in
`libs/platform` (`Topology`), so all declarations of a queue have identical arguments. Consumers declare
their queues. The order service, as orchestrator, **also declares the command queues it sends to**, so
commands wait in RabbitMQ while a participant is down or not deployed yet. Try `docker compose stop kitchen`.

### 6.2 Message catalog

All payloads are Java records in the shared module `libs/contracts`.

| Routing key | Kind | Producer → Consumer | Payload (besides `orderId`) |
|---|---|---|---|
| `payment.authorize` | command | order → payment | `customerId, amountCents, paymentMethod` |
| `payment.refund` | command | order → payment | `amountCents` |
| `kitchen.prepare` | command | order → kitchen | `items[] (pizzaId, name{de,en}, toppings, quantity)` |
| `delivery.dispatch` | command | order → delivery | `customerId, customerName, address{label, lat, lng}` |
| `payment.authorized` | event | payment → order | `paymentId` |
| `payment.declined` | event | payment → order | `reason` |
| `payment.refunded` | event | payment → order | `paymentId` |
| `kitchen.accepted` | event | kitchen → order, notification | `ticketId` |
| `kitchen.rejected` | event | kitchen → order | `reason, missingIngredients[]` |
| `kitchen.started` | event | kitchen → order, notification | `oven` |
| `kitchen.ready` | event | kitchen → order, notification | – |
| `kitchen.stock.changed` | event | kitchen → catalog, notification | `ingredient, available, at` (not about an order: `orderId()` is `null`) |
| `delivery.assigned` | event | delivery → order, notification | `courierId, courierName, customerId` |
| `delivery.picked-up` | event | delivery → order, kitchen, notification | `courierId, customerId` |
| `delivery.position` | event | delivery → notification | `courierId, customerId?, lat, lng, etaSeconds` (transient, TTL 5 s) |
| `delivery.delivered` | event | delivery → order, notification | `courierId, customerId` |
| `order.status-changed` | event | order → notification | `customerId, status, previousStatus, cancelReason?` |

### 6.3 Envelope and reliability

- **Format:** JSON (Jackson 3). AMQP properties carry `message_id` (UUID), `type` (routing key),
  `timestamp` and `correlation_id` (= `orderId`). W3C trace headers are added automatically by
  Spring AMQP observation.
- **Idempotent consumers:** every consumer stores handled `message_id`s in a `processed_message` table,
  in the same transaction as the state change. Redelivered duplicates are acknowledged and skipped.
- **Retries and dead-lettering:** 3 attempts with exponential backoff in the listener, then the message is
  rejected and goes to `<queue>.dlq` (visible in the RabbitMQ UI and in the ops panel).
- **Prefetch 1** on work queues, so that stopping a service leaves messages *visibly* in the queue.
- **Transactional outbox** (order, payment, kitchen, delivery): `PizzaPublisher` writes each message into the
  service's own `outbox_message` table, in the same transaction as the business change and the
  `processed_message` row. Either everything is committed or nothing is. There is no gap any more between
  "DB committed" and "message sent", and a rolled-back transaction never sends anything.
  - **Relay:** `OutboxRelay` publishes pending rows in order with **publisher confirms** and only then marks them
    as sent. It is woken right after each commit (no added latency) and also polls every second as a safety net.
    Rows are claimed with `FOR UPDATE SKIP LOCKED`, so several instances can relay concurrently.
  - **Broker down:** while RabbitMQ is unreachable, orders are still accepted. Messages wait in the outbox, the
    relay backs off (1 s → 30 s), and the backlog drains once the broker is back. It is visible in the ops panel
    (`/actuator/health/outbox` per service) and on the dashboard (`pizza_outbox_pending`).
  - **Duplicates:** the message id is fixed when the row is written. If the relay sends a row twice (crash
    between confirm and mark), the idempotent consumers drop the duplicate: at-least-once delivery,
    effectively-once processing.
  - **Traces:** the W3C `traceparent` is stored with the row and restored when publishing. The consumer's spans
    stay in the original trace, and every relay attempt is visible as an `outbox relay …` span.
  - **Exception:** `delivery.position` skips the outbox. Positions are transient (TTL 5 s) and superseded within a
    second, so writing about three rows per second for them would buy nothing. Catalog only consumes and has the
    outbox switched off (`slice.messaging.outbox.enabled=false`).

---

### 6.4 Shared libraries

| Module | Contents |
|---|---|
| `libs/contracts` | Plain Java records, no dependencies. Sealed interfaces `Command` / `Event` (so consumers can `switch` exhaustively), enums, `MessageTypes` (type name = routing key = `__TypeId__`), queue and exchange names |
| `libs/platform` | Spring Boot auto-configuration every service uses: `slice-defaults.yml` (lowest-precedence defaults for security, RabbitMQ, observability via an `EnvironmentPostProcessor`), JSON message converter with logical type ids, exchange declarations, `Topology`, `PizzaPublisher` (one `pizza.publish` observation per message, tagged with type and order id), transactional outbox (`OutboxStore`, `OutboxRelay`, health indicator, `pizza.outbox.pending` gauge), `ProcessedMessages` (idempotency), actuator span filter, `logback-spring.xml` with the OpenTelemetry appender (logs → Loki) |

## 7. Security (Keycloak)

### 7.1 Pattern: Backend for Frontend (BFF)

The browser **never sees an access token**. The gateway is a confidential OAuth2 client:

1. The SPA calls `GET /api/me`. If the user is not logged in, the response is `{ "authenticated": false }`.
2. Login is a full-page navigation to `/oauth2/authorization/keycloak?lang=de`. The gateway runs the
   authorization code flow with PKCE and sends `ui_locales`, so the Keycloak login page uses the
   app language.
3. The gateway keeps the tokens in its server-side session. The browser only gets an `HttpOnly`,
   `SameSite=Lax` session cookie.
4. For `/api/**` and `/sse/**` the gateway's **TokenRelay** filter adds `Authorization: Bearer <access token>`,
   refreshing it when needed.
5. Logout is `POST /logout`, which ends the gateway session and calls Keycloak's RP-initiated logout.

Why the BFF pattern: it follows the current OAuth guidance for browser apps, avoids token storage in
JavaScript and **makes SSE work**, because `EventSource` cannot set an `Authorization` header but does
send cookies.

**CSRF:** the gateway issues an `XSRF-TOKEN` cookie that JavaScript can read. The SPA echoes it in
`X-XSRF-TOKEN` on every mutating request.

**Cookies never cross the gateway** (default filters `RemoveRequestHeader=Cookie` and
`RemoveResponseHeader=Set-Cookie`). Services get a bearer token instead, and they cannot set cookies in the
browser. Lesson learned in M2: the gateway forwarded the browser's `SESSION` cookie to the WebFlux
notification service. That service didn't know the session id, answered with `SESSION=; Max-Age=0`, and
logged the user out as soon as the SSE stream opened. `DownstreamIsolationTests` guards against this.

### 7.2 Downstream services = resource servers

Each service validates the JWT itself (zero trust inside the network):

```yaml
spring.security.oauth2.resourceserver.jwt:
  jwk-set-uri: ${KEYCLOAK_INTERNAL_URL}/realms/pizza/protocol/openid-connect/certs
  issuer-uri:  ${KEYCLOAK_PUBLIC_URL}/realms/pizza    # only used to validate "iss", no discovery
  audiences:   pizza-api
  authorities-claim-name: roles
  authority-prefix: ROLE_
```

**Issuer split:** the browser reaches Keycloak at `http://localhost:8180`, while containers reach it at
`http://keycloak:8080`. Keycloak runs with `KC_HOSTNAME=http://localhost:8180` and
`KC_HOSTNAME_BACKCHANNEL_DYNAMIC=true`, so tokens always carry `iss=http://localhost:8180/realms/pizza`.
Services and the gateway fetch keys and tokens over the internal URL. For that reason the gateway sets
the provider endpoints explicitly instead of using issuer discovery.

### 7.3 Realm `pizza` (imported at startup from `infra/keycloak/realm-pizza.json`)

| Item | Value |
|---|---|
| Client | `pizza-gateway`, confidential, standard flow + PKCE (S256) |
| Redirect URIs | `http://localhost:8080/*`, `http://localhost:5173/*` (Vite dev server) |
| Mappers | realm roles → claim `roles` (ID + access token); audience `pizza-api` |
| Realm roles | `customer` (default role for every user), `kitchen`, `admin` |
| Self-registration | enabled; new users become `customer` |
| Languages | `de`, `en` (login and account pages localized) |
| Demo users | `anna` / `pizza` (customer), `ben` / `pizza` (customer), `chef` / `pizza` (kitchen), `admin` / `pizza` (admin, kitchen, customer) |
| Keycloak admin console | `http://localhost:8180`, `admin` / `admin` |
| Login theme | `slice` (`infra/keycloak/themes/slice`): `keycloak.v2` templates with the app's colours, fonts and logo, a demo-user hint and texts for DE/EN. It overrides only CSS and messages, so Keycloak upgrades keep working |

The realm JSON is imported only when the realm does not exist yet. For databases that already exist, the
one-shot `keycloak-config` service applies realm settings with `kcadm.sh` on every `docker compose up`
(idempotent), currently the login theme.

### 7.4 Authorization rules

| Resource | Rule |
|---|---|
| `GET /api/menu/**` | public |
| `POST /api/orders`, `GET /api/orders/{id}` | `customer`; own orders only (`order.customerId == jwt.sub`), `admin` sees all |
| `GET /api/kitchen/**` | `kitchen` or `admin` |
| `PUT /api/kitchen/ingredients/**` | `kitchen` or `admin` |
| `GET /api/delivery/pizzeria` | public |
| `GET /api/delivery/orders/{id}` | the order's customer, `kitchen` or `admin` |
| `GET /api/delivery/couriers` | `kitchen` or `admin` |
| `GET /sse/me` | authenticated, only events whose `customerId == jwt.sub` |
| `GET /sse/kitchen` | `kitchen` or `admin` |
| `GET /sse/ops`, `/api/ops/**` (gateway) | `admin`; the gateway maps the ID token's `roles` claim to authorities with a `GrantedAuthoritiesMapper` |

All credentials in this repo (`.env`, realm export) are **demo credentials**, documented as such.

---

## 8. Internationalization (German / English)

- **Frontend:** `react-i18next` with `de.json` / `en.json`. The browser language is detected (fallback `en`)
  and the choice is stored in `localStorage`. A language switcher sits in the header. Prices and dates
  are formatted with `Intl` (`de-AT` / `en-GB`), currency EUR.
- **Catalog data:** translatable fields are stored as JSONB maps, e.g. `name = {"de": "…", "en": "…"}`.
  The API returns both languages and the frontend picks one, so switching language is instant and needs
  no refetch.
- **Snapshots:** order and kitchen store the bilingual name snapshot they received.
- **Errors:** services return RFC 9457 `ProblemDetail` with a stable `type` URI or code. The frontend
  maps the code to a translated message.
- **Keycloak:** realm internationalization is enabled for `de` and `en`. The gateway forwards `ui_locales`.

---

## 9. Frontend

- **Stack:** Vite + React + TypeScript + Tailwind CSS 4. Self-hosted fonts (Fraunces for headings,
  Inter for text) via `@fontsource`. Icons: lucide-react.
- **Data:** TanStack Query for server state. Zustand (persisted) for the cart. A small `api.ts`
  `fetch` wrapper that adds the XSRF header and maps `401` to "login required".
- **Real-time:** one `EventSource` per view (`/sse/me`, `/sse/kitchen`, `/sse/ops`). Incoming events
  update the TanStack Query cache.
- **Pizza images:** procedural SVG illustrations drawn from each pizza's topping list. They need no
  image files or licensing and always match the menu.
- **Map:** react-leaflet. The tile source comes from the gateway at runtime (`GET /api/config`, from
  `MAP_TILE_URL`; default OpenStreetMap, `none` = offline), so the static build needs no rebuild per
  environment. If tiles fail or none arrive within 5 s (blocked by a proxy, no internet), the map switches to an
  offline view: a grid that pans and zooms with the map, plus 1–4 km rings around the pizzeria. The switch is
  remembered for the browser session. Markers, routes, the live courier and the ETA work the same either way.
- **Lesson learned (Referer):** OpenStreetMap's tile usage policy requires a `Referer`. Spring Security's default
  `Referrer-Policy: no-referrer` on the gateway stripped it, and OSM answered every tile with a "403 Access
  blocked" *image*. Because that image loads like any tile, the fallback above could not notice. The gateway now
  sends `strict-origin-when-cross-origin` (third parties see only the origin), and the tile layer sets that policy
  itself. An end-to-end test checks that tile requests carry the Referer.

| Route | View | Access |
|---|---|---|
| `/` | Menu with cart drawer | public |
| `/checkout` | Address (preset list or pin on the map), test card selection | customer |
| `/orders` / `/orders/:id` | Order history / live tracking: progress stepper; from *baked* on a live map with route, courier and ETA (Leaflet, lazy-loaded) | customer |
| `/kitchen` | Live kanban: queued → in oven → ready → picked up | kitchen |
| `/ops` | Service health (probed by the gateway), RabbitMQ queues (waiting without consumer = yellow, dead letters = red, purge), courier map, live message bus (`/sse/ops`) with a trace link per order, "rush hour" button, links to Grafana / RabbitMQ / Keycloak | admin |

---

## 10. Simulation

All timings scale with `SIMULATION_SPEED` (default `1.0`; `2.0` = twice as fast).

| Parameter | Default | Effect |
|---|---|---|
| `KITCHEN_OVENS` | 3 | Parallel orders in the oven. Further tickets wait as *queued* |
| `KITCHEN_BAKE_SECONDS` | 20 | Base bake time per order (+2 s per extra pizza) |
| `DELIVERY_COURIERS` | 3 | Courier pool. Without a free courier, orders wait in `BAKED` |
| `DELIVERY_SPEED_KMH` | 25 | Realistic courier speed along the route |
| `DELIVERY_TIME_LAPSE` | 8 | Trips run this much faster than real time (a 7-minute ride takes ~50 s); combined with `SIMULATION_SPEED` |
| `PIZZERIA_LAT` / `PIZZERIA_LNG` | 48.2082 / 16.3738 | Pizzeria location (default: Vienna city centre) |
| `PAYMENT_DECLINE_RATE` | 0.0 | Random declines in addition to the "declined" test card |

- **Routes:** L-shaped polylines (along one axis, then the other), which look street-like on a city map.
  There is no routing engine; an OSRM container would cost gigabytes. Positions are derived from route,
  start time and duration, so the simulation survives a restart of the delivery service.
- **Courier lifecycle:** waiting at the pizzeria → `delivery.assigned` → handover (3 s) → `delivery.picked-up`
  → `delivery.position` about once per second with ETA → `delivery.delivered` → ride back (positions without
  order) → waiting again. The oldest waiting delivery gets the next free courier.
- **Addresses:** preset demo addresses around the pizzeria (`frontend/src/features/checkout/addresses.ts`), or a pin dropped on the checkout map inside the 4 km delivery area. No geocoding: the label is the coordinate.
- **"Rush hour":** the ops panel fires about 20 orders with random pizzas and addresses through the
  normal API, so queues, ovens and couriers visibly saturate.

---

## 11. Observability

- **One container:** `grafana/otel-lgtm` bundles an OTel collector, Tempo (traces), Prometheus (metrics),
  Loki (logs) and Grafana at `http://localhost:3000`.
- **Export:** every service exports traces, metrics and logs via OTLP/HTTP. `spring-boot-starter-opentelemetry`
  covers traces and metrics. Logs need the OpenTelemetry Logback appender, which `libs/platform` ships together
  with a shared `logback-spring.xml` and installs once the SDK is up. Log records carry `trace_id`/`span_id`,
  so Grafana links logs and traces in both directions. Sampling is 100 % (demo).
- **Trace propagation:** through HTTP (gateway → services, order → catalog) and **through RabbitMQ**
  (`spring.rabbitmq.template.observation-enabled` / `listener.simple.observation-enabled`).
- **Finding all traces of an order:** an order's life spans several traces, because the oven and courier
  simulations start new ones from schedulers. Every message is therefore sent inside a `pizza.publish` span
  tagged `order.id`, and TraceQL `{span.order.id="…"}` finds them all. The ops panel and the order page
  (for admins) link straight to that search.
- **Metrics:**

  | Metric | Source | Meaning |
  |---|---|---|
  | `pizza_orders_total{status, reason}` | order | Status transitions (saga progress, cancellations by reason) |
  | `pizza_payments_total{outcome}` | payment | authorized / declined / refunded |
  | `pizza_kitchen_tickets{status}`, `pizza_kitchen_ovens` | kitchen | Queue and oven usage |
  | `pizza_delivery_couriers{status}`, `pizza_delivery_waiting` | delivery | Courier pool, waiting deliveries |
  | `pizza_publish_milliseconds_count{message_type}` | all | Messages published per type |
  | `spring_rabbit_listener_milliseconds_*{messaging_destination_name}` | all | Messages consumed per queue |
  | `http_server_requests_milliseconds_*`, `jvm_*` | all | HTTP traffic, latency histograms, JVM |

  Prometheus labels: `job` = service name. Base unit: milliseconds.
- **Dashboard:** "Slice – pizza microservices" (`infra/grafana/dashboards/slice.json`, provisioned): business stats,
  order flow, kitchen, delivery, messages per type and queue, HTTP rate and p95, JVM heap, saga log and
  warnings/errors from Loki. It sits next to LGTM's built-in RED and JVM dashboards.
- **Health:** Actuator liveness and readiness. Docker Compose healthchecks and the gateway's ops probes use the
  readiness endpoint.
- **Noise filters:** an `ObservationPredicate` in `libs/platform` drops `/actuator/**` spans; Spring Security
  filter-chain observations are disabled.

---

## 12. Deployment (Docker Compose)

### 12.1 Ports on the host

| URL | What |
|---|---|
| http://localhost:8080 | **The app** (gateway) |
| http://localhost:8180 | Keycloak (login, admin console) |
| http://localhost:15672 | RabbitMQ management (`pizza` / `pizza`) |
| http://localhost:3000 | Grafana |
| `localhost:5432`, `localhost:5672`, `localhost:4317-4318` | Postgres, AMQP, OTLP – for running services from the IDE |

Services are not published to the host in Compose; everything goes through the gateway.

### 12.2 Images and build

- **Java services:** one shared multi-stage `docker/service.Dockerfile`.
  - The build stage compiles the whole Maven reactor once (BuildKit cache mount for `~/.m2`) and
    extracts every jar into Spring Boot layers.
  - The runtime stage (`eclipse-temurin:25-jre-alpine`, non-root) copies one module's layers,
    selected by `--build-arg MODULE=…`.
  - Because the build stage does not depend on `MODULE`, BuildKit builds it only once for all services.
- **Frontend:** `frontend/Dockerfile` – Node build stage → `nginx:1.30-alpine` with SPA fallback.
- **Startup order:** healthchecks plus `depends_on: condition: service_healthy`
  (postgres → keycloak → services → gateway).
- **Memory:** each JVM is limited to 512 MB (`-XX:MaxRAMPercentage=75`).
  The full stack needs about 5–6 GB including Keycloak and LGTM.

### 12.3 Developer workflow

```bash
docker compose up -d postgres rabbitmq keycloak lgtm   # infrastructure only
./mvnw -pl services/catalog spring-boot:run           # services from the IDE / CLI
cd frontend && npm run dev                            # Vite on :5173, proxies to the gateway on :8080
```

Every service config defaults to `localhost` URLs. Compose overrides them with environment variables.

---

## 13. Testing

- **Unit tests** for the order state machine and the simulations (plain JUnit, no Spring).
- **Integration tests** per service with Testcontainers (`@ServiceConnection` for PostgreSQL and RabbitMQ)
  and `spring-security-test` JWTs. Tests don't need Keycloak. Services with schedulers (kitchen) declare their
  containers as `@Bean`s, so Spring stops the scheduler before the database goes away.
- **Messaging contract tests:** each consumer test feeds the JSON a producer test produces, using the shared
  records from `libs/contracts`.
- **End-to-end tests** (`e2e/`, Playwright) against the running Compose stack, logging in through Keycloak like a
  user: order → oven → courier → delivered, the declined card, role-based views (customer, kitchen, admin), and
  the stock → `kitchen.stock.changed` → catalog → menu path. Generous timeouts, because other load (a rush hour)
  legitimately delays an order.

---

## 14. Milestones

| # | Milestone | Content |
|---|---|---|
| **M1** ✅ | Foundation (done 2026-12-04) | Maven parent and wrapper; Compose with Postgres, RabbitMQ, Keycloak (realm import), LGTM; gateway as BFF (login/logout, `/api/me`, CSRF, token relay); catalog with bilingual seed menu; frontend shell (layout, DE/EN, login/logout, menu with SVG pizzas, cart drawer) |
| **M2** ✅ | Ordering core (done 2026-12-04) | `libs/contracts` and `libs/platform`; order service (state machine, orchestration, catalog client with circuit breaker); **payment** (authorize, declined test card, refund handler; moved here from M3, otherwise no order gets past `PAYMENT_PENDING`); kitchen (tickets, ovens); notification (SSE); gateway routes and 503 handling; frontend checkout, live order tracking with toasts, order history, kitchen board |
| **M3** ✅ | Compensation (done 2026-12-04) | Kitchen ingredient stock with a panel on the kitchen board; rejection on arrival and before baking → refund → cancel; catalog marks pizzas sold out from stock events; compensation timeline on the order page; dead-letter walkthrough (poison message → `*.dlq`, redrive via shovel "Move messages") |
| **M4** ✅ | Delivery (done 2026-12-04) | Delivery service (courier pool, L-route simulation, restart-safe positions); gateway route; live map on the tracking page (courier marker glides with the 1 s position stream, ETA); address pin on the checkout map. On first deploy it worked off the 16 dispatch commands that had waited in RabbitMQ since M2 |
| **M5** ✅ | Ops and observability (done 2026-12-04) | Ops panel (health probes, queues with DLQ purge, courier map, live message bus with trace links, rush hour); logs to Loki; business metrics; `order.id` on every publish span; provisioned Grafana dashboard; Playwright end-to-end suite; README with screenshots and demo script |
| after M5 ✅ | Additions (done 2026-12-04) | Transactional outbox in all publishing services (with broker-outage test); Keycloak login theme `slice`; offline map fallback and Referer fix |
| later | Optional | Per-service RabbitMQ users; GraalVM native images |
