import { defineConfig } from "@playwright/test";

/**
 * End-to-end tests against the running Compose stack (docker compose up first).
 * Uses Playwright's Chromium (`npx playwright install chromium`), or a local Chrome with PW_CHANNEL=chrome.
 * Tests share one system and change shared state (stock), so they run one after another.
 */
export default defineConfig({
  testDir: "./tests",
  fullyParallel: false,
  workers: 1,
  retries: 0,
  timeout: 180_000,
  expect: { timeout: 15_000 },
  reporter: [["list"], ["html", { open: "never" }]],
  use: {
    baseURL: process.env.BASE_URL ?? "http://localhost:8080",
    channel: process.env.PW_CHANNEL || undefined,
    locale: "de-AT",
    viewport: { width: 1360, height: 1000 },
    screenshot: "only-on-failure",
    trace: "retain-on-failure",
  },
});
