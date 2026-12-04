import { useQueryClient } from "@tanstack/react-query";
import { Activity, ExternalLink, Gauge, Inbox, Radio, Rocket, Send, ShieldAlert, Trash2, Waypoints } from "lucide-react";
import { useState, type ReactNode } from "react";
import { useTranslation } from "react-i18next";
import { Link } from "react-router";
import { Marker } from "react-leaflet";
import { courierIcon, pizzeriaIcon, SliceMap } from "../../components/map/SliceMap";
import { Button } from "../../components/ui/button";
import { hasRole, useMe } from "../../lib/auth";
import { DASHBOARD_URL, GRAFANA_URL, KEYCLOAK_URL, RABBITMQ_URL, traceSearchUrl } from "../../lib/links";
import { useEventStream, type EventType } from "../../lib/live";
import { shortId } from "../../lib/time";
import { cn } from "../../lib/utils";
import { usePizzeria, type DeliveryPositionEvent } from "../delivery/deliveryApi";
import { useMenu } from "../menu/menuApi";
import { useCouriers, useHealth, usePurge, useQueues } from "./opsApi";
import { rushHour } from "./rushHour";

type FeedEntry = { id: number; at: Date; type: EventType; orderId: string | null; detail: string };

const DOMAIN_COLORS: Record<string, string> = {
  payment: "bg-violet-100 text-violet-800",
  kitchen: "bg-orange-100 text-orange-800",
  delivery: "bg-sky-100 text-sky-800",
  order: "bg-emerald-100 text-emerald-800",
};

let feedId = 0;

/** Admin cockpit: health, queues, couriers, the live message bus – and a button to cause some load. */
export function OpsPage() {
  const { t } = useTranslation();
  const me = useMe();
  const admin = hasRole(me.data, "admin");
  const queryClient = useQueryClient();
  const [feed, setFeed] = useState<FeedEntry[]>([]);
  const [showPositions, setShowPositions] = useState(false);
  const [positions, setPositions] = useState<Record<string, DeliveryPositionEvent>>({});

  const live = useEventStream(admin ? "/sse/ops" : null, (type, data) => {
    if (type === "hello") return;
    const event = data as Record<string, unknown> & { orderId?: string | null };
    if (type === "delivery.position") {
      const p = data as DeliveryPositionEvent;
      setPositions((current) => ({ ...current, [p.courierId]: p }));
      if (!showPositions) return;
    }
    if (type.startsWith("delivery.") && type !== "delivery.position") queryClient.invalidateQueries({ queryKey: ["ops", "couriers"] });
    setFeed((current) =>
      [{ id: ++feedId, at: new Date(), type, orderId: event.orderId ?? null, detail: describe(type, event) }, ...current].slice(0, 60),
    );
  });

  if (me.isPending) return <div className="mx-auto h-96 max-w-6xl animate-pulse px-4 py-10" />;
  if (!admin) {
    return (
      <div className="mx-auto flex max-w-md flex-col items-center px-4 py-24 text-center">
        <span className="grid size-16 place-items-center rounded-full bg-dough text-brand-700">
          <ShieldAlert className="size-7" />
        </span>
        <p className="mt-4 text-stone-600">{t("ops.noAccess")}</p>
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-7xl px-4 py-10 sm:px-6">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="flex items-center gap-3 font-display text-4xl font-bold tracking-tight text-crust">
            <Gauge className="size-8 text-brand-600" />
            {t("ops.title")}
          </h1>
          <p className="mt-1 text-stone-600">{t("ops.subtitle")}</p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          {live && (
            <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-50 px-3 py-1 text-xs font-semibold text-emerald-700 ring-1 ring-emerald-200">
              <span className="size-2 animate-pulse rounded-full bg-emerald-500" />
              {t("nav.live")}
            </span>
          )}
          <RushHourButton />
        </div>
      </div>

      <div className="mt-8 grid gap-6 lg:grid-cols-[1fr_22rem]">
        <div className="space-y-6">
          <HealthPanel />
          <QueuePanel />
          <CourierPanel positions={positions} />
        </div>
        <div className="space-y-6">
          <LinksPanel />
          <section className="rounded-3xl bg-white p-5 shadow-sm ring-1 ring-stone-200/70">
            <div className="flex items-center justify-between">
              <PanelTitle icon={<Radio className="size-4" />} title={t("ops.feed")} />
              <label className="flex items-center gap-1.5 text-xs text-stone-500">
                <input type="checkbox" checked={showPositions} onChange={(e) => setShowPositions(e.target.checked)} className="accent-brand-600" />
                {t("ops.showPositions")}
              </label>
            </div>
            <ol className="mt-3 max-h-[46rem] space-y-1.5 overflow-y-auto pr-1">
              {feed.length === 0 && <li className="py-6 text-center text-sm text-stone-400">{t("ops.feedEmpty")}</li>}
              {feed.map((entry) => (
                <li key={entry.id} className="animate-toast-in rounded-xl bg-stone-50 px-3 py-2 text-xs">
                  <div className="flex items-center justify-between gap-2">
                    <span className={cn("rounded-full px-2 py-0.5 font-mono font-semibold", DOMAIN_COLORS[entry.type.split(".")[0]])}>
                      {entry.type}
                    </span>
                    <span className="tabular-nums text-stone-400">{entry.at.toLocaleTimeString()}</span>
                  </div>
                  <div className="mt-1 flex items-center justify-between gap-2 text-stone-600">
                    <span className="truncate">
                      {entry.orderId && (
                        <Link to={`/orders/${entry.orderId}`} className="font-mono font-semibold text-crust hover:underline">
                          #{shortId(entry.orderId)}
                        </Link>
                      )}{" "}
                      {entry.detail}
                    </span>
                    {entry.orderId && (
                      <a href={traceSearchUrl(entry.orderId)} target="_blank" rel="noreferrer" className="shrink-0 font-semibold text-brand-700 hover:underline">
                        {t("ops.trace")}
                      </a>
                    )}
                  </div>
                </li>
              ))}
            </ol>
          </section>
        </div>
      </div>
    </div>
  );
}

function describe(type: EventType, e: Record<string, unknown>): string {
  switch (type) {
    case "order.status-changed":
      return `${e.previousStatus ?? "–"} → ${e.status}${e.cancelReason ? ` (${e.cancelReason})` : ""}`;
    case "kitchen.started":
      return `oven ${e.oven}`;
    case "kitchen.rejected":
      return `missing ${(e.missingIngredients as string[]).join(", ")}`;
    case "kitchen.stock.changed":
      return `${e.ingredient} ${e.available ? "back" : "OUT"}`;
    case "delivery.assigned":
      return `${e.courierName}`;
    case "delivery.position":
      return `${e.courierId} ${Number(e.lat).toFixed(4)}, ${Number(e.lng).toFixed(4)} · ${e.etaSeconds}s`;
    case "payment.declined":
      return `${e.reason}`;
    default:
      return "";
  }
}

function PanelTitle({ icon, title, extra }: { icon: ReactNode; title: string; extra?: ReactNode }) {
  return (
    <h2 className="flex items-center gap-2 text-sm font-bold uppercase tracking-wider text-stone-600">
      {icon}
      {title}
      {extra}
    </h2>
  );
}

function HealthPanel() {
  const { t } = useTranslation();
  const health = useHealth();
  return (
    <section className="rounded-3xl bg-white p-5 shadow-sm ring-1 ring-stone-200/70">
      <PanelTitle icon={<Activity className="size-4" />} title={t("ops.health")} />
      <div className="mt-4 grid grid-cols-2 gap-2 sm:grid-cols-3 xl:grid-cols-5">
        {(health.data ?? []).map((service) => (
          <div
            key={service.name}
            className={cn(
              "rounded-2xl px-3 py-2.5 ring-1 transition-colors",
              service.status === "UP" ? "bg-emerald-50/60 ring-emerald-200" : "bg-brand-50 ring-brand-300",
            )}
          >
            <div className="flex items-center gap-2">
              <span className={cn("size-2.5 rounded-full", service.status === "UP" ? "bg-emerald-500" : "animate-pulse bg-brand-600")} />
              <span className="font-semibold text-crust">{service.name}</span>
            </div>
            <p className="mt-0.5 text-xs tabular-nums text-stone-500">
              {service.status === "UP" ? `${service.millis} ms` : t("ops.down")}
            </p>
            {service.outboxPending !== null && (
              <p
                title={t("ops.outboxHint")}
                className={cn(
                  "mt-1 inline-flex items-center gap-1 rounded-full px-1.5 py-0.5 text-[11px] font-semibold tabular-nums",
                  service.outboxPending > 0 ? "bg-amber-200 text-amber-900" : "bg-white/70 text-stone-500",
                )}
              >
                <Send className="size-3" />
                {t("ops.outbox", { count: service.outboxPending })}
              </p>
            )}
          </div>
        ))}
      </div>
    </section>
  );
}

function QueuePanel() {
  const { t } = useTranslation();
  const queues = useQueues();
  const purge = usePurge();
  return (
    <section className="rounded-3xl bg-white p-5 shadow-sm ring-1 ring-stone-200/70">
      <PanelTitle icon={<Inbox className="size-4" />} title={t("ops.queues")} />
      <div className="mt-3 overflow-x-auto">
        <table className="w-full text-sm">
          <thead>
            <tr className="text-left text-xs uppercase tracking-wider text-stone-400">
              <th className="py-2 pr-3 font-semibold">{t("ops.queue")}</th>
              <th className="px-3 text-right font-semibold">{t("ops.ready")}</th>
              <th className="px-3 text-right font-semibold">{t("ops.unacked")}</th>
              <th className="px-3 text-right font-semibold">{t("ops.consumers")}</th>
              <th className="px-3 text-right font-semibold">{t("ops.inRate")}</th>
              <th className="px-3 text-right font-semibold">{t("ops.outRate")}</th>
              <th />
            </tr>
          </thead>
          <tbody className="divide-y divide-stone-100">
            {(queues.data ?? []).map((q) => {
              const deadLetters = q.deadLetter && q.messages > 0;
              const stuck = !q.deadLetter && q.ready > 0 && q.consumers === 0;
              return (
                <tr key={q.name} className={cn(deadLetters && "bg-brand-50", stuck && "bg-amber-50", q.deadLetter && !deadLetters && "text-stone-400")}>
                  <td className="py-2 pr-3 font-mono text-xs">
                    {q.exclusive ? "notification.* " : q.name}
                    {q.exclusive && <span className="ml-1 rounded bg-stone-100 px-1.5 py-0.5 font-sans text-[10px] text-stone-500">{t("ops.exclusive")}</span>}
                    {stuck && <span className="ml-1 rounded bg-amber-200 px-1.5 py-0.5 font-sans text-[10px] font-semibold text-amber-900">{t("ops.noConsumer")}</span>}
                  </td>
                  <td className={cn("px-3 text-right tabular-nums", q.ready > 0 && "font-bold text-crust")}>{q.ready}</td>
                  <td className="px-3 text-right tabular-nums">{q.unacked}</td>
                  <td className={cn("px-3 text-right tabular-nums", !q.deadLetter && q.consumers === 0 && "font-bold text-amber-700")}>{q.consumers}</td>
                  <td className="px-3 text-right tabular-nums text-stone-500">{q.publishRate.toFixed(1)}</td>
                  <td className="px-3 text-right tabular-nums text-stone-500">{q.deliverRate.toFixed(1)}</td>
                  <td className="pl-2 text-right">
                    {deadLetters && (
                      <button
                        type="button"
                        onClick={() => purge.mutate(q.name)}
                        title={t("ops.purge")}
                        className="inline-flex items-center gap-1 rounded-full bg-white px-2 py-1 text-xs font-semibold text-brand-700 ring-1 ring-brand-200 hover:bg-brand-50"
                      >
                        <Trash2 className="size-3.5" />
                        {t("ops.purge")}
                      </button>
                    )}
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
      <p className="mt-3 text-xs text-stone-500">{t("ops.queueHint")}</p>
    </section>
  );
}

function CourierPanel({ positions }: { positions: Record<string, DeliveryPositionEvent> }) {
  const { t } = useTranslation();
  const pizzeria = usePizzeria();
  const couriers = useCouriers();
  if (!pizzeria.data) return null;
  return (
    <section className="rounded-3xl bg-white p-5 shadow-sm ring-1 ring-stone-200/70">
      <PanelTitle icon={<Waypoints className="size-4" />} title={t("ops.couriers")} />
      <div className="mt-3 flex flex-wrap gap-2 text-xs">
        {(couriers.data ?? []).map((c) => (
          <span key={c.id} className="rounded-full bg-stone-100 px-2.5 py-1 font-semibold text-stone-700">
            {c.name} · {t(`ops.courierStatus.${c.status}`)}
          </span>
        ))}
      </div>
      <SliceMap center={[pizzeria.data.lat, pizzeria.data.lng]} zoom={13} className="mt-3 h-80">
        <Marker position={[pizzeria.data.lat, pizzeria.data.lng]} icon={pizzeriaIcon} />
        {(couriers.data ?? []).filter((c) => c.status !== "IDLE").map((c) => {
          // waiting couriers would all sit on top of the pizzeria marker; the chips above list them
          const live = positions[c.id];
          const position = live ? { lat: live.lat, lng: live.lng } : c.position;
          return <Marker key={c.id} position={[position.lat, position.lng]} icon={courierIcon(c.name)} zIndexOffset={1000} />;
        })}
      </SliceMap>
    </section>
  );
}

function LinksPanel() {
  const { t } = useTranslation();
  const links = [
    { href: DASHBOARD_URL, label: t("ops.links.dashboard") },
    { href: `${GRAFANA_URL}/explore`, label: t("ops.links.explore") },
    { href: RABBITMQ_URL, label: t("ops.links.rabbitmq") },
    { href: KEYCLOAK_URL, label: t("ops.links.keycloak") },
  ];
  return (
    <section className="rounded-3xl bg-crust p-5 text-cream shadow-sm">
      <h2 className="text-sm font-bold uppercase tracking-wider text-cream/70">{t("ops.tools")}</h2>
      <ul className="mt-3 space-y-1.5">
        {links.map((link) => (
          <li key={link.href}>
            <a href={link.href} target="_blank" rel="noreferrer" className="flex items-center justify-between rounded-xl px-3 py-2 text-sm font-semibold hover:bg-white/10">
              {link.label}
              <ExternalLink className="size-4 opacity-60" />
            </a>
          </li>
        ))}
      </ul>
    </section>
  );
}

function RushHourButton() {
  const { t } = useTranslation();
  const menu = useMenu();
  const [sent, setSent] = useState<number | null>(null);
  const count = 12;
  const running = sent !== null && sent < count;

  const start = async () => {
    setSent(0);
    try {
      await rushHour(menu.data ?? [], count, setSent);
    } finally {
      setTimeout(() => setSent(null), 2500);
    }
  };

  return (
    <Button onClick={start} disabled={running || !menu.data}>
      <Rocket />
      {sent === null ? t("ops.rushHour", { count }) : t("ops.rushHourProgress", { sent, count })}
    </Button>
  );
}
