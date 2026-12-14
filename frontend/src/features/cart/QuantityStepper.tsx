import { Minus, Plus } from "lucide-react";
import { useTranslation } from "react-i18next";
import { Button } from "../../components/ui/button";
import { cn } from "../../lib/utils";
import { MAX_PER_PIZZA, useCart } from "./cartStore";

export function QuantityStepper({ pizzaId, className }: { pizzaId: string; className?: string }) {
  const { t } = useTranslation();
  const quantity = useCart((s) => s.items[pizzaId] ?? 0);
  const add = useCart((s) => s.add);
  const decrement = useCart((s) => s.decrement);
  const atMax = quantity >= MAX_PER_PIZZA;

  return (
    <div className="inline-flex flex-col items-end gap-1">
      <div className={cn("inline-flex items-center gap-1 rounded-full bg-stone-100 p-1", className)}>
        <Button variant="ghost" size="icon-sm" aria-label={t("cart.decrease")} onClick={() => decrement(pizzaId)}>
          <Minus />
        </Button>
        <span key={quantity} className="min-w-6 animate-pop text-center text-sm font-bold tabular-nums">
          {quantity}
        </span>
        <Button
          variant="ghost"
          size="icon-sm"
          aria-label={t("cart.increase")}
          disabled={atMax}
          onClick={() => add(pizzaId)}
        >
          <Plus />
        </Button>
      </div>
      <p role="status" className={cn("pr-2 text-xs font-medium text-brand-700", !atMax && "sr-only")}>
        {atMax ? t("cart.maxPerPizza", { max: MAX_PER_PIZZA }) : ""}
      </p>
    </div>
  );
}
