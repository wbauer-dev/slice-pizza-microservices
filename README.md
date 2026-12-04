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
| M2 Ordering core: order (saga), payment, kitchen, notification (SSE), checkout, live tracking, kitchen board | ✅ |
| M3 Compensation: ingredient outage → refund, sold-out menu, dead-letter queues | ✅ |
| M4 Delivery: couriers, live map, address pin | ✅ |
| M5 Ops panel and observability | next |

## Development

```bash
docker compose up -d postgres rabbitmq keycloak lgtm   # infrastructure only
./mvnw install -DskipTests                            # once, so the shared libs are in ~/.m2
./mvnw -pl services/order spring-boot:run             # likewise catalog, payment, kitchen, notification, gateway
cd frontend && npm install && npm run dev             # http://localhost:5173
```

Service configs default to `localhost`, and Compose overrides them with environment variables.
Tests use Testcontainers, so Docker must be running: `./mvnw verify`.

## Things to try

1. **Order and watch:** log in as `anna`, add pizzas, pick an address (or click on the map) and check out
   with test card *4242*. The tracking page updates live: payment → oven → baked → a courier rides to you
   on the map with a running ETA → delivered. In a private window or another browser (cookies are per
   browser), log in as `chef` and open **Kitchen**: tickets queue up, three ovens bake, progress bars run.
2. **Unhappy path:** check out with test card *0002*. Payment declines and the order is cancelled.
3. **Resilience:** `docker compose stop kitchen`, then place two orders. They stay *paid*, and
   `kitchen.commands` in the RabbitMQ UI holds the waiting messages. Run `docker compose start kitchen`
   and they are baked as if nothing happened.
4. **Fail fast:** `docker compose stop catalog`. The menu shows a friendly error and checkout answers 503,
   while orders already in flight are not affected.
5. **One trace across all services:** Grafana → Explore → Tempo, TraceQL `{resource.service.name="payment"}`.
   A single order spans gateway → order → payment → kitchen → notification.
6. **Compensation:** as `anna`, place four or five Margherita orders so tickets queue up. Then, as `chef`
   on the kitchen board, click *Mozzarella* in the *Stock* panel. Queued orders with mozzarella are rejected,
   refunded and cancelled (anna's order page shows each step), while orders already in the oven finish.
   The menu marks those pizzas as sold out a moment later. Click again to restock.
7. **Dead letters:** RabbitMQ UI → Exchanges → `pizza.events` → *Publish message* with routing key
   `payment.authorized` and payload `{ broken`. After 3 retries it lands in `order.events.dlq`
   (*Get messages* shows the `x-death` header), and the order service keeps working. *Move messages*
   (shovel plugin) sends dead letters back once the cause is fixed.
8. **Random declines:** `PAYMENT_DECLINE_RATE=0.3 docker compose up -d payment`.
9. **Faster demos:** `SIMULATION_SPEED=3 docker compose up -d` makes payment and baking three times
   faster. `KITCHEN_OVENS=1` makes the queue grow quickly.
10. Switch the language (DE/EN). The Keycloak login page follows the app language.

More couriers or faster rides: `DELIVERY_COURIERS=5 DELIVERY_TIME_LAPSE=20 docker compose up -d delivery`.
The map uses OpenStreetMap tiles, so the browser needs internet access.
