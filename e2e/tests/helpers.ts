import { expect, type Page } from "@playwright/test";

/** Demo users from infra/keycloak/realm-pizza.json; all have the password "pizza". */
export type DemoUser = "anna" | "ben" | "chef" | "admin";

/** Fills in the Keycloak login form; call when the browser is on it. */
export async function submitKeycloakLogin(page: Page, user: DemoUser) {
  await page.locator("#username").fill(user);
  await page.locator("#password").fill("pizza");
  await page.locator("#kc-login").click();
}

/** Logs in through the gateway's OIDC flow (as the login button does) and lands on the menu. */
export async function login(page: Page, user: DemoUser) {
  await page.goto("/oauth2/authorization/keycloak?lang=de");
  await submitKeycloakLogin(page, user);
  await expect(page.getByRole("heading", { name: "Unsere Pizzen" })).toBeVisible();
}
