# Slice 🍕 – pizza delivery microservices demo

Order a pizza and watch it move through payment, kitchen and delivery in real time: a saga across
seven Spring Boot services, RabbitMQ in between, Keycloak in front, and every step visible in the browser,
in RabbitMQ and in Grafana.

Spring Boot 4 · Spring Cloud Gateway · RabbitMQ · PostgreSQL · Keycloak · OpenTelemetry + Grafana LGTM ·
React 19 + Tailwind 4 · one `docker compose up`.

| Menu | Live tracking |
|---|---|
| ![Menu with procedurally drawn pizzas](docs/images/menu.jpg) | ![Courier on the map with ETA](docs/images/tracking.jpg) |
| **Kitchen board** | **Grafana dashboard** |
| ![Ovens, queue and stock](docs/images/kitchen.jpg) | ![Business, messaging and service metrics](docs/images/grafana.jpg) |

<details>
<summary><b>Ops panel</b> (admin): health, outbox backlog, queues, couriers, live message bus with trace links</summary>

![Ops panel](docs/images/ops.jpg)

</details>

<details>
<summary><b>Login</b>: Keycloak with the Slice theme</summary>

![Keycloak login page with the Slice theme](docs/images/login.jpg)

</details>

Architecture, decisions and lessons learned: **[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)**

```
Browser ──► gateway (BFF, Keycloak login) ──► catalog · order · kitchen · delivery · notification (SSE)
                                                 │        ▲  RabbitMQ: commands + events  ▲
                                                 └──────► payment ◄───────────────────────┘
```

## Quick start

```bash
docker compose up --build
```

The first build downloads all dependencies and takes a few minutes. When everything is healthy
(`docker compose ps`), open:

| URL | What | Login |
|---|---|---|
| http://localhost:8080 | **The app** | demo users below |
| http://localhost:3000 | Grafana: *Dashboards → Slice*, traces, logs | anonymous |
| http://localhost:15672 | RabbitMQ management | `pizza` / `pizza` |
| http://localhost:8180 | Keycloak admin console | `admin` / `admin` |

**Demo users** (realm `pizza`, password `pizza` for all):

| User | Roles | Sees |
|---|---|---|
| `anna`, `ben` | customer | menu, checkout, own orders |
| `chef` | customer, kitchen | + kitchen board and stock |
| `admin` | customer, kitchen, admin | + ops panel |

The full stack needs about 6 GB of RAM for Docker. All credentials in this repository are demo credentials
for local use only.

**Maps behind a firewall:** the maps load OpenStreetMap tiles by default (OSM requires a Referer, which the app
sends). If the tiles are blocked or unreachable, the maps switch by themselves to an offline view (grid and distance rings; couriers, routes and ETA work as
usual). To use a tile server your network allows, or to go offline right away:

```bash
MAP_TILE_URL='https://your-tile-server/{z}/{x}/{y}.png' MAP_TILE_ATTRIBUTION='© …' docker compose up -d gateway
MAP_TILE_URL=none docker compose up -d gateway
```

## Demo script (about 10 minutes)

Prepare three browser windows that don't share cookies (e.g. a normal window, a private window and a second
browser): **customer** (`anna`), **kitchen** (`chef`), **ops** (`admin`). Optionally open Grafana and the
RabbitMQ UI in tabs.

1. **The happy path (3 min).** *Customer:* add two pizzas, check out with test card *4242*. *Kitchen:* the
   ticket appears, an oven starts and its progress bar runs. *Customer:* payment, oven and "baked" arrive
   live without a reload. A courier is assigned, rides across the map, the ETA counts down, delivered.
   *Talking points:* the order service orchestrates a saga with commands and events over RabbitMQ; the browser
   gets updates through Server-Sent Events; nobody polls.
2. **Load (1 min).** *Ops:* press **Rush hour**. Watch the queue table, the live message bus and the courier
   map; *Kitchen:* the queue fills, three ovens work in parallel.
3. **Resilience (3 min).** `docker compose stop rabbitmq`, then order: the order is still accepted. Its
   messages wait in the **transactional outbox** (ops panel: *Outbox* on the order service).
   `docker compose start rabbitmq` and the order continues by itself; Grafana shows the relay's retries inside
   the order's trace. Then `docker compose stop kitchen` and order again. The ops panel shows
   `kitchen.commands` turning yellow: messages wait, no consumer. The order stays *paid*.
   `docker compose start kitchen` and the backlog is baked. Then `docker compose stop catalog`: the menu shows a
   friendly error and checkout fails fast with 503 (circuit breaker), while orders in flight are unaffected.
4. **Compensation (2 min).** With a few orders queued (rush hour again), *kitchen:* click **Mozzarella** in
   the stock panel. Queued orders needing mozzarella are rejected; the saga refunds and cancels them (the
   customer's order page shows each step), while pizzas already in the oven finish. A moment later the menu
   marks the affected pizzas as sold out: the catalog learned it from an event (eventual consistency).
   Click again to restock.
5. **Observability (2 min).** *Ops:* click **Trace** next to an event. Grafana shows every trace of that order:
   the HTTP request, the oven tick, the courier ride, each crossing RabbitMQ between services. *Related logs*
   jumps to the log lines of the same trace. Finish on the **Slice** dashboard.

## More things to try

- **Unhappy payment:** test card *0002*, or random declines with
  `PAYMENT_DECLINE_RATE=0.3 docker compose up -d payment`.
- **Dead letters:** RabbitMQ UI → Exchanges → `pizza.events` → *Publish message*, routing key
  `payment.authorized`, payload `{ broken`. After 3 retries it lands in `order.events.dlq` (red in the ops
  panel, *Get messages* shows the `x-death` header), and the order service keeps working. *Move messages*
  (shovel plugin) redrives dead letters; the ops panel can purge them.
- **Address on the map:** at checkout, click anywhere within 4 km of the pizzeria.
- **Scale the SSE fan-out:** `docker compose up -d --scale notification=2`; every instance gets its own
  queue (see the ops panel). Behind the single gateway URL, Compose balances between them.
- **Language:** switch DE/EN; the Keycloak login page follows.

**Speed knobs** (environment variables for `docker compose up -d`):

| Variable | Default | Effect |
|---|---|---|
| `SIMULATION_SPEED` | `1.0` | Everything (payment, ovens, rides) runs faster |
| `KITCHEN_OVENS` / `KITCHEN_BAKE_TIME` | `3` / `20s` | Fewer ovens → queues grow faster |
| `DELIVERY_COURIERS` / `DELIVERY_TIME_LAPSE` | `3` / `8` | Courier pool; how much faster than real time rides are |
| `PAYMENT_DECLINE_RATE` | `0.0` | Share of random declines |
| `PIZZERIA_LAT` / `PIZZERIA_LNG` | Vienna centre | Where the pizzeria is |
| `MAP_TILE_URL` / `MAP_TILE_ATTRIBUTION` | OpenStreetMap | Map tiles (Leaflet URL template) or `none` |

## Tests

```bash
./mvnw verify                      # unit + integration tests (Testcontainers: Docker must be running)

cd e2e && npm install              # end-to-end tests against the running stack
npx playwright install chromium    # or use an installed Chrome: PW_CHANNEL=chrome
npx playwright test
```

The end-to-end suite logs in through Keycloak like a user. It orders and waits for the delivery, checks
the declined card, the role-based views, the stock → menu event path and the offline map with blocked tiles.

## Development

```bash
docker compose up -d postgres rabbitmq keycloak lgtm   # infrastructure only
./mvnw install -DskipTests                            # once, so the shared libs are in ~/.m2
./mvnw -pl services/order spring-boot:run             # likewise catalog, payment, kitchen, delivery, notification, gateway
cd frontend && npm install && npm run dev             # http://localhost:5173
```

Service configuration defaults to `localhost`; Compose overrides it with environment variables. Shared
defaults (security, RabbitMQ, observability, logging) live in `libs/platform`.

```
libs/contracts      message records shared by all services (no dependencies)
libs/platform       shared Spring Boot auto-configuration and defaults
services/*          gateway, catalog, order, payment, kitchen, delivery, notification
frontend/           React + Tailwind SPA (served by nginx behind the gateway)
infra/              Postgres init, Keycloak realm, RabbitMQ plugins, Grafana dashboard
e2e/                Playwright end-to-end tests
docs/               architecture and screenshots
```
