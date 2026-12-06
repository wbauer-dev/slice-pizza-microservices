# Changelog

All notable changes to this project. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and the project uses [semantic versioning](https://semver.org/).

## [Unreleased]

## [1.0.1] – 2026-12-06

### Fixed
- A browser tab that outlived its session (gateway restart, expired or revoked Keycloak session) kept polling and
  reconnecting, filling the console with 401 errors while still showing the user as logged in. The frontend now
  re-checks the session on the first 401, on a refused live stream and when the tab regains focus. It switches
  to "logged out" with a notice, stops role-gated polling and does not retry 401/403/404 responses.
- When Keycloak had ended a session (e.g. after a Keycloak restart), the gateway answered the first API call with
  500 and every later one with a redirect to Keycloak, which `fetch()` cannot follow (a flood of CORS errors),
  while `/api/me` still said "logged in". The gateway now invalidates such a session and answers 401
  (`urn:slice:gateway:session-expired`); `/api/me` only reports a user whose tokens can still be obtained.

### Changed
- React and the router ship as their own chunk (better caching, no bundle-size warning); a loading placeholder
  replaces React Router's missing `HydrateFallback` warning.
- Maven wrapper uses Maven 3.10.2; CI retries the wrapper download.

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

[Unreleased]: https://github.com/wbauer-dev/slice-pizza-microservices/compare/v1.0.1...HEAD
[1.0.1]: https://github.com/wbauer-dev/slice-pizza-microservices/compare/v1.0.0...v1.0.1
[1.0.0]: https://github.com/wbauer-dev/slice-pizza-microservices/releases/tag/v1.0.0
