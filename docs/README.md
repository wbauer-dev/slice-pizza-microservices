# Slice documentation

| Document | For | Contents |
|---|---|---|
| [Getting started](GETTING-STARTED.md) | Everyone | Prerequisites, start, first tour, configuration, reset |
| [Demo script](DEMO.md) | Presenters | A 10-minute walkthrough with talking points, extra scenarios |
| [Architecture](ARCHITECTURE.md) | Developers, architects | Services, saga, messaging, outbox, security, simulation, decisions and lessons learned |
| [Development](DEVELOPMENT.md) | Contributors | Toolchain, layout, running services from the IDE, configuration, tests, conventions |
| [Extending](EXTENDING.md) | Contributors | Recipes: new message, consumer, endpoint, service, page, language, metric |
| [API reference](API.md) | Integrators, frontend developers | REST endpoints with examples, errors, Server-Sent Events, message headers |
| [Observability](OBSERVABILITY.md) | Everyone | Dashboard, finding an order's traces, logs, metrics, ops panel |
| [Troubleshooting](TROUBLESHOOTING.md) | Everyone | Ports, memory, login, maps, stuck orders, tests |

Project-level files: [README](../README.md) · [Contributing](../CONTRIBUTING.md) ·
[Code of conduct](../CODE_OF_CONDUCT.md) · [Security](../SECURITY.md) · [Changelog](../CHANGELOG.md) ·
[License](../LICENSE)

## Screenshots

| | |
|---|---|
| ![Menu](images/menu.jpg) Menu with procedurally drawn pizzas | ![Checkout](images/checkout.jpg) Checkout with address pin on the map |
| ![Live tracking](images/tracking.jpg) Live tracking with courier and ETA | ![Order history](images/orders.jpg) Order history |
| ![Kitchen board](images/kitchen.jpg) Kitchen board: queue, ovens, ready | ![Out of stock](images/kitchen-stock.jpg) Mozzarella out of stock: queued orders rejected |
| ![Compensation](images/compensation.jpg) Compensation history of a rejected order | ![Sold out](images/menu-sold-out.jpg) Menu after the stock event |
| ![Ops panel](images/ops.jpg) Ops panel | ![Grafana](images/grafana.jpg) Grafana dashboard |
| ![Trace](images/trace.jpg) One order's trace across services | ![Login](images/login.jpg) Keycloak with the Slice theme |
| ![Mobile menu](images/mobile-menu.jpg) Mobile | ![Mobile tracking](images/mobile-tracking.jpg) Mobile tracking |
