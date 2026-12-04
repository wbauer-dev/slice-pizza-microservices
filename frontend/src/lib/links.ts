/** Where the demo's infrastructure UIs live (docker-compose.yml ports). */
export const GRAFANA_URL = import.meta.env.VITE_GRAFANA_URL ?? "http://localhost:3000";
export const RABBITMQ_URL = import.meta.env.VITE_RABBITMQ_URL ?? "http://localhost:15672";
export const KEYCLOAK_URL = import.meta.env.VITE_KEYCLOAK_URL ?? "http://localhost:8180/admin/master/console/#/pizza";

/** Grafana Explore → Tempo, searching every trace an order was part of (span attribute order.id). */
export function traceSearchUrl(orderId: string): string {
  const panes = {
    a: {
      datasource: "tempo",
      queries: [
        {
          refId: "A",
          datasource: { type: "tempo", uid: "tempo" },
          queryType: "traceql",
          query: `{span.order.id="${orderId}"}`,
          limit: 20,
          tableType: "traces",
        },
      ],
      range: { from: "now-3h", to: "now" },
    },
  };
  return `${GRAFANA_URL}/explore?schemaVersion=1&orgId=1&panes=${encodeURIComponent(JSON.stringify(panes))}`;
}

export const DASHBOARD_URL = `${GRAFANA_URL}/d/slice/slice`;
