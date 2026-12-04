import { Bike, Check, ChefHat, CreditCard, House, Pizza, ShoppingBag } from "lucide-react";
import { useTranslation } from "react-i18next";
import { useLang } from "../../i18n";
import { formatTime } from "../../lib/time";
import { cn } from "../../lib/utils";
import type { Order, OrderStatus } from "./ordersApi";

const STEPS: { status: OrderStatus; icon: typeof Check }[] = [
  { status: "PAYMENT_PENDING", icon: ShoppingBag },
  { status: "PAID", icon: CreditCard },
  { status: "PREPARING", icon: ChefHat },
  { status: "BAKED", icon: Pizza },
  { status: "OUT_FOR_DELIVERY", icon: Bike },
  { status: "DELIVERED", icon: House },
];

/** The happy-path stepper with the time each step was reached. */
export function OrderProgress({ order }: { order: Order }) {
  const { t } = useTranslation();
  const lang = useLang();
  const reached = new Map(order.history.map((h) => [h.status, h.at]));
  const currentIndex = STEPS.findLastIndex((s) => reached.has(s.status));
  const stopped = order.status === "CANCELLED" || order.status === "REFUND_PENDING";

  return (
    <ol className="grid grid-cols-3 gap-y-6 sm:grid-cols-6">
      {STEPS.map(({ status, icon: Icon }, i) => {
        const done = i < currentIndex || (i === currentIndex && status === "DELIVERED");
        const current = i === currentIndex && !done && !stopped;
        const at = reached.get(status);
        return (
          <li key={status} className="relative flex flex-col items-center text-center">
            {i > 0 && (
              <span
                aria-hidden
                className={cn(
                  "absolute right-1/2 top-5 hidden h-0.5 w-full -translate-y-1/2 sm:block",
                  i <= currentIndex ? "bg-brand-500" : "bg-stone-200",
                )}
              />
            )}
            <span
              className={cn(
                "relative z-10 grid size-10 place-items-center rounded-full ring-4 ring-white transition-colors duration-500",
                done && "bg-brand-600 text-white",
                current && "bg-brand-100 text-brand-700",
                !done && !current && (at && stopped ? "bg-stone-300 text-stone-600" : "bg-stone-100 text-stone-400"),
              )}
            >
              {current && <span className="absolute inset-0 animate-ping rounded-full bg-brand-300/60" aria-hidden />}
              {done ? <Check className="relative size-5" /> : <Icon className="relative size-5" />}
            </span>
            <span className={cn("mt-2 text-xs font-semibold", at ? "text-crust" : "text-stone-400")}>
              {t(`order.steps.${status}`)}
            </span>
            <span className="text-[11px] tabular-nums text-stone-500">{at ? formatTime(at, lang) : " "}</span>
          </li>
        );
      })}
    </ol>
  );
}
