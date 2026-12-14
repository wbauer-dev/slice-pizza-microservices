import { ArrowLeft, CreditCard, Info, LogIn, MapPin, ShoppingBag } from "lucide-react";
import { useState, type ReactNode } from "react";
import { useTranslation } from "react-i18next";
import { Link, useNavigate } from "react-router";
import { PizzaIllustration } from "../../components/PizzaIllustration";
import { Button, buttonVariants } from "../../components/ui/button";
import { useLang } from "../../i18n";
import { login, useMe } from "../../lib/auth";
import { problemMessage } from "../../lib/problems";
import { cn, formatPrice, pick } from "../../lib/utils";
import { useCart } from "../cart/cartStore";
import { ClearCartButton } from "../cart/ClearCartButton";
import { useMenu } from "../menu/menuApi";
import { usePlaceOrder, type Address, type PaymentMethod } from "../orders/ordersApi";
import { AddressMap } from "./AddressMap";
import { DEMO_ADDRESSES } from "./addresses";

export function CheckoutPage() {
  const { t } = useTranslation();
  const lang = useLang();
  const me = useMe();
  const menu = useMenu();
  const items = useCart((s) => s.items);
  const clear = useCart((s) => s.clear);
  const navigate = useNavigate();
  const placeOrder = usePlaceOrder();
  const [address, setAddress] = useState<Address>(() => presetAddress(0));
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>("CARD_OK");

  const lines = (menu.data ?? []).filter((p) => items[p.id]).map((pizza) => ({ pizza, quantity: items[pizza.id] }));
  const total = lines.reduce((sum, l) => sum + l.pizza.priceCents * l.quantity, 0);

  if (me.isPending || menu.isPending) return <div className="mx-auto h-96 max-w-5xl animate-pulse px-4 py-10" />;

  if (!me.data?.authenticated) {
    return (
      <CenteredCard icon={<LogIn className="size-7" />} title={t("checkout.loginTitle")} text={t("checkout.loginText")}>
        <Button size="lg" onClick={() => login(lang, "/checkout")}>
          <LogIn />
          {t("auth.login")}
        </Button>
      </CenteredCard>
    );
  }

  if (lines.length === 0 && !placeOrder.isSuccess) {
    return (
      <CenteredCard icon={<ShoppingBag className="size-7" />} title={t("checkout.emptyTitle")} text={t("cart.emptyHint")}>
        <Link to="/" className={buttonVariants({ variant: "secondary" })}>
          {t("orders.toMenu")}
        </Link>
      </CenteredCard>
    );
  }

  const submit = () => {
    placeOrder.mutate(
      {
        items: lines.map((l) => ({ pizzaId: l.pizza.id, quantity: l.quantity })),
        address,
        paymentMethod,
      },
      {
        onSuccess: (order) => {
          clear();
          navigate(`/orders/${order.id}`);
        },
      },
    );
  };

  return (
    <div className="mx-auto max-w-5xl px-4 py-10 sm:px-6">
      <Link to="/" className="inline-flex items-center gap-1.5 text-sm font-semibold text-stone-500 hover:text-crust">
        <ArrowLeft className="size-4" />
        {t("checkout.back")}
      </Link>
      <h1 className="mt-3 font-display text-4xl font-bold tracking-tight text-crust">{t("checkout.title")}</h1>

      <div className="mt-8 grid gap-8 lg:grid-cols-[1fr_22rem]">
        <div className="space-y-8">
          <Section icon={<MapPin className="size-5" />} title={t("checkout.address")} hint={t("checkout.addressHint")}>
            <div className="grid gap-3 sm:grid-cols-2">
              {DEMO_ADDRESSES.map((a, i) => (
                <Choice key={a.label} selected={address.label === presetAddress(i).label} onSelect={() => setAddress(presetAddress(i))} name="address">
                  <span className="font-semibold text-crust">{a.label}</span>
                  <span className="text-sm text-stone-500">{a.district}</span>
                </Choice>
              ))}
            </div>
            <AddressMap selected={address} onSelect={setAddress} />
          </Section>

          <Section icon={<CreditCard className="size-5" />} title={t("checkout.payment")} hint={t("checkout.paymentHint")}>
            <div className="grid gap-3 sm:grid-cols-2">
              <Choice selected={paymentMethod === "CARD_OK"} onSelect={() => setPaymentMethod("CARD_OK")} name="payment">
                <span className="font-semibold text-crust">{t("checkout.cardOk")}</span>
                <span className="text-sm text-emerald-700">{t("checkout.cardOkHint")}</span>
              </Choice>
              <Choice selected={paymentMethod === "CARD_DECLINED"} onSelect={() => setPaymentMethod("CARD_DECLINED")} name="payment">
                <span className="font-semibold text-crust">{t("checkout.cardDeclined")}</span>
                <span className="text-sm text-brand-700">{t("checkout.cardDeclinedHint")}</span>
              </Choice>
            </div>
          </Section>
        </div>

        <aside className="h-fit rounded-3xl bg-white p-6 shadow-sm ring-1 ring-stone-200/70 lg:sticky lg:top-24">
          <h2 className="font-display text-xl font-semibold text-crust">{t("checkout.summary")}</h2>
          <ul className="mt-4 space-y-3">
            {lines.map(({ pizza, quantity }) => (
              <li key={pizza.id} className="flex items-center gap-3">
                <PizzaIllustration toppings={pizza.toppings} seed={pizza.id} className="size-10 shrink-0 drop-shadow-sm" />
                <span className="flex-1 text-sm">
                  <span className="font-semibold text-crust">{quantity}×</span> {pick(pizza.name, lang)}
                </span>
                <span className="text-sm tabular-nums text-stone-600">{formatPrice(pizza.priceCents * quantity, lang)}</span>
              </li>
            ))}
          </ul>
          <div className="mt-5 flex justify-between border-t border-stone-100 pt-4 font-display text-xl font-semibold text-crust">
            <span>{t("cart.total")}</span>
            <span className="tabular-nums">{formatPrice(total, lang)}</span>
          </div>
          {placeOrder.isError && (
            <p role="alert" className="mt-4 flex gap-2 rounded-xl bg-brand-50 p-3 text-sm text-brand-800">
              <Info className="mt-0.5 size-4 shrink-0" />
              {problemMessage(placeOrder.error, t)}
            </p>
          )}
          <Button size="lg" className="mt-5 w-full" onClick={submit} disabled={placeOrder.isPending}>
            {placeOrder.isPending ? t("checkout.placing") : t("checkout.placeOrder")}
          </Button>
          <ClearCartButton className="mt-2" disabled={placeOrder.isPending} />
        </aside>
      </div>
    </div>
  );
}

function presetAddress(index: number): Address {
  const { district, ...address } = DEMO_ADDRESSES[index];
  return { ...address, label: `${address.label}, ${district}` };
}

function Section({ icon, title, hint, children }: { icon: ReactNode; title: string; hint: string; children: ReactNode }) {
  return (
    <section>
      <h2 className="flex items-center gap-2 font-display text-2xl font-semibold text-crust">
        <span className="text-brand-600">{icon}</span>
        {title}
      </h2>
      <p className="mb-4 mt-1 text-sm text-stone-500">{hint}</p>
      {children}
    </section>
  );
}

function Choice({ selected, onSelect, name, children }: { selected: boolean; onSelect: () => void; name: string; children: ReactNode }) {
  return (
    <label
      className={cn(
        "flex cursor-pointer items-start gap-3 rounded-2xl bg-white p-4 ring-1 transition-all",
        selected ? "ring-2 ring-brand-500 shadow-sm" : "ring-stone-200 hover:ring-stone-300",
      )}
    >
      <input type="radio" name={name} checked={selected} onChange={onSelect} className="mt-1 accent-brand-600" />
      <span className="flex flex-col">{children}</span>
    </label>
  );
}

function CenteredCard({ icon, title, text, children }: { icon: ReactNode; title: string; text: string; children: ReactNode }) {
  return (
    <div className="mx-auto flex max-w-md flex-col items-center px-4 py-24 text-center">
      <span className="grid size-16 place-items-center rounded-full bg-dough text-brand-700">{icon}</span>
      <h1 className="mt-5 font-display text-3xl font-bold text-crust">{title}</h1>
      <p className="mt-2 text-stone-600">{text}</p>
      <div className="mt-6">{children}</div>
    </div>
  );
}
