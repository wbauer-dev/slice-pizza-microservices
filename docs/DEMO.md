# Demo script

A guide for presenting Slice: a 10-minute main act, optional extras, and how to reset in between.

## Preparation

- `docker compose up -d --build` well before the session; check that `docker compose ps` shows everything healthy.
- Three browser windows **that don't share cookies**, e.g. a normal window, a private window and a second
  browser:
  - **Customer**: http://localhost:8080 as `anna`
  - **Kitchen**: http://localhost:8080/kitchen as `chef`
  - **Ops**: http://localhost:8080/ops as `admin`
- Optional tabs: Grafana (http://localhost:3000, dashboard *Slice*), RabbitMQ (http://localhost:15672,
  `pizza` / `pizza`).
- A terminal in the project folder for the resilience part.
- For a faster pace: `SIMULATION_SPEED=2 docker compose up -d`.

## Main act (about 10 minutes)

### 1. The happy path (3 min)

*Customer*: add two pizzas, open the cart, *Checkout*. Pick an address or click on the map, pay with test card
**4242**, place the order.

*Kitchen*: the ticket appears, an oven starts, its progress bar runs.

*Customer*: *Paid*, *In the oven* and *Baked* arrive without a reload. A courier is assigned, rides across the
map and the ETA counts down until *Delivered*.

> **Talking points.** The order service is a saga orchestrator: it sends commands (`payment.authorize`,
> `kitchen.prepare`, `delivery.dispatch`) and reacts to events. The services share no database; they talk
> through RabbitMQ. The browser gets updates through Server-Sent Events from the notification service; nobody
> polls. The browser never sees a token: the gateway is a backend for frontend.

### 2. Load (1 min)

*Ops*: press **Rush hour** (12 orders). The live message bus fills, queue rates jump, couriers spread over the
map. *Kitchen*: the queue grows, three ovens work in parallel.

### 3. Resilience (3 min)

**The broker goes away.**

```bash
docker compose stop rabbitmq
```

*Customer*: place an order. It is accepted (`Checking payment`). *Ops*: the order service shows **Outbox: 2**,
and RabbitMQ is DOWN.

```bash
docker compose start rabbitmq
```

Within seconds the outbox drains and the order continues by itself.

> **Talking point.** The transactional outbox: the order and its messages are stored in one database
> transaction, and a relay publishes them with publisher confirms. No message is lost between "saved" and
> "sent".

**A participant goes away.**

```bash
docker compose stop kitchen
```

Order again. The order is paid; *Ops* shows `kitchen.commands` in yellow (messages waiting, no consumer).

```bash
docker compose start kitchen
```

The backlog is baked as if nothing happened.

**A synchronous dependency goes away.**

```bash
docker compose stop catalog
```

The menu shows a friendly error, and checkout fails fast with 503 (circuit breaker), while orders already in
flight carry on. `docker compose start catalog`.

### 4. Compensation (2 min)

Press **Rush hour** again so tickets queue up. *Kitchen*: click **Mozzarella** in the *Stock* panel.

- Queued orders that need mozzarella are rejected; the saga refunds and cancels them. The customer's order page
  shows the whole history.
- Pizzas already in the oven finish.
- A moment later the menu marks the affected pizzas as *sold out*: the catalog learned it from an event
  (eventual consistency).

Click again to restock.

![Compensation: paid, rejected by the kitchen, refunded, cancelled](images/compensation.jpg)

### 5. Observability (1 min)

*Ops*: click **Trace** next to any event. Grafana shows every trace of that order: the HTTP request through the
outbox relay into payment, the oven tick, the courier ride. *Related logs* jumps to that trace's log lines.
Finish on the **Slice** dashboard.

## Extras

| Scenario | How |
|---|---|
| Declined payment | Test card **0002** at checkout, or `PAYMENT_DECLINE_RATE=0.3 docker compose up -d payment` |
| Dead letters | RabbitMQ UI → Exchanges → `pizza.events` → *Publish message*, routing key `payment.authorized`, payload `{ broken`. After 3 retries it is in `order.events.dlq` (red in the ops panel); *Get messages* shows the `x-death` header; purge it from the ops panel |
| Scale the SSE fan-out | `docker compose up -d --scale notification=2`: each instance gets its own exclusive queue (ops panel) |
| Long queues | `KITCHEN_OVENS=1 docker compose up -d kitchen`, then rush hour |
| Language | DE/EN switch in the header; the Keycloak login page follows |
| Offline maps | `MAP_TILE_URL=none docker compose up -d gateway`: grid and distance rings instead of tiles |
| New service catching up | `docker compose stop delivery`, place a few orders (they wait in `BAKED`), start it again: the queued dispatches are delivered |

## Reset

```bash
docker compose down -v && docker compose up -d     # everything back to the initial state
```

Lighter: restock ingredients on the kitchen board and purge dead-letter queues on the ops panel; orders can
just stay.
