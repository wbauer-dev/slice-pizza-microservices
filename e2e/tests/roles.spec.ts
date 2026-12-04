import { expect, test } from "@playwright/test";
import { login } from "./helpers";

test("customers see neither the kitchen nor the ops panel", async ({ page }) => {
  await login(page, "anna");
  const nav = page.getByRole("navigation");
  await expect(nav.getByRole("link", { name: "Meine Bestellungen" })).toBeVisible();
  await expect(nav.getByRole("link", { name: "Küche" })).toHaveCount(0);
  await page.goto("/kitchen");
  await expect(page.getByText("nur für das Küchenteam")).toBeVisible();
  await page.goto("/ops");
  await expect(page.getByText("nur für Admins")).toBeVisible();
});

test("the kitchen team sees the live board", async ({ page }) => {
  await login(page, "chef");
  await page.getByRole("navigation").getByRole("link", { name: "Küche" }).click();
  await expect(page.getByText("Ofen 1")).toBeVisible();
  await expect(page.getByRole("heading", { name: /Vorrat/ })).toBeVisible();
  await expect(page.getByText("Live", { exact: true }).first()).toBeVisible();
});

test("admins see every service up in the ops panel", async ({ page }) => {
  await login(page, "admin");
  await page.getByRole("navigation").getByRole("link", { name: "Ops" }).click();
  for (const service of ["gateway", "catalog", "order", "payment", "kitchen", "delivery", "notification", "keycloak", "rabbitmq"]) {
    await expect(page.getByText(service, { exact: true }).first()).toBeVisible();
  }
  await expect(page.getByText("nicht erreichbar")).toHaveCount(0);
  await expect(page.getByText("order.events", { exact: true })).toBeVisible();
});
