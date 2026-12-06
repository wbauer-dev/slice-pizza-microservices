# Changelog

All notable changes to this project. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and the project uses [semantic versioning](https://semver.org/).

## [1.0.0] – 2026-12-06

First public release.

### Added
- **Ordering core (M2):** order service as saga orchestrator with a state machine; payment (test cards 4242 /
  0002, refunds); kitchen with tickets and oven simulation; notification service streaming events to
  browsers via Server-Sent Events; shared `libs/contracts` (sealed message records) and `libs/platform`
  (defaults, messaging, idempotent consumers).
- **Compensation (M3):** ingredient stock on the kitchen board; orders needing a missing ingredient are rejected
  on arrival or before baking, refunded and cancelled; the catalog marks pizzas sold out from stock events;
  dead-letter queues with a shovel plugin for redriving.
- **Delivery (M4):** courier pool with route simulation, live map with ETA on the order page, address pin on the
  checkout map.
- **Ops and observability (M5):** ops panel (health, queues with DLQ purge, courier map, live message bus,
  rush hour); traces, metrics and logs to Grafana LGTM; `order.id` on every publish span; provisioned
  dashboard; Playwright end-to-end suite.
- **Transactional outbox** in every publishing service, with publisher confirms, backoff while RabbitMQ is
  down, trace context carried across the outbox, and backlog in the ops panel and dashboard.
- **Keycloak login theme** `slice` and a one-shot `keycloak-config` container that applies realm settings to
  existing databases.
- **Maps:** runtime-configurable tile source (`MAP_TILE_URL`), automatic offline view when tiles are blocked.
- Documentation for users and developers, CI, community files.

### Fixed
- Logout right after opening the live stream: a downstream WebFlux service expired the gateway's session cookie.
  Cookies no longer cross the gateway.
- Map tiles showed "403 Access blocked": the gateway's `Referrer-Policy: no-referrer` stripped the `Referer`
  that OpenStreetMap requires.

### Foundation (M1)
- Maven multi-module build, Docker Compose stack, gateway as backend for frontend with Keycloak login, catalog
  with a bilingual menu, React frontend shell.

[1.0.0]: https://github.com/wbauer-dev/slice-pizza-microservices/releases/tag/v1.0.0
