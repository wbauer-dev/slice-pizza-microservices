import { Minus, Plus } from "lucide-react";
import { useTranslation } from "react-i18next";
import { Button } from "../../components/ui/button";
import { cn } from "../../lib/utils";
import { useCart } from "./cartStore";

export function QuantityStepper({ pizzaId, className }: { pizzaId: string; className?: string }) {
  const { t } = useTranslation();
  const quantity = useCart((s) => s.items[pizzaId] ?? 0);
  const add = useCart((s) => s.add);
  const decrement = useCart((s) => s.decrement);

  return (
    <div className={cn("inline-flex items-center gap-1 rounded-full bg-stone-100 p-1", className)}>
      <Button variant="ghost" size="icon-sm" aria-label={t("cart.decrease")} onClick={() => decrement(pizzaId)}>
        <Minus />
      </Button>
      <span key={quantity} className="min-w-6 animate-pop text-center text-sm font-bold tabular-nums">
        {quantity}
      </span>
      <Button variant="ghost" size="icon-sm" aria-label={t("cart.increase")} onClick={() => add(pizzaId)}>
        <Plus />
      </Button>
    </div>
  );
}
