import { ArrowRight, LogIn, ShoppingBag, X } from "lucide-react";
import { useEffect } from "react";
import { useTranslation } from "react-i18next";
import { useNavigate } from "react-router";
import { PizzaIllustration } from "../../components/PizzaIllustration";
import { Button } from "../../components/ui/button";
import { useLang } from "../../i18n";
import { login, useMe } from "../../lib/auth";
import { cn, formatPrice, pick } from "../../lib/utils";
import { useMenu } from "../menu/menuApi";
import { useCart, useCartCount } from "./cartStore";
import { ClearCartButton } from "./ClearCartButton";
import { QuantityStepper } from "./QuantityStepper";

export function CartDrawer() {
  const { t } = useTranslation();
  const lang = useLang();
  const open = useCart((s) => s.open);
  const setOpen = useCart((s) => s.setOpen);
  const items = useCart((s) => s.items);
  const count = useCartCount();
  const menu = useMenu();
  const me = useMe();
  const navigate = useNavigate();

  useEffect(() => {
    if (!open) return;
    const onKey = (e: KeyboardEvent) => e.key === "Escape" && setOpen(false);
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [open, setOpen]);

  const lines = (menu.data ?? [])
    .filter((p) => items[p.id])
    .map((pizza) => ({ pizza, quantity: items[pizza.id], total: pizza.priceCents * items[pizza.id] }));
  const subtotal = lines.reduce((sum, l) => sum + l.total, 0);

  return (
    <div className={cn("fixed inset-0 z-50", !open && "pointer-events-none")} aria-hidden={!open}>
      <div
        className={cn("absolute inset-0 bg-crust/30 backdrop-blur-[2px] transition-opacity", open ? "opacity-100" : "opacity-0")}
        onClick={() => setOpen(false)}
      />
      <aside
        role="dialog"
        aria-modal="true"
        aria-label={t("cart.title")}
        inert={!open}
        className={cn(
          "absolute inset-y-0 right-0 flex w-full max-w-md flex-col bg-cream shadow-2xl transition-transform duration-300 ease-out",
          open ? "translate-x-0" : "translate-x-full",
        )}
      >
        <header className="flex items-center justify-between border-b border-stone-200 px-6 py-4">
          <div>
            <h2 className="font-display text-2xl font-semibold text-crust">{t("cart.title")}</h2>
            {count > 0 && <p className="text-sm text-stone-500">{t("cart.items", { count })}</p>}
          </div>
          <Button variant="ghost" size="icon" aria-label={t("cart.close")} onClick={() => setOpen(false)}>
            <X className="size-5!" />
          </Button>
        </header>

        {lines.length === 0 ? (
          <div className="flex flex-1 flex-col items-center justify-center gap-3 px-8 text-center">
            <span className="grid size-16 place-items-center rounded-full bg-dough text-brand-700">
              <ShoppingBag className="size-7" aria-hidden />
            </span>
            <p className="font-semibold text-crust">{t("cart.empty")}</p>
            <p className="text-sm text-stone-500">{t("cart.emptyHint")}</p>
          </div>
        ) : (
          <ul className="flex-1 divide-y divide-stone-200/70 overflow-y-auto px-6">
            {lines.map(({ pizza, total }) => (
              <li key={pizza.id} className="flex items-center gap-4 py-4">
                <PizzaIllustration toppings={pizza.toppings} seed={pizza.id} className="size-14 shrink-0" />
                <div className="min-w-0 flex-1">
                  <p className="truncate font-semibold text-crust">{pick(pizza.name, lang)}</p>
                  <p className="text-sm text-stone-500 tabular-nums">{formatPrice(pizza.priceCents, lang)}</p>
                </div>
                <div className="flex flex-col items-end gap-1">
                  <QuantityStepper pizzaId={pizza.id} className="bg-white ring-1 ring-stone-200" />
                  <span className="pr-2 text-sm font-semibold tabular-nums text-stone-700">{formatPrice(total, lang)}</span>
                </div>
              </li>
            ))}
          </ul>
        )}

        {lines.length > 0 && (
          <footer className="space-y-4 border-t border-stone-200 bg-white/60 px-6 py-5">
            <dl className="space-y-1.5 text-sm">
              <div className="flex justify-between text-stone-600">
                <dt>{t("cart.subtotal")}</dt>
                <dd className="tabular-nums">{formatPrice(subtotal, lang)}</dd>
              </div>
              <div className="flex justify-between text-stone-600">
                <dt>{t("cart.delivery")}</dt>
                <dd className="font-semibold text-emerald-700">{t("cart.free")}</dd>
              </div>
              <div className="flex justify-between pt-1.5 font-display text-xl font-semibold text-crust">
                <dt>{t("cart.total")}</dt>
                <dd className="tabular-nums">{formatPrice(subtotal, lang)}</dd>
              </div>
            </dl>
            {me.data?.authenticated ? (
              <Button
                size="lg"
                className="w-full"
                onClick={() => {
                  setOpen(false);
                  navigate("/checkout");
                }}
              >
                {t("cart.checkout")}
                <ArrowRight />
              </Button>
            ) : (
              <Button size="lg" className="w-full" onClick={() => login(lang, "/checkout")}>
                <LogIn />
                {t("cart.loginToOrder")}
              </Button>
            )}
            {/* remounting on open/close drops a pending confirmation */}
            <ClearCartButton key={String(open)} />
          </footer>
        )}
      </aside>
    </div>
  );
}
