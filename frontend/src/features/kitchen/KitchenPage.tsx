import { useQueryClient } from "@tanstack/react-query";
import { Ban, ChefHat, Clock, Flame, LogIn, Package, PackageCheck } from "lucide-react";
import { useEffect, useState, type ReactNode } from "react";
import { useTranslation } from "react-i18next";
import { PizzaIllustration } from "../../components/PizzaIllustration";
import { Button } from "../../components/ui/button";
import { useLang, type Lang } from "../../i18n";
import { hasRole, login, useMe } from "../../lib/auth";
import { useEventStream } from "../../lib/live";
import { ingredientList } from "../../lib/ingredients";
import { formatAgo, shortId } from "../../lib/time";
import { cn, pick } from "../../lib/utils";
import { useIngredients, useKitchenBoard, useSetIngredient, type Ticket } from "./kitchenApi";

/** Current time on the server's clock, ticking 4× per second for smooth progress bars. */
function useServerNow(serverTime: string | undefined, fetchedAt: number) {
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), 250);
    return () => clearInterval(timer);
  }, []);
  const offset = serverTime && fetchedAt ? new Date(serverTime).getTime() - fetchedAt : 0;
  return now + offset;
}

export function KitchenPage() {
  const { t } = useTranslation();
  const lang = useLang();
  const me = useMe();
  const allowed = hasRole(me.data, "kitchen", "admin");
  const board = useKitchenBoard(allowed);
  const queryClient = useQueryClient();
  const live = useEventStream(allowed ? "/sse/kitchen" : null, (type) => {
    if (type === "hello") return;
    queryClient.invalidateQueries({ queryKey: ["kitchen"] });
    if (type === "kitchen.stock.changed") queryClient.invalidateQueries({ queryKey: ["ingredients"] });
  });
  const now = useServerNow(board.data?.serverTime, board.dataUpdatedAt);

  if (me.isPending) return <div className="mx-auto h-96 max-w-6xl animate-pulse px-4 py-10" />;
  if (!allowed) {
    return (
      <div className="mx-auto flex max-w-md flex-col items-center px-4 py-24 text-center">
        <span className="grid size-16 place-items-center rounded-full bg-dough text-brand-700">
          <ChefHat className="size-7" />
        </span>
        <p className="mt-4 text-stone-600">{t("kitchen.noAccess")}</p>
        {!me.data?.authenticated && (
          <Button className="mt-5" onClick={() => login(lang, "/kitchen")}>
            <LogIn />
            {t("auth.login")}
          </Button>
        )}
      </div>
    );
  }

  const tickets = board.data?.tickets ?? [];
  const queued = tickets.filter((t) => t.status === "QUEUED");
  const ready = tickets.filter((t) => t.status === "READY").reverse();
  const pickedUp = tickets.filter((t) => t.status === "PICKED_UP");
  const rejected = tickets.filter((t) => t.status === "REJECTED").reverse();
  const ovens = Array.from({ length: board.data?.ovens ?? 0 }, (_, i) =>
    tickets.find((t) => t.status === "BAKING" && t.oven === i + 1),
  );

  return (
    <div className="mx-auto max-w-6xl px-4 py-10 sm:px-6">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="flex items-center gap-3 font-display text-4xl font-bold tracking-tight text-crust">
            <ChefHat className="size-8 text-brand-600" />
            {t("kitchen.title")}
          </h1>
          <p className="mt-1 text-stone-600">{t("kitchen.subtitle")}</p>
        </div>
        {live && (
          <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-50 px-3 py-1 text-xs font-semibold text-emerald-700 ring-1 ring-emerald-200">
            <span className="size-2 animate-pulse rounded-full bg-emerald-500" />
            {t("nav.live")}
          </span>
        )}
      </div>

      <StockPanel />

      <div className="mt-6 grid gap-6 lg:grid-cols-[1fr_1.25fr_1fr]">
        <Column icon={<Clock className="size-4" />} title={t("kitchen.columns.QUEUED")} count={queued.length}>
          {queued.length === 0 && rejected.length === 0 && <Empty />}
          {queued.map((ticket) => (
            <TicketCard key={ticket.id} ticket={ticket} lang={lang} meta={formatAgo(ticket.receivedAt, now, lang)} />
          ))}
          {rejected.map((ticket) => (
            <TicketCard
              key={ticket.id}
              ticket={ticket}
              lang={lang}
              meta={formatAgo(ticket.rejectedAt!, now, lang)}
              rejected={t("kitchen.rejectedBecause", { list: ingredientList(ticket.missingIngredients, t, lang) })}
            />
          ))}
        </Column>

        <Column icon={<Flame className="size-4" />} title={t("kitchen.columns.BAKING")} count={ovens.filter(Boolean).length}>
          {ovens.map((ticket, i) => (
            <Oven key={i} number={i + 1} ticket={ticket} now={now} lang={lang} />
          ))}
        </Column>

        <Column icon={<PackageCheck className="size-4" />} title={t("kitchen.columns.READY")} count={ready.length}>
          {ready.length === 0 && pickedUp.length === 0 && <Empty />}
          {ready.map((ticket) => (
            <TicketCard key={ticket.id} ticket={ticket} lang={lang} meta={formatAgo(ticket.readyAt!, now, lang)} highlight />
          ))}
          {pickedUp.map((ticket) => (
            <TicketCard key={ticket.id} ticket={ticket} lang={lang} meta={t("kitchen.columns.PICKED_UP")} faded />
          ))}
        </Column>
      </div>
    </div>
  );
}

function Column({ icon, title, count, children }: { icon: ReactNode; title: string; count: number; children: ReactNode }) {
  return (
    <section className="rounded-3xl bg-stone-900/[0.03] p-4 ring-1 ring-stone-200/70">
      <h2 className="mb-3 flex items-center gap-2 px-1 text-sm font-bold uppercase tracking-wider text-stone-600">
        {icon}
        {title}
        <span className="ml-auto rounded-full bg-white px-2 py-0.5 text-xs tabular-nums text-stone-700 ring-1 ring-stone-200">{count}</span>
      </h2>
      <div className="space-y-3">{children}</div>
    </section>
  );
}

function Empty() {
  const { t } = useTranslation();
  return <p className="rounded-2xl border-2 border-dashed border-stone-200 py-8 text-center text-sm text-stone-400">{t("kitchen.empty")}</p>;
}

function Items({ ticket, lang, dark }: { ticket: Ticket; lang: Lang; dark?: boolean }) {
  return (
    <ul className="mt-2 space-y-1">
      {ticket.items.map((item) => (
        <li key={item.pizzaId} className={cn("flex items-center gap-2 text-sm", dark ? "text-cream" : "text-crust")}>
          <PizzaIllustration toppings={item.toppings} seed={item.pizzaId} className="size-7 shrink-0 drop-shadow-sm" />
          <span className="font-bold tabular-nums">{item.quantity}×</span>
          <span className="truncate">{pick(item.name, lang)}</span>
        </li>
      ))}
    </ul>
  );
}

function TicketCard({ ticket, lang, meta, highlight, faded, rejected }: {
  ticket: Ticket;
  lang: Lang;
  meta: string;
  highlight?: boolean;
  faded?: boolean;
  /** reason text if the kitchen rejected the ticket */
  rejected?: string;
}) {
  const { t } = useTranslation();
  return (
    <article
      className={cn(
        "rounded-2xl bg-white p-3 shadow-sm ring-1 ring-stone-200 transition-all",
        highlight && "ring-2 ring-emerald-400",
        faded && "opacity-50",
        rejected && "bg-brand-50 ring-2 ring-brand-300",
      )}
    >
      <div className="flex items-center justify-between text-xs">
        <span className={cn("font-mono font-bold text-crust", rejected && "line-through decoration-brand-500")}>
          #{shortId(ticket.orderId)}
        </span>
        <span className="text-stone-500">{meta}</span>
      </div>
      {rejected && (
        <p className="mt-1 flex items-center gap-1 text-xs font-bold text-brand-700">
          <Ban className="size-3.5" />
          {t("kitchen.rejected")} · {rejected}
        </p>
      )}
      <Items ticket={ticket} lang={lang} />
    </article>
  );
}

/** Kitchen stock: one click marks an ingredient as out (or back). */
function StockPanel() {
  const { t } = useTranslation();
  const ingredients = useIngredients(true);
  const setIngredient = useSetIngredient();
  const outCount = ingredients.data?.filter((i) => !i.available).length ?? 0;

  return (
    <section className="mt-8 rounded-3xl bg-white p-5 shadow-sm ring-1 ring-stone-200/70">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <h2 className="flex items-center gap-2 text-sm font-bold uppercase tracking-wider text-stone-600">
          <Package className="size-4" />
          {t("kitchen.stock")}
          {outCount > 0 && (
            <span className="rounded-full bg-brand-600 px-2 py-0.5 text-xs text-white">
              {outCount} {t("kitchen.outOfStock")}
            </span>
          )}
        </h2>
        <p className="max-w-2xl text-xs text-stone-500">{t("kitchen.stockHint")}</p>
      </div>
      <div className="mt-4 flex flex-wrap gap-2">
        {ingredients.data?.map((ingredient) => {
          const name = t(`ingredients.${ingredient.name}`, { defaultValue: ingredient.name });
          return (
            <button
              key={ingredient.name}
              type="button"
              aria-pressed={!ingredient.available}
              title={t(ingredient.available ? "kitchen.markOut" : "kitchen.markIn", { name })}
              disabled={setIngredient.isPending}
              onClick={() => setIngredient.mutate({ name: ingredient.name, available: !ingredient.available })}
              className={cn(
                "inline-flex items-center gap-1.5 rounded-full px-3 py-1.5 text-sm font-semibold ring-1 transition-colors disabled:opacity-60",
                ingredient.available
                  ? "bg-white text-stone-700 ring-stone-200 hover:bg-stone-50"
                  : "bg-brand-600 text-white ring-brand-700 hover:bg-brand-700",
              )}
            >
              <span className={cn("size-2 rounded-full", ingredient.available ? "bg-emerald-500" : "bg-white")} />
              <span className={cn(!ingredient.available && "line-through decoration-white/70")}>{name}</span>
            </button>
          );
        })}
      </div>
    </section>
  );
}

function Oven({ number, ticket, now, lang }: { number: number; ticket?: Ticket; now: number; lang: Lang }) {
  const { t } = useTranslation();
  const progress = ticket?.startedAt ? Math.min(1, (now - new Date(ticket.startedAt).getTime()) / ticket.bakeMillis) : 0;
  const remaining = ticket?.startedAt ? Math.max(0, Math.ceil((new Date(ticket.startedAt).getTime() + ticket.bakeMillis - now) / 1000)) : 0;

  return (
    <article
      className={cn(
        "relative overflow-hidden rounded-2xl p-4 transition-colors duration-500",
        ticket ? "bg-crust text-cream shadow-lg shadow-orange-900/20" : "bg-stone-200/60 text-stone-500",
      )}
    >
      {ticket && (
        <div
          aria-hidden
          className="pointer-events-none absolute inset-x-0 -bottom-10 h-24 animate-flame bg-[radial-gradient(ellipse_at_bottom,rgba(249,115,22,0.6),transparent_70%)]"
        />
      )}
      <div className="relative flex items-center justify-between">
        <span className="flex items-center gap-2 text-sm font-bold">
          <Flame className={cn("size-4", ticket ? "text-orange-400" : "text-stone-400")} />
          {t("kitchen.oven", { n: number })}
        </span>
        {ticket ? (
          <span className="font-mono text-xs font-bold">#{shortId(ticket.orderId)}</span>
        ) : (
          <span className="text-xs font-semibold uppercase tracking-wider">{t("kitchen.free")}</span>
        )}
      </div>
      {ticket && (
        <div className="relative">
          <Items ticket={ticket} lang={lang} dark />
          <div className="mt-3 h-2 overflow-hidden rounded-full bg-white/15">
            <div
              className="h-full rounded-full bg-gradient-to-r from-amber-300 via-orange-400 to-brand-500 transition-[width] duration-300 ease-linear"
              style={{ width: `${progress * 100}%` }}
            />
          </div>
          <p className="mt-1 text-right text-xs tabular-nums text-cream/70">{t("kitchen.remaining", { s: remaining })}</p>
        </div>
      )}
    </article>
  );
}
