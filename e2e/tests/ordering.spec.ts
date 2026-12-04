import { expect, test } from "@playwright/test";
import { submitKeycloakLogin } from "./helpers";

test("customer orders, watches the saga live and gets the pizza delivered", async ({ page }) => {
  // generous waits: other orders (e.g. a rush hour) may occupy ovens and couriers – that is the point of queues
  test.setTimeout(420_000);
  await page.goto("/");
  await page.getByRole("button", { name: "Margherita in den Warenkorb" }).click();
  await page.getByRole("button", { name: "Warenkorb öffnen" }).click();
  await page.getByRole("button", { name: "Anmelden und bestellen" }).click();

  // Keycloak in the app's language, then back to the checkout we came from
  await expect(page.locator("html")).toHaveAttribute("lang", "de");
  await submitKeycloakLogin(page, "anna");
  await expect(page).toHaveURL(/\/checkout$/);

  await page.getByText("Praterstraße 40").click();
  await page.getByRole("button", { name: "Jetzt bestellen" }).click();
  await expect(page).toHaveURL(/\/orders\/[0-9a-f-]{36}$/);

  // every step arrives through RabbitMQ → notification → SSE, without reloading
  await expect(page.getByText("Deine Pizza ist im Ofen")).toBeVisible({ timeout: 120_000 });
  await expect(page.getByText("ist mit deiner Pizza unterwegs")).toBeVisible({ timeout: 180_000 });
  await expect(page.getByText("Ankunft in")).toBeVisible();
  await expect(page.getByText(/Zugestellt um/)).toBeVisible({ timeout: 120_000 });
  await expect(page.getByText("Geliefert", { exact: true }).first()).toBeVisible();
});

test("declined test card cancels the order", async ({ page }) => {
  await page.goto("/oauth2/authorization/keycloak?lang=de");
  await submitKeycloakLogin(page, "ben");
  await page.getByRole("button", { name: "Tonno in den Warenkorb" }).click();
  await page.goto("/checkout");
  await page.getByText("Testkarte •••• 0002").click();
  await page.getByRole("button", { name: "Jetzt bestellen" }).click();

  await expect(page.getByText("Deine Karte wurde abgelehnt. Es wurde nichts abgebucht.")).toBeVisible({ timeout: 20_000 });
  await expect(page.getByText("Storniert", { exact: true }).first()).toBeVisible();
});
