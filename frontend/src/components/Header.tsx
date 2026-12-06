import { LogIn, LogOut, ShoppingBag } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link, NavLink } from "react-router";
import { useCart, useCartCount } from "../features/cart/cartStore";
import { LANGUAGES, useLang } from "../i18n";
import { hasRole, login, logout, useMe, type Me } from "../lib/auth";
import { useLiveStatus } from "../lib/live";
import { cn } from "../lib/utils";
import { Badge } from "./ui/badge";
import { Button } from "./ui/button";

export function Header() {
  return (
    <header className="sticky top-0 z-40 border-b border-stone-200/70 bg-cream/80 backdrop-blur-md">
      <div className="mx-auto flex h-16 max-w-6xl items-center gap-6 px-4 sm:px-6">
        <Link to="/" className="flex items-center gap-2.5" aria-label="Slice">
          <img src="/favicon.svg" alt="" className="size-8 -rotate-12" />
          <span className="font-display text-2xl font-bold tracking-tight text-crust">Slice</span>
        </Link>

        <MainNav className="hidden md:flex" />

        <div className="ml-auto flex items-center gap-2">
          <LiveIndicator />
          <LanguageSwitcher />
          <AccountArea />
          <CartButton />
        </div>
      </div>
      {/* small screens: the same links in a second, scrollable row */}
      <MainNav className="flex overflow-x-auto px-3 pb-2 md:hidden" />
    </header>
  );
}

function MainNav({ className }: { className: string }) {
  const { t } = useTranslation();
  const me = useMe();
  const links = [
    { to: "/", label: t("nav.menu"), show: true },
    { to: "/orders", label: t("nav.orders"), show: !!me.data?.authenticated },
    { to: "/kitchen", label: t("nav.kitchen"), show: hasRole(me.data, "kitchen", "admin") },
    { to: "/ops", label: t("nav.ops"), show: hasRole(me.data, "admin") },
  ].filter((l) => l.show);

  return (
    <nav className={cn("items-center gap-1", className)}>
      {links.map((link) => (
        <NavLink
          key={link.to}
          to={link.to}
          end={link.to === "/"}
          className={({ isActive }) =>
            cn(
              "shrink-0 rounded-full px-3 py-1.5 text-sm font-semibold transition-colors",
              isActive ? "bg-crust/5 text-crust" : "text-stone-600 hover:text-crust",
            )
          }
        >
          {link.label}
        </NavLink>
      ))}
    </nav>
  );
}

function LiveIndicator() {
  const { t } = useTranslation();
  const connected = useLiveStatus((s) => s.connected);
  if (!connected) return null;
  return (
    <span title={t("nav.liveHint")} className="hidden items-center gap-1.5 px-2 text-xs font-semibold text-emerald-700 lg:inline-flex">
      <span className="relative flex size-2">
        <span className="absolute inline-flex size-full animate-ping rounded-full bg-emerald-400 opacity-75" />
        <span className="relative inline-flex size-2 rounded-full bg-emerald-500" />
      </span>
      {t("nav.live")}
    </span>
  );
}

function LanguageSwitcher() {
  const { t, i18n } = useTranslation();
  const lang = useLang();
  return (
    <div role="group" aria-label={t("language.label")} className="flex rounded-full bg-stone-900/5 p-0.5 text-xs font-bold">
      {LANGUAGES.map((l) => (
        <button
          key={l}
          type="button"
          aria-pressed={lang === l}
          title={t(`language.${l}`)}
          onClick={() => i18n.changeLanguage(l)}
          className={cn(
            "rounded-full px-2.5 py-1 uppercase transition-colors",
            lang === l ? "bg-white text-crust shadow-sm" : "text-stone-500 hover:text-crust",
          )}
        >
          {l}
        </button>
      ))}
    </div>
  );
}

function CartButton() {
  const { t } = useTranslation();
  const count = useCartCount();
  const setOpen = useCart((s) => s.setOpen);
  return (
    <Button variant="dark" size="md" className="relative pl-4 pr-4" aria-label={t("cart.open")} onClick={() => setOpen(true)}>
      <ShoppingBag />
      <span className="hidden sm:inline">{t("cart.title")}</span>
      {count > 0 && (
        <span
          key={count}
          className="absolute -right-1.5 -top-1.5 grid size-5 animate-pop place-items-center rounded-full bg-brand-500 text-[11px] font-bold text-white ring-2 ring-cream"
        >
          {count}
        </span>
      )}
    </Button>
  );
}

function AccountArea() {
  const { t } = useTranslation();
  const lang = useLang();
  const me = useMe();

  if (me.isPending) return <div className="size-9 animate-pulse rounded-full bg-stone-200" />;
  if (!me.data?.authenticated) {
    return (
      <Button variant="ghost" size="md" onClick={() => login(lang)}>
        <LogIn />
        <span className="hidden sm:inline">{t("auth.login")}</span>
      </Button>
    );
  }
  return <UserMenu me={me.data} />;
}

function UserMenu({ me }: { me: Me }) {
  const { t } = useTranslation();
  const [open, setOpen] = useState(false);
  const ref = useRef<HTMLDivElement>(null);
  const display = me.name || me.username || "?";
  const initials = display
    .split(/\s+/)
    .map((part) => part[0])
    .slice(0, 2)
    .join("")
    .toUpperCase();

  useEffect(() => {
    if (!open) return;
    const close = (e: MouseEvent) => !ref.current?.contains(e.target as Node) && setOpen(false);
    const onKey = (e: KeyboardEvent) => e.key === "Escape" && setOpen(false);
    document.addEventListener("mousedown", close);
    document.addEventListener("keydown", onKey);
    return () => {
      document.removeEventListener("mousedown", close);
      document.removeEventListener("keydown", onKey);
    };
  }, [open]);

  return (
    <div ref={ref} className="relative">
      <button
        type="button"
        aria-haspopup="menu"
        aria-expanded={open}
        aria-label={t("auth.account")}
        onClick={() => setOpen((o) => !o)}
        className="grid size-9 place-items-center rounded-full bg-brand-600 text-sm font-bold text-white ring-2 ring-white transition hover:bg-brand-700"
      >
        {initials}
      </button>
      {open && (
        <div role="menu" className="absolute right-0 mt-2 w-64 rounded-2xl bg-white p-2 shadow-xl ring-1 ring-stone-200">
          <div className="px-3 py-2">
            <p className="font-semibold text-crust">{display}</p>
            {me.email && <p className="truncate text-sm text-stone-500">{me.email}</p>}
            <div className="mt-2 flex flex-wrap gap-1">
              {me.roles.map((role) => (
                <Badge key={role} tone={role === "admin" ? "dark" : role === "kitchen" ? "brand" : "neutral"}>
                  {t(`auth.role.${role}`)}
                </Badge>
              ))}
            </div>
          </div>
          <div className="my-1 h-px bg-stone-100" />
          <button
            type="button"
            role="menuitem"
            onClick={logout}
            className="flex w-full items-center gap-2 rounded-xl px-3 py-2 text-left text-sm font-semibold text-stone-700 hover:bg-stone-50"
          >
            <LogOut className="size-4" aria-hidden />
            {t("auth.logout")}
          </button>
        </div>
      )}
    </div>
  );
}
