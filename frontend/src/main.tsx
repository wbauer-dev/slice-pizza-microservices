import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { createBrowserRouter } from "react-router";
import { RouterProvider } from "react-router/dom";
import { Layout } from "./components/Layout";
import { NotFound } from "./components/NotFound";
import { MenuPage } from "./features/menu/MenuPage";
import "./i18n";
import "./index.css";

const queryClient = new QueryClient({
  defaultOptions: { queries: { refetchOnWindowFocus: false } },
});

const router = createBrowserRouter([
  {
    element: <Layout />,
    children: [
      { index: true, element: <MenuPage /> },
      // Everything beyond the menu is loaded on demand.
      { path: "checkout", lazy: async () => ({ Component: (await import("./features/checkout/CheckoutPage")).CheckoutPage }) },
      { path: "orders", lazy: async () => ({ Component: (await import("./features/orders/OrdersPage")).OrdersPage }) },
      { path: "orders/:id", lazy: async () => ({ Component: (await import("./features/orders/OrderPage")).OrderPage }) },
      { path: "ops", lazy: async () => ({ Component: (await import("./features/ops/OpsPage")).OpsPage }) },
      { path: "kitchen", lazy: async () => ({ Component: (await import("./features/kitchen/KitchenPage")).KitchenPage }) },
      { path: "*", element: <NotFound /> },
    ],
  },
]);

createRoot(document.getElementById("root")!).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      <RouterProvider router={router} />
    </QueryClientProvider>
  </StrictMode>,
);
