import { ChevronRight, Receipt } from "lucide-react";
import { useTranslation } from "react-i18next";
import { Link } from "react-router";
import { PizzaIllustration } from "../../components/PizzaIllustration";
import { buttonVariants } from "../../components/ui/button";
import { useLang } from "../../i18n";
import { login, useMe } from "../../lib/auth";
import { formatDateTime, shortId } from "../../lib/time";
import { formatPrice } from "../../lib/utils";
import { Button } from "../../components/ui/button";
import { OrderStatusBadge } from "./OrderStatusBadge";
import { useOrders } from "./ordersApi";

export function OrdersPage() {
  const { t } = useTranslation();
  const lang = useLang();
  const me = useMe();
  const orders = useOrders(!!me.data?.authenticated);

  if (me.data && !me.data.authenticated) {
    return (
      <div className="mx-auto max-w-md px-4 py-24 text-center">
        <Button size="lg" onClick={() => login(lang, "/orders")}>{t("auth.login")}</Button>
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-3xl px-4 py-10 sm:px-6">
      <h1 className="font-display text-4xl font-bold tracking-tight text-crust">{t("orders.title")}</h1>

      {orders.isPending && <div className="mt-8 h-64 animate-pulse rounded-3xl bg-white/60" />}

      {orders.isSuccess && orders.data.length === 0 && (
        <div className="mt-16 flex flex-col items-center text-center">
          <span className="grid size-16 place-items-center rounded-full bg-dough text-brand-700">
            <Receipt className="size-7" />
          </span>
          <p className="mt-4 text-stone-600">{t("orders.empty")}</p>
          <Link to="/" className={buttonVariants({ variant: "secondary", className: "mt-5" })}>
            {t("orders.toMenu")}
          </Link>
        </div>
      )}

      <ul className="mt-8 space-y-3">
        {orders.data?.map((order) => {
          const pizzas = order.items.reduce((sum, i) => sum + i.quantity, 0);
          return (
            <li key={order.id}>
              <Link
                to={`/orders/${order.id}`}
                className="group flex items-center gap-4 rounded-2xl bg-white p-4 shadow-sm ring-1 ring-stone-200/70 transition hover:shadow-md"
              >
                <div className="flex -space-x-4">
                  {order.items.slice(0, 3).map((item) => (
                    <PizzaIllustration key={item.pizzaId} toppings={item.toppings} seed={item.pizzaId} className="size-12 drop-shadow-sm" />
                  ))}
                </div>
                <div className="min-w-0 flex-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-semibold text-crust">#{shortId(order.id)}</span>
                    <OrderStatusBadge status={order.status} />
                  </div>
                  <p className="mt-0.5 text-sm text-stone-500">
                    {formatDateTime(order.createdAt, lang)} · {t("orders.pizzas", { count: pizzas })}
                  </p>
                </div>
                <span className="font-semibold tabular-nums text-crust">{formatPrice(order.totalCents, lang)}</span>
                <ChevronRight className="size-5 text-stone-300 transition group-hover:translate-x-0.5 group-hover:text-stone-500" />
              </Link>
            </li>
          );
        })}
      </ul>
    </div>
  );
}
