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

test("tile requests carry a Referer, as OpenStreetMap's tile usage policy requires", async ({ page, context }) => {
  const referers: (string | undefined)[] = [];
  // stub the tile server: no dependency on OSM, just look at what the browser sends
  const png = Buffer.from("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=", "base64");
  await context.route(/tile\.openstreetmap\.org/, async (route) => {
    referers.push(route.request().headers()["referer"]);
    await route.fulfill({ status: 200, contentType: "image/png", body: png });
  });
  await checkoutWithMap(page);

  await expect.poll(() => referers.length).toBeGreaterThan(0);
  expect(new Set(referers)).toEqual(new Set(["http://localhost:8080/"]));
  await expect(page.getByText("Offline-Karte")).toHaveCount(0);
});
