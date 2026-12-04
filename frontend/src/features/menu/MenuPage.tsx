import { ArrowDown, Bike, ChefHat, RefreshCw, ShoppingBag, UtensilsCrossed } from "lucide-react";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { PizzaIllustration } from "../../components/PizzaIllustration";
import { Button, buttonVariants } from "../../components/ui/button";
import { cn } from "../../lib/utils";
import { useMenu, type Pizza } from "./menuApi";
import { PizzaCard } from "./PizzaCard";

const FILTERS = ["all", "vegetarian", "vegan", "spicy"] as const;
type Filter = (typeof FILTERS)[number];

export function MenuPage() {
  return (
    <>
      <Hero />
      <Menu />
    </>
  );
}

function Hero() {
  const { t } = useTranslation();
  const steps = [
    { icon: ShoppingBag, label: t("hero.steps.order") },
    { icon: ChefHat, label: t("hero.steps.bake") },
    { icon: Bike, label: t("hero.steps.deliver") },
  ];

  return (
    <section className="relative overflow-hidden">
      <div className="mx-auto grid max-w-6xl items-center gap-10 px-4 pb-16 pt-10 sm:px-6 md:grid-cols-[1.1fr_1fr] md:pt-16">
        <div>
          <p className="mb-4 inline-flex items-center gap-2 rounded-full bg-brand-100 px-3 py-1 text-xs font-bold uppercase tracking-wider text-brand-800">
            <UtensilsCrossed className="size-3.5" aria-hidden />
            {t("hero.eyebrow")}
          </p>
          <h1 className="font-display text-5xl font-bold leading-[1.05] tracking-tight text-crust sm:text-6xl">
            {t("hero.title")}
            <br />
            <span className="text-brand-600 italic">{t("hero.titleAccent")}</span>
          </h1>
          <p className="mt-5 max-w-lg text-lg leading-relaxed text-stone-600">{t("hero.subtitle")}</p>

          <ol className="mt-7 flex flex-wrap items-center gap-2 text-sm font-semibold text-stone-700">
            {steps.map(({ icon: Icon, label }, i) => (
              <li key={label} className="flex items-center gap-2">
                <span className="inline-flex items-center gap-2 rounded-full bg-white px-3 py-1.5 shadow-sm ring-1 ring-stone-200">
                  <Icon className="size-4 text-brand-600" aria-hidden />
                  {label}
                </span>
                {i < steps.length - 1 && <span className="h-px w-5 bg-stone-300" aria-hidden />}
              </li>
            ))}
          </ol>

          <a href="#menu" className={cn(buttonVariants({ size: "lg" }), "mt-8")}>
            {t("hero.cta")}
            <ArrowDown />
          </a>
        </div>

        <div className="relative mx-auto aspect-square w-full max-w-md">
          <div className="absolute inset-6 rounded-full bg-brand-200/50 blur-3xl" aria-hidden />
          <div className="absolute inset-0 rounded-full border-2 border-dashed border-brand-300/60" aria-hidden />
          <PizzaIllustration
            toppings={["tomato", "mozzarella", "salami", "basil", "olives", "mushrooms"]}
            seed="slice-hero"
            className="relative size-full p-6 motion-safe:animate-spin-slow"
          />
        </div>
      </div>
    </section>
  );
}

function matches(pizza: Pizza, filter: Filter) {
  return filter === "all" || pizza.tags.includes(filter);
}

function Menu() {
  const { t } = useTranslation();
  const menu = useMenu();
  const [filter, setFilter] = useState<Filter>("all");
  const pizzas = (menu.data ?? []).filter((p) => matches(p, filter));

  return (
    <section id="menu" className="scroll-mt-20 border-t border-stone-200/70 bg-white/40">
      <div className="mx-auto max-w-6xl px-4 py-14 sm:px-6">
        <div className="mb-8 flex flex-wrap items-end justify-between gap-4">
          <div>
            <h2 className="font-display text-4xl font-bold tracking-tight text-crust">{t("menu.title")}</h2>
            <p className="mt-2 text-stone-600">{t("menu.subtitle")}</p>
          </div>
          <div role="group" aria-label={t("menu.title")} className="flex flex-wrap gap-2">
            {FILTERS.map((f) => (
              <button
                key={f}
                type="button"
                aria-pressed={filter === f}
                onClick={() => setFilter(f)}
                className={cn(
                  "rounded-full px-4 py-1.5 text-sm font-semibold transition-colors",
                  filter === f ? "bg-crust text-cream" : "bg-white text-stone-700 ring-1 ring-stone-200 hover:bg-stone-50",
                )}
              >
                {t(`menu.filters.${f}`)}
              </button>
            ))}
          </div>
        </div>

        {menu.isPending && <MenuSkeleton />}

        {menu.isError && (
          <div className="mx-auto max-w-lg rounded-3xl bg-white p-8 text-center shadow-sm ring-1 ring-stone-200">
            <PizzaIllustration toppings={["tomato"]} seed="empty" className="mx-auto size-24 opacity-60 grayscale" />
            <h3 className="mt-4 font-display text-xl font-semibold text-crust">{t("menu.error.title")}</h3>
            <p className="mt-2 text-sm text-stone-600">{t("menu.error.text")}</p>
            <Button variant="secondary" className="mt-5" onClick={() => menu.refetch()} disabled={menu.isFetching}>
              <RefreshCw className={cn(menu.isFetching && "animate-spin")} />
              {t("menu.error.retry")}
            </Button>
          </div>
        )}

        {menu.isSuccess &&
          (pizzas.length === 0 ? (
            <p className="py-10 text-center text-stone-500">{t("menu.empty")}</p>
          ) : (
            <div className="grid gap-6 sm:grid-cols-2 lg:grid-cols-3">
              {pizzas.map((pizza) => (
                <PizzaCard key={pizza.id} pizza={pizza} />
              ))}
            </div>
          ))}
      </div>
    </section>
  );
}

function MenuSkeleton() {
  return (
    <div className="grid gap-6 sm:grid-cols-2 lg:grid-cols-3" aria-busy="true">
      {Array.from({ length: 6 }, (_, i) => (
        <div key={i} className="animate-pulse rounded-3xl bg-white p-5 ring-1 ring-stone-200/70">
          <div className="mx-auto mb-4 size-44 rounded-full bg-stone-100" />
          <div className="h-5 w-1/2 rounded bg-stone-100" />
          <div className="mt-3 h-3 w-full rounded bg-stone-100" />
          <div className="mt-2 h-3 w-4/5 rounded bg-stone-100" />
        </div>
      ))}
    </div>
  );
}
