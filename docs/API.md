# API reference

All HTTP traffic goes through the **gateway** on `http://localhost:8080`. The examples below are real
responses from a running system (shortened where marked).

## Authentication model

Slice is a Backend-for-Frontend setup (details: [ARCHITECTURE.md §7](ARCHITECTURE.md#7-security-keycloak)):

- The browser logs in by navigating to `/oauth2/authorization/keycloak?lang=de|en`. The gateway runs the OIDC
  authorization code flow with PKCE against Keycloak and keeps the tokens in its server-side session.
- The browser holds only an `HttpOnly` session cookie and a readable `XSRF-TOKEN` cookie.
- Mutating requests (`POST`, `PUT`, `DELETE`) must send the cookie's value in the `X-XSRF-TOKEN` header.
- For `/api/**` and `/sse/**` the gateway relays the access token to the services as `Authorization: Bearer …`.
  The services validate it themselves (issuer, audience `pizza-api`, signature) and read roles from the
  `roles` claim.
- An unauthenticated API call gets `401`, never a redirect. The same applies when Keycloak has ended the session
  in the meantime: the gateway invalidates its session and answers `401` (`urn:slice:gateway:session-expired`), and
  `/api/me` reports `authenticated: false`.

There is deliberately no token endpoint for scripts. To call the API from a shell, script the login with a
cookie jar (this is what the project's own smoke tests do):

```bash
J="-s -b jar.txt -c jar.txt"
curl $J -o /dev/null http://localhost:8080/api/me                       # get an XSRF-TOKEN cookie
AUTH=$(curl $J -o /dev/null -w '%{redirect_url}' 'http://localhost:8080/oauth2/authorization/keycloak?lang=en')
ACTION=$(curl $J "$AUTH" | grep -oE 'action="[^"]+"' | head -1 | sed 's/action="//;s/"$//;s/&amp;/\&/g')
CB=$(curl $J -o /dev/null -w '%{redirect_url}' --data-urlencode username=anna --data-urlencode password=pizza "$ACTION")
curl $J -o /dev/null "$CB"                                              # gateway exchanges the code
XSRF=$(grep XSRF-TOKEN jar.txt | awk '{print $7}')
curl $J http://localhost:8080/api/me
```

## Endpoints

| Method | Path | Access | Served by | Purpose |
|---|---|---|---|---|
| GET | `/api/me` | public | gateway | Who is logged in (always 200) |
| GET | `/api/config` | public | gateway | Runtime configuration for the SPA (map tiles) |
| GET | `/oauth2/authorization/keycloak?lang=` | public | gateway | Start the login (browser navigation) |
| POST | `/logout` | session + CSRF (form field `_csrf`) | gateway | End gateway and Keycloak session |
| GET | `/api/menu` | public | catalog | Whole menu; `?ids=a,b` for selected pizzas |
| GET | `/api/menu/{id}` | public | catalog | One pizza |
| POST | `/api/orders` | role `customer` | order | Place an order (starts the saga) |
| GET | `/api/orders` | authenticated | order | Own orders, newest first (admins: `?all=true`) |
| GET | `/api/orders/{id}` | owner or `admin` | order | One order with its status history |
| GET | `/api/kitchen/tickets` | `kitchen`, `admin` | kitchen | Kitchen board (ovens, tickets, server time) |
| GET | `/api/kitchen/ingredients` | `kitchen`, `admin` | kitchen | Ingredient stock |
| PUT | `/api/kitchen/ingredients/{name}` | `kitchen`, `admin` | kitchen | `{"available": false}` marks an ingredient out of stock |
| GET | `/api/delivery/pizzeria` | public | delivery | Pizzeria location |
| GET | `/api/delivery/orders/{orderId}` | owner, `kitchen`, `admin` | delivery | Delivery with route, courier and ETA |
| GET | `/api/delivery/couriers` | `kitchen`, `admin` | delivery | All couriers with positions |
| GET | `/api/ops/health` | `admin` | gateway | Health of every service, incl. outbox backlog |
| GET | `/api/ops/queues` | `admin` | gateway → RabbitMQ API | Queue depths, consumers, rates |
| POST | `/api/ops/queues/{name}/purge` | `admin` | gateway → RabbitMQ API | Empty a `*.dlq` queue (others are refused) |
| GET | `/sse/me` | authenticated | notification | Live events about the user's own orders |
| GET | `/sse/kitchen` | `kitchen`, `admin` | notification | Live events for the kitchen board |
| GET | `/sse/ops` | `admin` | notification | Every event on the bus |

Each service additionally exposes `/actuator/health/{liveness,readiness}` inside the Docker network; services
with a transactional outbox also expose `/actuator/health/outbox`.

## Examples

### `GET /api/menu` (first entry)

```json
{
  "id": "margherita",
  "name": { "de": "Margherita", "en": "Margherita" },
  "description": {
    "de": "Tomatensauce, Mozzarella und frisches Basilikum – der Klassiker.",
    "en": "Tomato sauce, mozzarella and fresh basil – the classic."
  },
  "priceCents": 950,
  "toppings": ["tomato", "mozzarella", "basil"],
  "tags": ["vegetarian"],
  "available": true,
  "missingIngredients": []
}
```

Translatable fields come in both languages; the client picks one. `available` is `false` and
`missingIngredients` lists the reason when the kitchen ran out of a topping.

### `GET /api/me`

```json
{
  "authenticated": true,
  "id": "9c2acd6c-936d-4b78-951b-86e8dec3ea82",
  "username": "anna",
  "name": "Anna Demo",
  "email": "anna@example.com",
  "roles": ["customer"]
}
```

Anonymous: `{"authenticated": false, "id": null, …, "roles": []}`.

### `POST /api/orders`

Request (`Content-Type: application/json`, header `X-XSRF-TOKEN`):

```json
{
  "items": [{ "pizzaId": "diavola", "quantity": 2 }],
  "address": { "label": "Graben 21, 1010 Wien", "lat": 48.2087, "lng": 16.3695 },
  "paymentMethod": "CARD_OK"
}
```

`paymentMethod` is `CARD_OK` (test card 4242) or `CARD_DECLINED` (test card 0002). Up to 20 lines, 1–10 per
line; the same pizza twice is merged. Response `201 Created` with `Location: /api/orders/{id}`:

```json
{
  "id": "b9701628-ac70-4a88-a753-c14943f36041",
  "status": "PAYMENT_PENDING",
  "cancelReason": null,
  "missingIngredients": null,
  "customerName": "Anna Demo",
  "items": [{
    "pizzaId": "diavola",
    "name": { "de": "Diavola", "en": "Diavola" },
    "toppings": ["tomato", "mozzarella", "spicy-salami", "chili"],
    "unitPriceCents": 1290,
    "quantity": 2
  }],
  "totalCents": 2580,
  "paymentMethod": "CARD_OK",
  "address": { "label": "Graben 21, 1010 Wien", "lat": 48.2087, "lng": 16.3695 },
  "courierName": null,
  "createdAt": "2026-12-06T18:08:16.619576697Z",
  "history": [{ "status": "PAYMENT_PENDING", "at": "2026-12-06T18:08:16.619576697Z" }]
}
```

Order statuses: `PAYMENT_PENDING`, `PAID`, `PREPARING`, `BAKED`, `OUT_FOR_DELIVERY`, `DELIVERED`,
`REFUND_PENDING`, `CANCELLED`. Cancel reasons: `PAYMENT_DECLINED`, `KITCHEN_REJECTED` (then
`missingIngredients` says why).

### `GET /api/kitchen/tickets` (one ticket shown)

```json
{
  "ovens": 3,
  "serverTime": "2026-12-06T18:08:25.722568919Z",
  "tickets": [{
    "id": "523d146f-dd48-41a3-a053-67fcf4c27c52",
    "orderId": "4ba01b9e-81d8-4df7-b133-e70b110a7663",
    "items": [{ "pizzaId": "capricciosa", "name": { "de": "Capricciosa", "en": "Capricciosa" },
                "toppings": ["tomato", "mozzarella", "ham", "mushrooms", "artichokes", "olives"], "quantity": 2 }],
    "status": "PICKED_UP",
    "oven": 3,
    "bakeMillis": 22000,
    "receivedAt": "2026-12-06T18:04:45.795333Z",
    "startedAt": "2026-12-06T18:05:05.161952Z",
    "readyAt": "2026-12-06T18:05:27.252900Z",
    "pickedUpAt": "2026-12-06T18:06:26.868591Z",
    "missingIngredients": null,
    "rejectedAt": null
  }]
}
```

Ticket statuses: `QUEUED`, `BAKING`, `READY`, `PICKED_UP`, `REJECTED`. `serverTime` lets clients draw oven
progress without trusting their own clock.

### `GET /api/delivery/orders/{orderId}` (route shortened)

```json
{
  "orderId": "b9701628-ac70-4a88-a753-c14943f36041",
  "status": "ON_THE_WAY",
  "addressLabel": "Graben 21, 1010 Wien",
  "destination": { "lat": 48.2087, "lng": 16.3695 },
  "pizzeria": { "lat": 48.2082, "lng": 16.3738 },
  "courier": { "id": "c2", "name": "Mia", "status": "DELIVERING", "position": { "lat": 48.2082, "lng": 16.3738 } },
  "route": [{ "lat": 48.2082, "lng": 16.3738 }, { "lat": 48.2087, "lng": 16.3738 }, { "lat": 48.2087, "lng": 16.3695 }],
  "etaSeconds": 7,
  "deliveredAt": null
}
```

Delivery statuses: `WAITING` (no courier free), `ASSIGNED`, `ON_THE_WAY`, `DELIVERED`. `404` until the order
has been handed to delivery.

### `GET /api/ops/health` (two entries shown)

```json
[
  { "name": "order", "status": "UP", "millis": 9, "outboxPending": 0 },
  { "name": "payment", "status": "UP", "millis": 8, "outboxPending": 0 }
]
```

`outboxPending` is `null` for services without a transactional outbox.

### `GET /api/ops/queues` (one entry shown)

```json
{ "name": "order.events", "messages": 0, "ready": 0, "unacked": 0, "consumers": 1, "exclusive": false,
  "publishRate": 0.0, "deliverRate": 0.0, "deadLetter": false }
```

## Errors

Errors are [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) problem details with a stable `type`:

```json
{
  "type": "urn:slice:order:pizza-unavailable",
  "title": "Pizza unavailable",
  "status": 422,
  "detail": "Pizza 'calzone' is not on the menu or sold out.",
  "pizzaId": "calzone"
}
```

| `type` | Status | When |
|---|---|---|
| `urn:slice:gateway:service-unavailable` | 503 | A service is not reachable (stopped container) |
| `urn:slice:gateway:session-expired` | 401 | The gateway can no longer get tokens for the session (Keycloak ended it, refresh rejected); the session is invalidated, log in again |
| `urn:slice:order:catalog-unavailable` | 503 | Placing an order while the catalog is down (circuit breaker) |
| `urn:slice:order:pizza-unavailable` | 422 | Unknown or sold-out pizza in the order |
| `urn:slice:order:order-not-found` | 404 | Unknown order, or someone else's |
| `urn:slice:catalog:pizza-not-found` | 404 | Unknown pizza id |
| `urn:slice:kitchen:unknown-ingredient` | 404 | Unknown ingredient name |
| `urn:slice:delivery:not-found` | 404 | No delivery (yet) for the order, or not yours |
| `urn:slice:gateway:not-a-dead-letter-queue` | 400 | Purge requested for a queue that is not a `*.dlq` |

Validation errors (`400`) and missing CSRF tokens (`403`) use Spring's standard problem details.

## Server-Sent Events

`GET /sse/me`, `/sse/kitchen` and `/sse/ops` stream `text/event-stream`. The **event name is the message
type**, the data is the event's JSON, the id is the message id. A `hello` event arrives on connect and a comment
line every 15 seconds keeps proxies from closing the stream. `EventSource` reconnects automatically.

```text
event:order.status-changed
data: {"orderId":"b9701628-…","customerId":"9c2acd6c-…","status":"PAID","previousStatus":"PAYMENT_PENDING","cancelReason":null,"at":"2026-12-06T18:08:17.842351985Z"}

event:delivery.position
data: {"orderId":"b9701628-…","courierId":"c2","customerId":"9c2acd6c-…","lat":48.2087,"lng":16.373791537072986,"etaSeconds":6}
```

| Stream | Receives |
|---|---|
| `/sse/me` | Events carrying the user's `customerId`: `order.status-changed`, `delivery.assigned`, `delivery.picked-up`, `delivery.position`, `delivery.delivered` |
| `/sse/kitchen` | `kitchen.*` (incl. `kitchen.stock.changed`), `delivery.picked-up`, `order.status-changed` |
| `/sse/ops` | Everything |

```js
const events = new EventSource("/sse/me", { withCredentials: true });
events.addEventListener("order.status-changed", (e) => console.log(JSON.parse(e.data)));
```

## Messages (RabbitMQ)

Services talk to each other through two topic exchanges, `pizza.commands` and `pizza.events`, with a
dead-letter exchange `pizza.dlx`. The full message catalog (type, producer, consumers, payload) is in
[ARCHITECTURE.md §6.2](ARCHITECTURE.md#62-message-catalog); the records live in
[`libs/contracts`](../libs/contracts/src/main/java/demo/slice/contracts).

Every message carries these AMQP properties and headers:

| Property / header | Value |
|---|---|
| routing key, `type`, `__TypeId__` | The type name, e.g. `payment.authorize` |
| `message_id` | UUID, fixed when the message is written to the outbox; consumers de-duplicate by it |
| `correlation_id` | The order id (if the message is about an order) |
| `app_id` | Producing service |
| `content_type` | `application/json` |
| `traceparent` | W3C trace context, so a consumer's spans continue the producer's trace |
