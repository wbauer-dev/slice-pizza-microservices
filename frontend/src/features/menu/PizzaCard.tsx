import { Plus } from "lucide-react";
import { useTranslation } from "react-i18next";
import { PizzaIllustration } from "../../components/PizzaIllustration";
import { Badge } from "../../components/ui/badge";
import { Button } from "../../components/ui/button";
import { useLang } from "../../i18n";
import { ingredientList } from "../../lib/ingredients";
import { cn, formatPrice, pick } from "../../lib/utils";
import { useCart } from "../cart/cartStore";
import { QuantityStepper } from "../cart/QuantityStepper";
import type { Pizza } from "./menuApi";
import { PizzaTags } from "./PizzaTags";

export function PizzaCard({ pizza }: { pizza: Pizza }) {
  const { t } = useTranslation();
  const lang = useLang();
  const inCart = useCart((s) => (s.items[pizza.id] ?? 0) > 0);
  const add = useCart((s) => s.add);
  const name = pick(pizza.name, lang);

  return (
    <article
      className={cn(
        "group relative flex flex-col rounded-3xl bg-white p-5 shadow-sm ring-1 ring-stone-200/70 transition-shadow hover:shadow-lg hover:shadow-stone-900/5",
        !pizza.available && "opacity-70",
      )}
    >
      <div className="relative -mt-1 mb-4 flex justify-center">
        <div className="absolute inset-x-8 bottom-1 top-6 rounded-full bg-dough/60 blur-2xl" aria-hidden />
        <PizzaIllustration
          toppings={pizza.toppings}
          seed={pizza.id}
          className={cn(
            "relative size-44 transition-transform duration-700 ease-out group-hover:rotate-[24deg] group-hover:scale-105",
            !pizza.available && "grayscale",
          )}
        />
        {!pizza.available && (
          <Badge tone="dark" className="absolute right-0 top-0">
            {t("menu.soldOut")}
          </Badge>
        )}
      </div>

      <div className="flex items-start justify-between gap-3">
        <h3 className="font-display text-xl font-semibold leading-tight text-crust">{name}</h3>
        <span className="shrink-0 pt-0.5 font-display text-lg font-semibold text-brand-700 tabular-nums">
          {formatPrice(pizza.priceCents, lang)}
        </span>
      </div>
      <p className="mt-1.5 flex-1 text-sm leading-relaxed text-stone-600">{pick(pizza.description, lang)}</p>
      {!pizza.available && pizza.missingIngredients?.length > 0 && (
        <p className="mt-2 text-sm font-semibold text-brand-700">
          {t("menu.missing", { list: ingredientList(pizza.missingIngredients, t, lang) })}
        </p>
      )}

      <div className="mt-4 flex min-h-10 items-center justify-between gap-3">
        <PizzaTags tags={pizza.tags} />
        {inCart ? (
          <QuantityStepper pizzaId={pizza.id} />
        ) : (
          <Button
            size="icon"
            className="shrink-0"
            disabled={!pizza.available}
            aria-label={t("menu.addNamed", { name })}
            title={t("menu.add")}
            onClick={() => add(pizza.id)}
          >
            <Plus className="size-5!" />
          </Button>
        )}
      </div>
    </article>
  );
}
