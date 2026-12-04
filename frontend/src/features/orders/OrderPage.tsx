import type { ReactNode } from "react";
import { ArrowLeft, Bike, Check, CreditCard, MapPin, RotateCcw, Undo2, Waypoints, XCircle } from "lucide-react";
import { useTranslation } from "react-i18next";
import { Link, useParams } from "react-router";
import { PizzaIllustration } from "../../components/PizzaIllustration";
import { useLang } from "../../i18n";
import { ApiError } from "../../lib/api";
import { hasRole, useMe } from "../../lib/auth";
import { traceSearchUrl } from "../../lib/links";
import { useLiveStatus } from "../../lib/live";
import { ingredientList } from "../../lib/ingredients";
import { formatDateTime, formatTime, shortId } from "../../lib/time";
import { cn, formatPrice, pick } from "../../lib/utils";
import { DeliveryMap } from "./DeliveryMap";
import { OrderProgress } from "./OrderProgress";
import { OrderStatusBadge } from "./OrderStatusBadge";
import { useOrder, type Order, type OrderStatus } from "./ordersApi";

const DELIVERY_STATUSES: OrderStatus[] = ["BAKED", "OUT_FOR_DELIVERY", "DELIVERED"];

export function OrderPage() {
  const { id } = useParams();
  const { t } = useTranslation();
  const lang = useLang();
  const order = useOrder(id);
  const live = useLiveStatus((s) => s.connected);
  const me = useMe();

  if (order.isPending) return <div className="mx-auto h-[32rem] max-w-5xl animate-pulse px-4 py-10" />;
  if (order.isError) {
    const notFound = order.error instanceof ApiError && order.error.status === 404;
    return <p className="mx-auto max-w-5xl px-4 py-24 text-center text-stone-600">{notFound ? t("order.notFound") : t("errors.generic")}</p>;
  }
  const o = order.data;

  return (
    <div className="mx-auto max-w-5xl px-4 py-10 sm:px-6">
      <Link to="/orders" className="inline-flex items-center gap-1.5 text-sm font-semibold text-stone-500 hover:text-crust">
        <ArrowLeft className="size-4" />
        {t("orders.title")}
      </Link>
      <div className="mt-3 flex flex-wrap items-center gap-3">
        <h1 className="font-display text-4xl font-bold tracking-tight text-crust">{t("order.title", { id: shortId(o.id) })}</h1>
        <OrderStatusBadge status={o.status} />
        {live && (
          <span className="inline-flex items-center gap-1.5 text-xs font-semibold text-emerald-700" title={t("nav.liveHint")}>
            <span className="size-2 animate-pulse rounded-full bg-emerald-500" />
            {t("nav.live")}
          </span>
        )}
      </div>
      <p className="mt-1 flex flex-wrap items-center gap-3 text-sm text-stone-500">
        {t("order.placedAt", { time: formatDateTime(o.createdAt, lang) })}
        {hasRole(me.data, "admin") && (
          <a href={traceSearchUrl(o.id)} target="_blank" rel="noreferrer" className="inline-flex items-center gap-1 font-semibold text-brand-700 hover:underline">
            <Waypoints className="size-3.5" />
            {t("order.trace")}
          </a>
        )}
      </p>

      <div className="mt-8 grid gap-6 lg:grid-cols-[1fr_20rem]">
        <div className="space-y-6">
          {DELIVERY_STATUSES.includes(o.status) ? <DeliveryMap order={o} /> : <StatusStage order={o} />}
          <div className="rounded-3xl bg-white p-6 shadow-sm ring-1 ring-stone-200/70">
            {o.cancelReason ? <OrderTimeline order={o} /> : <OrderProgress order={o} />}
          </div>
        </div>

        <aside className="h-fit space-y-5 rounded-3xl bg-white p-6 shadow-sm ring-1 ring-stone-200/70">
          <div>
            <h2 className="text-xs font-bold uppercase tracking-wider text-stone-500">{t("order.items")}</h2>
            <ul className="mt-3 space-y-3">
              {o.items.map((item) => (
                <li key={item.pizzaId} className="flex items-center gap-3">
                  <PizzaIllustration toppings={item.toppings} seed={item.pizzaId} className="size-10 shrink-0 drop-shadow-sm" />
                  <span className="flex-1 text-sm">
                    <span className="font-semibold text-crust">{item.quantity}×</span> {pick(item.name, lang)}
                  </span>
                  <span className="text-sm tabular-nums text-stone-600">{formatPrice(item.unitPriceCents * item.quantity, lang)}</span>
                </li>
              ))}
            </ul>
            <div className="mt-4 flex justify-between border-t border-stone-100 pt-3 font-semibold text-crust">
              <span>{t("order.total")}</span>
              <span className="tabular-nums">{formatPrice(o.totalCents, lang)}</span>
            </div>
          </div>
          <Detail icon={<MapPin className="size-4" />} label={t("order.address")} value={o.address.label} />
          <Detail
            icon={<CreditCard className="size-4" />}
            label={t("order.payment")}
            value={t(o.paymentMethod === "CARD_OK" ? "checkout.cardOk" : "checkout.cardDeclined")}
          />
          {o.courierName && <Detail icon={<Bike className="size-4" />} label="" value={t("order.courier", { name: o.courierName })} />}
        </aside>
      </div>
    </div>
  );
}

/** The big picture at the top: what is happening to the pizza right now. */
function StatusStage({ order }: { order: Order }) {
  const { t } = useTranslation();
  const lang = useLang();
  const first = order.items[0];
  const cancelled = order.status === "CANCELLED";
  const baking = order.status === "PREPARING";

  return (
    <div
      className={cn(
        "relative overflow-hidden rounded-3xl p-8 text-center shadow-sm ring-1",
        order.cancelReason ? "bg-stone-100 ring-stone-200" : "bg-gradient-to-br from-dough via-white to-brand-50 ring-stone-200/70",
      )}
    >
      <div className="relative mx-auto size-44">
        {baking && (
          <div className="absolute -inset-6 animate-flame rounded-full bg-[radial-gradient(circle,rgba(249,115,22,0.45),rgba(220,38,38,0.15)_55%,transparent_70%)]" aria-hidden />
        )}
        <PizzaIllustration
          toppings={first.toppings}
          seed={first.pizzaId}
          className={cn(
            "relative size-full transition-all duration-700",
            baking && "motion-safe:animate-[spin_12s_linear_infinite]",
            order.status === "PAYMENT_PENDING" && "scale-90 opacity-60",
            order.cancelReason && "opacity-40 grayscale",
          )}
        />
        {cancelled && <XCircle className="absolute -right-2 -top-2 size-10 text-brand-600" aria-hidden />}
        {order.status === "REFUND_PENDING" && (
          <RotateCcw className="absolute -right-2 -top-2 size-10 animate-spin text-brand-500 [animation-direction:reverse]" aria-hidden />
        )}
      </div>
      <h2 className="mt-6 font-display text-2xl font-semibold text-crust">{t(`order.headline.${order.status}`)}</h2>
      {order.cancelReason && (
        <p className="mx-auto mt-2 max-w-md text-stone-600">
          {t(`order.cancel.${order.cancelReason}${order.status === "REFUND_PENDING" ? "_PENDING" : ""}`, {
            list: ingredientList(order.missingIngredients, t, lang),
          })}
        </p>
      )}
    </div>
  );
}

function Detail({ icon, label, value }: { icon: ReactNode; label: string; value: string }) {
  return (
    <div>
      {label && <h2 className="text-xs font-bold uppercase tracking-wider text-stone-500">{label}</h2>}
      <p className="mt-1 flex items-center gap-2 text-sm text-crust">
        <span className="text-stone-400">{icon}</span>
        {value}
      </p>
    </div>
  );
}

/** For orders that left the happy path: the actual sequence of steps, including the compensation. */
function OrderTimeline({ order }: { order: Order }) {
  const { t } = useTranslation();
  const lang = useLang();
  const compensated = order.history.some((h) => h.status === "REFUND_PENDING");
  return (
    <div>
      <h2 className="text-xs font-bold uppercase tracking-wider text-stone-500">{t("order.timelineTitle")}</h2>
      <ol className="mt-4 space-y-0">
        {order.history.map((step, i) => {
          const undo = step.status === "REFUND_PENDING" || step.status === "CANCELLED";
          return (
            <li key={i} className="relative flex gap-3 pb-5 last:pb-0">
              {i < order.history.length - 1 && <span aria-hidden className="absolute left-[11px] top-6 h-full w-0.5 bg-stone-200" />}
              <span
                className={cn(
                  "relative z-10 mt-0.5 grid size-6 shrink-0 place-items-center rounded-full",
                  undo ? "bg-brand-100 text-brand-700" : "bg-emerald-100 text-emerald-700",
                )}
              >
                {undo ? <Undo2 className="size-3.5" /> : <Check className="size-3.5" />}
              </span>
              <div className="flex flex-1 flex-wrap items-baseline justify-between gap-x-3">
                <span className="text-sm font-semibold text-crust">{t(`order.timeline.${step.status}`)}</span>
                <span className="text-xs tabular-nums text-stone-500">{formatTime(step.at, lang)}</span>
              </div>
            </li>
          );
        })}
      </ol>
      {compensated && <p className="mt-4 rounded-xl bg-stone-50 p-3 text-xs text-stone-600">{t("order.compensation")}</p>}
    </div>
  );
}
