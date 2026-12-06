# Troubleshooting

## A port is already in use

`Bind for 0.0.0.0:8080 failed: port is already allocated`: another process uses one of 8080 (app), 8180
(Keycloak), 3000 (Grafana), 5432 (Postgres), 5672/15672 (RabbitMQ) or 4317/4318 (OTLP).

Find it with `sudo ss -ltnp | grep 8080` (Linux) or `lsof -i :8080` (macOS). Stop it, or change the host
side of the mapping in `docker-compose.yml`. Changing **8080 or 8180** also needs the URL changes below.

## Running on another host or port

The browser-facing URLs are baked into Keycloak's configuration and the token issuer. For e.g.
`http://demo.example.com:8080` change:

| Where | What |
|---|---|
| `docker-compose.yml` → `keycloak` | `KC_HOSTNAME: http://demo.example.com:8180` |
| `docker-compose.yml` → `x-common-env` | `KEYCLOAK_PUBLIC_URL: http://demo.example.com:8180` |
| `infra/keycloak/realm-pizza.json` → client `pizza-gateway` | `rootUrl`, `redirectUris`, `post.logout.redirect.uris` |
| Existing realm | Same client settings in the Keycloak admin console (the JSON is imported only once) |
| Ops panel links (optional) | Build the frontend with `VITE_GRAFANA_URL`, `VITE_RABBITMQ_URL`, `VITE_KEYCLOAK_URL` (see `frontend/src/lib/links.ts`) |

Everything is plain HTTP and uses demo credentials, so don't expose it to the internet as it is. See
[SECURITY.md](../SECURITY.md).

## A container is unhealthy or restarts

```bash
docker compose ps
docker compose logs --tail 100 <service>
```

| Symptom | Likely cause |
|---|---|
| Java service exits with code 137 | Out of memory: give Docker at least 6 GB |
| Services can't reach the database right after the first start | Postgres is still initialising; health checks retry. If it persists, `docker compose down -v` |
| `keycloak` unhealthy for minutes | First start imports the realm and builds its database; give it up to 2 minutes. Check `docker compose logs keycloak` |
| `keycloak-config` shows `exited (1)` | Keycloak was not reachable yet; `docker compose up -d keycloak-config` runs it again |
| Build fails while downloading dependencies | Network or proxy problem during `docker compose build`; retry, or configure Docker's proxy settings |

## Login problems

| Symptom | Cause and fix |
|---|---|
| Redirected to Keycloak, then "Invalid parameter: redirect_uri" | You use a different host or port than `localhost:8080` / `:5173`; see [Running on another host or port](#running-on-another-host-or-port) |
| Logged out again immediately, or login loops | Several users in the same browser share one session cookie; use private windows or different browsers. Clearing the cookies for `localhost` also helps |
| "Your session has ended" toast, suddenly logged out | The gateway restarted (sessions live in its memory), the session expired, or the Keycloak session ended (Keycloak restart in dev mode, logout elsewhere; noticed when the 5-minute access token runs out). The app noticed the first 401, switched to "logged out" and stopped polling; log in again |
| Many 401 errors in the browser console | Fixed in the app: a lost session now causes one 401 and a logout instead of failing polls. If you still see them, reload the page once to get the current frontend |
| Services answer 401 although logged in | Token issuer mismatch: `KC_HOSTNAME` and `KEYCLOAK_PUBLIC_URL` must be the URL the browser uses for Keycloak |

## The map shows "Access blocked" or nothing

- **"403 Access blocked" tiles**: OpenStreetMap requires a `Referer`; Slice sends one
  (`Referrer-Policy: strict-origin-when-cross-origin`). If a proxy or browser extension strips it, use another
  tile server (`MAP_TILE_URL`) or `MAP_TILE_URL=none`.
- **Grid with distance rings instead of a map**: the tiles were unreachable (blocked or offline), so the app
  switched to its offline view; the rest of the app works the same. The decision is remembered for the browser
  session; open a new tab after fixing the network.
- Your own tile server: `MAP_TILE_URL='https://tiles.example.com/{z}/{x}/{y}.png' MAP_TILE_ATTRIBUTION='© …' docker compose up -d gateway`.

## An order doesn't move on

Open the ops panel (`admin`) and follow the order's path:

| Status stuck at | Check |
|---|---|
| `PAYMENT_PENDING` | Is `payment` up? Does the order service show **Outbox > 0** (RabbitMQ down)? `payment.commands` waiting without consumer? |
| `PAID` | Kitchen queue: probably just busy (look at the kitchen board). `kitchen.commands` without consumer = kitchen down |
| `BAKED` | All couriers busy (*Couriers* on the ops panel), or `delivery` down (`delivery.commands` yellow) |
| Any | Red `*.dlq` queue: a message failed three times. Get it in the RabbitMQ UI, read the service's log for the exception |

The **Trace** link on the ops panel shows exactly where the order's messages went.

## Tests

| Symptom | Fix |
|---|---|
| `Could not find a valid Docker environment` | Testcontainers needs a running Docker daemon your user can access |
| Tests fail with odd class or bean errors after switching branches | `./mvnw clean verify` |
| End-to-end test times out at "on the way" | The stack was busy (e.g. a rush hour); couriers were legitimately occupied. Run again on an idle stack |
| `npx playwright test` can't find a browser | `npx playwright install chromium`, or use your Chrome: `PW_CHANNEL=chrome` |

## Start from scratch

```bash
docker compose down -v --remove-orphans
docker compose build --no-cache    # only if images themselves are suspect
docker compose up -d
```
