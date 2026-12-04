import { expect, test, type Page } from "@playwright/test";
import { login } from "./helpers";

/** Corporate networks often block tile servers – the maps must still work. */
async function checkoutWithMap(page: Page) {
  await login(page, "anna");
  await page.getByRole("button", { name: "Margherita in den Warenkorb" }).click();
  await page.goto("/checkout");
  await page.locator(".slice-map").scrollIntoViewIfNeeded();
}

for (const [name, block] of [
  ["rejected", (route: { abort: () => Promise<void> }) => route.abort()],
  ["hanging", () => undefined], // the proxy never answers
] as const) {
  test(`map falls back to the offline view when tile requests are ${name}`, async ({ page, context }) => {
    await context.route(/tile\.openstreetmap\.org/, block as never);
    await checkoutWithMap(page);

    await expect(page.getByText("Offline-Karte")).toBeVisible({ timeout: 10_000 });
    await expect(page.locator(".slice-map").getByText("2 km")).toBeVisible();

    // the map is still usable: picking a point works
    const box = (await page.locator(".slice-map").boundingBox())!;
    await page.mouse.click(box.x + box.width * 0.6, box.y + box.height * 0.4);
    await expect(page.getByText(/Lieferung an: Kartenpunkt/)).toBeVisible();
  });
}
