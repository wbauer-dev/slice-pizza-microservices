# Getting started

This guide takes you from a fresh clone to a running system and a first tour through it.

## Prerequisites

| What | Version | Notes |
|---|---|---|
| Docker with Compose v2 | Docker 24+ | Docker Desktop or Docker Engine with the `compose` plugin |
| Memory for Docker | ~6 GB | Seven JVMs (512 MB limit each), Keycloak, Postgres, RabbitMQ, Grafana LGTM |
| Free ports | 8080, 8180, 3000, 5432, 5672, 15672, 4317, 4318 | See [Troubleshooting](TROUBLESHOOTING.md#a-port-is-already-in-use) |
| Internet access | | First build downloads Maven/npm dependencies and images; the browser loads map tiles |

You do **not** need Java, Maven or Node on your machine to run the demo: everything builds inside Docker.
For development see [DEVELOPMENT.md](DEVELOPMENT.md).

The project is developed and tested on Linux (x86_64). All images are multi-architecture, so Apple Silicon
and Windows with WSL 2 should work as well.

## Start

```bash
git clone https://github.com/wbauer-dev/slice-pizza-microservices.git
cd slice-pizza-microservices
docker compose up --build
```

The first build takes a few minutes (Maven and npm download their dependencies inside the build containers;
later builds are cached). Watch progress in a second terminal:

```bash
docker compose ps        # wait until every service is "healthy"; keycloak-config shows "exited (0)"
```

Startup order is handled by health checks: Postgres → Keycloak → services → gateway. If a service shows
`unhealthy` for longer than two minutes, see [Troubleshooting](TROUBLESHOOTING.md).

## First tour

| URL | What | Login |
|---|---|---|
| http://localhost:8080 | **The app** | demo users below |
| http://localhost:3000 | Grafana: *Dashboards → Slice*, Explore (traces, logs) | anonymous |
| http://localhost:15672 | RabbitMQ management UI | `pizza` / `pizza` |
| http://localhost:8180 | Keycloak admin console | `admin` / `admin` |

Demo users of the realm `pizza` (password `pizza` for all):

| User | Roles | Sees |
|---|---|---|
| `anna`, `ben` | customer | menu, checkout, own orders and live tracking |
| `chef` | customer, kitchen | + kitchen board with ovens and stock |
| `admin` | customer, kitchen, admin | + ops panel |

A five-minute tour:

1. Open the app as a guest, switch between **DE** and **EN**, add two pizzas to the cart.
2. **Log in to order** → Keycloak (in the app's language) → back at the checkout as `anna`.
3. Pick an address or click on the map, pay with test card **4242**, place the order.
4. Watch the order page: *Paid* → *In the oven* → *Baked* → a courier rides across the map → *Delivered*.
   Everything arrives live through Server-Sent Events; nothing polls.
5. In a private window (cookies are per browser) log in as `chef` and open **Kitchen**, or as `admin` and
   open **Ops** and press **Rush hour**.
6. In Grafana, open the **Slice** dashboard; on the ops panel, click **Trace** next to an event to see the
   order's traces across all services.

More to try: [the demo script](DEMO.md).

## Configuration

Everything works with the defaults. These environment variables tune the demo (`docker compose up -d` picks
them up from your shell or an `.env` file next to `docker-compose.yml`):

| Variable | Default | Effect |
|---|---|---|
| `SIMULATION_SPEED` | `1.0` | Speed factor for everything simulated: payment latency, baking, rides |
| `KITCHEN_OVENS` | `3` | Ovens working in parallel; fewer ovens make queues grow faster |
| `KITCHEN_BAKE_TIME` | `20s` | Base bake time per order (+2 s per additional pizza) |
| `DELIVERY_COURIERS` | `3` | Size of the courier pool |
| `DELIVERY_TIME_LAPSE` | `8` | How much faster than real time rides run (25 km/h × 8) |
| `PAYMENT_DECLINE_RATE` | `0.0` | Share of random payment declines (0.0–1.0), on top of test card 0002 |
| `PIZZERIA_LAT` / `PIZZERIA_LNG` | `48.2082` / `16.3738` | Pizzeria location (Vienna city centre); demo addresses stay in Vienna |
| `MAP_TILE_URL` | OpenStreetMap | Leaflet tile URL template, or `none` for the offline map |
| `MAP_TILE_ATTRIBUTION` | OSM attribution | Attribution HTML for a custom tile server |

Example:

```bash
SIMULATION_SPEED=3 KITCHEN_OVENS=1 docker compose up -d
```

## Stop, reset, update

```bash
docker compose stop                 # stop, keep data
docker compose down                 # remove containers, keep data (volumes)
docker compose down -v              # remove everything incl. orders, Keycloak users, RabbitMQ state
git pull && docker compose up -d --build
```

After `down -v`, Keycloak imports the realm again from `infra/keycloak/realm-pizza.json` and Postgres
re-creates the databases from `infra/postgres/init.sql`.

## Next steps

- [Architecture](ARCHITECTURE.md) – how the services work together and why
- [Development](DEVELOPMENT.md) – run services from your IDE, tests, conventions
- [Extending](EXTENDING.md) – add a message, a consumer, a service, a page
