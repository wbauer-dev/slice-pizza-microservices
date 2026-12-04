import type { ReactNode } from "react";
import { ArrowLeft, Bike, CreditCard, MapPin, XCircle } from "lucide-react";
import { useTranslation } from "react-i18next";
import { Link, useParams } from "react-router";
import { PizzaIllustration } from "../../components/PizzaIllustration";
import { useLang } from "../../i18n";
import { ApiError } from "../../lib/api";
import { useLiveStatus } from "../../lib/live";
import { formatDateTime, shortId } from "../../lib/time";
import { cn, formatPrice, pick } from "../../lib/utils";
import { OrderProgress } from "./OrderProgress";
import { OrderStatusBadge } from "./OrderStatusBadge";
import { useOrder, type Order } from "./ordersApi";

export function OrderPage() {
  const { id } = useParams();
  const { t } = useTranslation();
  const lang = useLang();
  const order = useOrder(id);
  const live = useLiveStatus((s) => s.connected);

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
      <p className="mt-1 text-sm text-stone-500">{t("order.placedAt", { time: formatDateTime(o.createdAt, lang) })}</p>

      <div className="mt-8 grid gap-6 lg:grid-cols-[1fr_20rem]">
        <div className="space-y-6">
          <StatusStage order={o} />
          {o.status !== "CANCELLED" && (
            <div className="rounded-3xl bg-white p-6 shadow-sm ring-1 ring-stone-200/70">
              <OrderProgress order={o} />
            </div>
          )}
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
  const first = order.items[0];
  const cancelled = order.status === "CANCELLED";
  const baking = order.status === "PREPARING";

  return (
    <div
      className={cn(
        "relative overflow-hidden rounded-3xl p-8 text-center shadow-sm ring-1",
        cancelled ? "bg-stone-100 ring-stone-200" : "bg-gradient-to-br from-dough via-white to-brand-50 ring-stone-200/70",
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
            cancelled && "opacity-40 grayscale",
          )}
        />
        {cancelled && <XCircle className="absolute -right-2 -top-2 size-10 text-brand-600" aria-hidden />}
      </div>
      <h2 className="mt-6 font-display text-2xl font-semibold text-crust">{t(`order.headline.${order.status}`)}</h2>
      {order.cancelReason && <p className="mx-auto mt-2 max-w-md text-stone-600">{t(`order.cancel.${order.cancelReason}`)}</p>}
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
