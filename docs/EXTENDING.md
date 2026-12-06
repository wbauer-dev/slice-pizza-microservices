# Extending Slice

Recipes for the most common changes. Each one lists the files to touch in the order you will touch them.
The compiler helps a lot: messages are sealed records, so most consumers stop compiling until they handle a
new case.

- [Add a message type](#add-a-message-type)
- [Consume an event in a service](#consume-an-event-in-a-service)
- [Add a REST endpoint behind the gateway](#add-a-rest-endpoint-behind-the-gateway)
- [Add a new service](#add-a-new-service)
- [Add a frontend page](#add-a-frontend-page)
- [Add a translation or a language](#add-a-translation-or-a-language)
- [Add a metric and a dashboard panel](#add-a-metric-and-a-dashboard-panel)

---

## Add a message type

Example: the kitchen announces `kitchen.boxed` when a pizza is boxed.

1. **Record** in [`libs/contracts/.../Event.java`](../libs/contracts/src/main/java/demo/slice/contracts/Event.java)
   (commands go into `Command.java`):

   ```java
   record KitchenBoxed(UUID orderId, int boxes) implements Event {
   }
   ```

   Events that customers may see carry a `customerId`. A message that is not about one order overrides
   `orderId()` to return `null` (see `IngredientStockChanged`).

2. **Type name** in [`MessageTypes`](../libs/contracts/src/main/java/demo/slice/contracts/MessageTypes.java):

   ```java
   entry(KitchenBoxed.class, "kitchen.boxed"),
   ```

   Commands are named after their consumer (`payment.authorize`), events after their producer
   (`payment.authorized`). The name is the routing key, so pick it with the bindings in mind: `kitchen.*`
   matches exactly one word after `kitchen.` (the stock event uses three words on purpose).

3. **Build** (`./mvnw -DskipTests package`). `MessageTypesTests` fails if a record has no type, and every
   exhaustive `switch` over `Event` stops compiling. Today those are `OrderSaga` (order) and `Audience`
   (notification). Decide in each what the new event means.

4. **Publish** where it happens, inside the transaction that changes the state:

   ```java
   publisher.publish(new KitchenBoxed(ticket.getOrderId(), boxes));
   ```

   With the transactional outbox this writes a row; the relay sends it after the commit.

5. **Frontend** (only if browsers should see it): add the type to `EVENT_TYPES` in
   [`frontend/src/lib/live.ts`](../frontend/src/lib/live.ts) and handle it where needed.

6. **Docs**: add a row to the message catalog in [ARCHITECTURE.md §6.2](ARCHITECTURE.md#62-message-catalog).

## Consume an event in a service

Example: delivery wants to know about `kitchen.started` to prepare a courier early.

1. **Queue** in [`Topology`](../libs/platform/src/main/java/demo/slice/platform/messaging/Topology.java):

   ```java
   public static Declarables deliveryEvents() {
       return workQueue("delivery.events", EVENTS_EXCHANGE, "kitchen.started");
   }
   ```

   `workQueue` creates a durable queue with its own dead-letter queue `delivery.events.dlq`. Put the queue name
   into `Messaging` in contracts.

2. **Declare** it in the service's configuration class:

   ```java
   @Bean
   Declarables deliveryEventsQueue() {
       return Topology.deliveryEvents();
   }
   ```

3. **Listener**: transactional, idempotent, tolerant of unexpected types:

   ```java
   @RabbitListener(queues = Messaging.DELIVERY_EVENTS)
   @Transactional
   public void on(Event event, @Header(AmqpHeaders.MESSAGE_ID) String messageId) {
       if (!processed.firstDelivery(messageId)) {
           return; // redelivered duplicate
       }
       if (event instanceof KitchenStarted started) {
           // change state; publish follow-up events with PizzaPublisher in the same transaction
       }
   }
   ```

   Retries (3, exponential) and dead-lettering come from the platform defaults. Throwing an exception rolls
   back the transaction, including the `processed_message` row, so the message is retried.

4. **Table**: the service needs `processed_message` (and `outbox_message` if it publishes) in its Flyway
   migrations. Copy the DDL from an existing service.

5. **Test** with Testcontainers: publish the event with `PizzaPublisher`, then assert on the service's state or
   on a probe queue (`Topology.workQueue("test.probe", EVENTS_EXCHANGE, "…")`). See `KitchenTests`.

## Add a REST endpoint behind the gateway

1. **Controller** in the service, under the service's `/api/<area>` prefix. Errors as `ProblemDetail` with a
   stable `type`.
2. **Security** in the service's `SecurityFilterChain`: `hasRole("…")` / `hasAnyRole(…)`, or `permitAll()`
   for public reads. Roles come from Keycloak's `roles` claim (`customer`, `kitchen`, `admin`).
3. **Gateway route** in
   [`services/gateway/src/main/resources/application.yml`](../services/gateway/src/main/resources/application.yml),
   only if the path prefix is new:

   ```yaml
   - id: delivery
     uri: ${DELIVERY_URL:http://localhost:8085}
     predicates:
       - Path=/api/delivery/**
     filters:
       - TokenRelay=
   ```

   Everything under `/api/**` requires a session at the gateway. Truly public paths also need a `permitAll`
   rule in the gateway's `SecurityConfig`.
4. **Compose**: if you added a new `*_URL` variable, set it for the gateway in `docker-compose.yml`.
5. **Docs**: add the endpoint to [API.md](API.md).

## Add a new service

Example: a `loyalty` service that awards points for delivered orders.

1. **Module**: copy `services/kitchen` as a template (it has web, JPA, Flyway, RabbitMQ, security, actuator,
   OpenTelemetry and test dependencies). Rename the `artifactId`, package (`demo.slice.loyalty`) and
   application class, and add `<module>services/loyalty</module>` to the root `pom.xml`.
2. **Port and database** in `application.yml`:

   ```yaml
   server:
     port: 8087
   spring:
     application:
       name: loyalty
     datasource:
       url: ${DB_URL:jdbc:postgresql://localhost:5432/loyalty}
       username: ${DB_USER:loyalty}
       password: ${DB_PASSWORD:loyalty}
   ```

3. **Postgres**: add the database and user to [`infra/postgres/init.sql`](../infra/postgres/init.sql). For an
   existing volume create them by hand (`docker compose exec postgres psql -U postgres`) or
   `docker compose down -v`.
4. **Migrations**: `V1__…` with your tables plus `processed_message` (consumer) and `outbox_message`
   (publisher).
5. **Messaging**: declare your queue(s) with `Topology`, listen as in
   [Consume an event](#consume-an-event-in-a-service).
6. **Security**: a `SecurityFilterChain` like kitchen's: actuator health public, your API by role,
   everything else `denyAll()`.
7. **Compose**: add a service block. The Java image is built by the shared Dockerfile with a build argument:

   ```yaml
   loyalty:
     <<: *java-service
     build:
       <<: *java-build
       args:
         MODULE: loyalty
     environment:
       <<: *common-env
       DB_URL: jdbc:postgresql://postgres:5432/loyalty
     depends_on:
       postgres:
         condition: service_healthy
       rabbitmq:
         condition: service_healthy
     healthcheck:
       <<: *java-healthcheck
       test: ["CMD-SHELL", "wget -qO- http://localhost:8087/actuator/health/readiness | grep -q UP"]
   ```

8. **Gateway** (if it has an HTTP API): a route as above, and the health probe for the ops panel in
   `slice.ops.health` (gateway `application.yml`):

   ```yaml
   loyalty: ${LOYALTY_URL:http://localhost:8087}/actuator/health/readiness
   ```

9. **Observability** works without extra code: traces, metrics and logs flow to Grafana with
   `job="loyalty"`; the publish spans carry the order id.
10. **Docs**: services table in [ARCHITECTURE.md §4](ARCHITECTURE.md#4-services), ports in
    [DEVELOPMENT.md](DEVELOPMENT.md#option-b-infrastructure-in-docker-services-from-the-ide).

## Add a frontend page

1. **Feature folder** `frontend/src/features/<feature>/` with the page component and an API module using
   TanStack Query (`useQuery` / `useMutation` around `api()` from `lib/api.ts`, which adds the CSRF header and
   turns problem details into `ApiError`).
2. **Route** in [`frontend/src/main.tsx`](../frontend/src/main.tsx), lazy-loaded:

   ```tsx
   { path: "loyalty", lazy: async () => ({ Component: (await import("./features/loyalty/LoyaltyPage")).LoyaltyPage }) },
   ```

3. **Navigation** in [`components/Header.tsx`](../frontend/src/components/Header.tsx) (`MainNav`), with a
   role check via `hasRole(me.data, "…")` if needed.
4. **Live updates**: `useEventStream("/sse/me", (type, data) => …)` and invalidate the affected queries.
5. **Texts** in both `i18n/de.json` and `i18n/en.json`.
6. **Errors**: `problemMessage(error, t)` from `lib/problems.ts` maps known problem types to messages; add new
   types there.
7. `npm run build` (type check + build). For flows that matter, add an end-to-end test in `e2e/tests`.

## Add a translation or a language

- **A text**: add the key to both `frontend/src/i18n/de.json` and `en.json`. The keys must stay identical in
  both files.
- **A new language** (e.g. Italian):
  1. `frontend/src/i18n/it.json`, then register it in `frontend/src/i18n/index.ts` (`resources`,
     `LANGUAGES`) and `lib/utils.ts` / `lib/time.ts` (locale for number and date formats).
  2. Catalog data: add `"it"` to the JSONB names and descriptions with a new Flyway migration; the frontend falls
     back to English for missing languages.
  3. Keycloak: add `it` to `supportedLocales` in the realm and to `locales` in
     `infra/keycloak/themes/slice/login/theme.properties`, plus `messages_it.properties` and the demo hint in
     `slice.css`.
  4. The gateway passes `ui_locales` only for supported languages; extend `SUPPORTED_LANGUAGES` in its
     `SecurityConfig`.

## Add a metric and a dashboard panel

1. **Metric**: inject `MeterRegistry` and count or gauge. Business metrics are named `pizza.*`:

   ```java
   registry.counter("pizza.loyalty.points", "reason", "delivered").increment(points);
   ```

   For values read from the database, implement a `MeterBinder` with gauges (see `KitchenMetrics`).
2. **Find it** in Prometheus: dots become underscores, counters get `_total`, timers are in milliseconds,
   and the service is the `job` label, e.g. `sum by (reason) (rate(pizza_loyalty_points_total[5m]))`.
3. **Panel**: edit the dashboard in Grafana (it allows UI changes), then *Export → JSON* and save it to
   [`infra/grafana/dashboards/slice.json`](../infra/grafana/dashboards/slice.json). Grafana picks up the file
   again within seconds.
