import { expect, test } from "@playwright/test";
import { submitKeycloakLogin } from "./helpers";

test("the cart stops at 10 of a pizza, the most the order service accepts", async ({ page }) => {
  await page.goto("/");
  await page.getByRole("button", { name: "Margherita in den Warenkorb" }).click();
  const card = page.locator("article").filter({ hasText: "Margherita" });
  const more = card.getByRole("button", { name: "Eine mehr" });
  for (let i = 1; i < 10; i++) await more.click();

  await expect(more).toBeDisabled();
  await expect(card.getByText("Max. 10 pro Pizza")).toBeVisible();

  await card.getByRole("button", { name: "Eine weniger" }).click();
  await expect(more).toBeEnabled();
  await expect(card.getByText("Max. 10 pro Pizza")).toBeHidden();
});

test("the cart can be emptied after confirming", async ({ page }) => {
  await page.goto("/");
  await page.getByRole("button", { name: "Margherita in den Warenkorb" }).click();
  await page.getByRole("button", { name: "Tonno in den Warenkorb" }).click();
  await page.getByRole("button", { name: "Warenkorb öffnen" }).click();
  const cart = page.getByRole("dialog", { name: "Warenkorb" });

  await cart.getByRole("button", { name: "Warenkorb leeren" }).click();
  await cart.getByRole("button", { name: "Behalten" }).click();
  await expect(cart.getByText("2 Pizzen")).toBeVisible();

  await cart.getByRole("button", { name: "Warenkorb leeren" }).click();
  await cart.getByRole("button", { name: "Leeren" }).click();
  await expect(cart.getByText("Dein Warenkorb ist noch leer.")).toBeVisible();
  await expect(page.getByRole("button", { name: "Margherita in den Warenkorb" })).toBeVisible();
});

test("the cart can be emptied on the checkout page", async ({ page }) => {
  await page.goto("/oauth2/authorization/keycloak?lang=de");
  await submitKeycloakLogin(page, "ben");
  await page.getByRole("button", { name: "Margherita in den Warenkorb" }).click();
  await page.goto("/checkout");

  await page.getByRole("button", { name: "Warenkorb leeren" }).click();
  await page.getByRole("button", { name: "Leeren" }).click();
  await expect(page.getByRole("heading", { name: "Noch nichts im Warenkorb" })).toBeVisible();
});
