import { expect, test } from "@playwright/test";
import { login } from "./helpers";

test("an ingredient running out reaches the menu through an event", async ({ browser }) => {
  const chef = await (await browser.newContext()).newPage();
  const guest = await (await browser.newContext()).newPage();
  await login(chef, "chef");
  await chef.goto("/kitchen");

  await chef.getByTitle("Rucola als ausverkauft markieren").click();
  try {
    // kitchen → kitchen.stock.changed → catalog → menu (eventually consistent; the menu refetches)
    await guest.goto("/#menu");
    await expect(async () => {
      await guest.reload();
      await expect(guest.getByText("Heute ohne Rucola").first()).toBeVisible({ timeout: 2_000 });
    }).toPass({ timeout: 20_000 });
    await expect(guest.getByRole("button", { name: "Vegana in den Warenkorb" })).toBeDisabled();
  } finally {
    await chef.getByTitle("Rucola wieder verfügbar").click();
  }
  await expect(async () => {
    await guest.reload();
    await expect(guest.getByRole("button", { name: "Vegana in den Warenkorb" })).toBeEnabled({ timeout: 2_000 });
  }).toPass({ timeout: 20_000 });
});
