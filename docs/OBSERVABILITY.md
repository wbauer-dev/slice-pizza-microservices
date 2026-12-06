# Observability

Every service sends **traces, metrics and logs** via OpenTelemetry (OTLP/HTTP) to a single
[`grafana/otel-lgtm`](https://github.com/grafana/docker-otel-lgtm) container: Tempo for traces, Prometheus for
metrics, Loki for logs, Grafana on http://localhost:3000 (anonymous admin, demo only). The **ops panel** in the
app (`admin` / `pizza`) adds a live view of services, queues and the message bus.

![The Slice dashboard in Grafana](images/grafana.jpg)

## The "Slice" dashboard

Grafana → *Dashboards* → **Slice – pizza microservices** (provisioned from
[`infra/grafana/dashboards/slice.json`](../infra/grafana/dashboards/slice.json); LGTM's built-in RED and JVM
dashboards are there too).

| Row | Panels |
|---|---|
| Business – last hour | Orders, delivered, cancelled, refunds, kitchen queue, couriers out |
| Order flow | Status transitions per minute (the saga at work), kitchen tickets and ovens, couriers and waiting deliveries |
| Messaging | Messages published per type, consumed per queue, **outbox backlog** per service |
| Services | HTTP requests/s and p95 latency per service, JVM heap |
| Logs | The saga's status changes and all warnings/errors from Loki; open a line to jump to its trace |

Press **Rush hour** on the ops panel and watch the order flow, the kitchen queue and the couriers react.

## Traces: follow one order

An order's life spans **several traces**: the HTTP request that places it continues through payment and into
the kitchen. The oven, however, is driven by a scheduler (a new trace per tick), and so is the courier
simulation. To find all of them, every message is published inside a `pizza.publish` span tagged with
`order.id`:

```traceql
{ span.order.id = "b9701628-ac70-4a88-a753-c14943f36041" }
```

Two shortcuts open exactly this search: **Trace** next to every event in the ops panel's live feed, and
**Trace in Grafana** on an order page when you are logged in as `admin`.

![A trace across gateway, order, outbox relay, payment and notification](images/trace.jpg)

What a trace shows, top to bottom:

```
gateway   http post                              ← the browser's request
order     http post /api/orders
order       publish payment.authorize            ← written to the outbox in the order's transaction
order         outbox relay payment.authorize     ← the relay publishes it after the commit (with retries, if RabbitMQ was down)
order           pizza.commands/payment.authorize send
payment           payment.commands receive       ← the consumer continues the same trace (W3C traceparent header)
payment             publish payment.authorized …
```

More TraceQL:

```traceql
{ resource.service.name = "payment" && status = error }          # failed payment handling
{ name =~ "outbox relay.*" && status = error }                   # failed relay attempts (RabbitMQ was down)
{ span.order.id = "…" && trace:rootService = "gateway" }          # only the trace started by the browser
```

## Logs

All services log to the console *and* to Loki (the OpenTelemetry Logback appender is configured centrally in
`libs/platform`). Each record carries `trace_id` and `span_id`, so Grafana links logs and traces in both
directions: *Related logs* on a trace, the trace icon on a log line.

LogQL examples (Grafana → Explore → Loki):

```logql
{service_name="order"} |= "→"                                     # the saga's status changes
{service_name=~".+"} | detected_level=~"(?i)warn|error"           # everything that went wrong
{service_name="order"} | trace_id="544444ed5812f41119f4457c8a737fee"
```

From the shell: `docker compose logs -f order`.

## Metrics

Prometheus names: dots become underscores, counters end in `_total`, timers are in milliseconds, and the
`job` label is the service name.

| Metric | Source | Meaning |
|---|---|---|
| `pizza_orders_total{status, reason}` | order | Order status transitions; `reason` for cancellations |
| `pizza_payments_total{outcome}` | payment | `authorized`, `declined`, `refunded` |
| `pizza_kitchen_tickets{status}`, `pizza_kitchen_ovens` | kitchen | Queue and oven usage |
| `pizza_delivery_couriers{status}`, `pizza_delivery_waiting` | delivery | Courier pool, deliveries waiting for a courier |
| `pizza_outbox_pending` | order, payment, kitchen, delivery | Messages written but not yet confirmed by RabbitMQ |
| `pizza_publish_milliseconds_count{message_type}` | all publishers | Messages published per type |
| `spring_rabbit_listener_milliseconds_*{messaging_destination_name}` | all consumers | Messages consumed per queue, with latency histogram |
| `http_server_requests_milliseconds_*{uri, status}` | all | HTTP traffic with latency histograms (p95 panel) |
| `jvm_*`, `process_*` | all | JVM memory, GC, CPU |

PromQL examples:

```promql
sum by (status) (rate(pizza_orders_total[5m])) * 60
histogram_quantile(0.95, sum by (le, job) (rate(http_server_requests_milliseconds_bucket{uri!~"/actuator.*|/sse.*"}[5m])))
sum by (job) (pizza_outbox_pending)
```

## Ops panel

http://localhost:8080/ops (role `admin`):

| Section | Shows |
|---|---|
| Services | Readiness of every service, Keycloak and RabbitMQ (probed by the gateway) and each service's **outbox backlog** |
| RabbitMQ queues | Ready, in progress, consumers and rates per queue. Yellow: messages waiting with no consumer (a stopped service). Red: dead letters, with a *Purge* button |
| Couriers | Live map of couriers on the road |
| Message bus, live | Every event (`/sse/ops`), with a link to the order and its traces |
| Tools | Links to the Grafana dashboard, Explore, RabbitMQ and Keycloak |

![Ops panel](images/ops.jpg)

## Health endpoints

Inside the Docker network every service exposes:

| Endpoint | Meaning |
|---|---|
| `/actuator/health/liveness` | Process is alive |
| `/actuator/health/readiness` | Ready for traffic; used by Compose health checks and the ops panel |
| `/actuator/health/outbox` | `{"pending": n, "oldestPendingSeconds": s}` for services with an outbox; always UP |

## Design notes

- **Sampling** is 100 % – fine for a demo, not for production traffic.
- **Noise**: health-check requests are dropped from traces (`ObservationPredicate` in `libs/platform`), and
  Spring Security's filter-chain observations are switched off.
- **Transient positions** (`delivery.position`, about one per second per courier) are not persisted and not
  written to the outbox, but they are traced and counted.
- **No alerting** is configured; the LGTM image supports Grafana alerting if you want to add rules.
