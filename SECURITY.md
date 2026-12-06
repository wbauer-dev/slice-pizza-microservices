# Security policy

## A demo, not a production system

Slice demonstrates architecture patterns on a developer machine. It is **not hardened for production or the
public internet**. Known, intentional shortcuts:

- **Demo credentials** are committed: Keycloak (`admin`/`admin`, demo users with password `pizza`), the
  gateway's client secret, RabbitMQ (`pizza`/`pizza`), Postgres users.
- **Plain HTTP** everywhere; Keycloak runs in development mode.
- **Grafana** allows anonymous admin access; actuator health details are visible inside the Docker network.
- **Sessions** live in memory in a single gateway instance.
- **Simulated payments**: there is no real payment provider, and no real personal data is processed.

Do not deploy it as is, and do not reuse the demo credentials anywhere.

## Reporting a vulnerability

If you find a vulnerability in the code that goes beyond the shortcuts above (for example, a way to see
another user's orders, bypass a role check, or break the BFF's cookie and token handling), please report it
**privately** through GitHub: *Security* tab → *Report a vulnerability*. Please don't open a public issue.

You can expect an acknowledgement within a few days. Fixes are released on the `main` branch; there are no
maintained release branches.
