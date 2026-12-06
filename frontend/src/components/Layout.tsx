import { useTranslation } from "react-i18next";
import { Outlet } from "react-router";
import { CartDrawer } from "../features/cart/CartDrawer";
import { Header } from "./Header";
import { CustomerLiveUpdates, ReturnAfterLogin, SessionWatcher } from "./LiveUpdates";
import { Toaster } from "./Toaster";

export function Layout() {
  const { t } = useTranslation();
  return (
    <div className="flex min-h-dvh flex-col">
      <Header />
      <main className="flex-1">
        <Outlet />
      </main>
      <footer className="border-t border-stone-200/70">
        <div className="mx-auto flex max-w-6xl flex-wrap items-center justify-between gap-3 px-4 py-6 text-sm text-stone-500 sm:px-6">
          <p>{t("footer.demo")}</p>
          <p className="font-mono text-xs">Spring Boot · RabbitMQ · Keycloak · React</p>
        </div>
      </footer>
      <CartDrawer />
      <Toaster />
      <CustomerLiveUpdates />
      <ReturnAfterLogin />
      <SessionWatcher />
    </div>
  );
}
