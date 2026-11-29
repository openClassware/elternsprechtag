#!/usr/bin/env node
/**
 * One-off script for Issue #121: the name search of the Auswertung at 375, 768 and 1280 px — with
 * matches, without matches and with the notice on hidden stornierte matches. Checks per capture that
 * the page does not overflow sideways.
 *
 * Expects the demo data (profile `demo`) and writes a Storno into the database — so run only against
 * a local environment. Password exclusively from ORGANIZER_PASSWORD.
 *
 * Call (app has to be running), from the project root:
 *   node tools/screenshots/name-search.mjs
 */

import { chromium } from "playwright-core";
import { mkdir } from "node:fs/promises";
import path from "node:path";

const OUT_DIR = path.resolve(import.meta.dirname, "../../target/screenshots");
const baseUrl = (process.env.BASE_URL ?? "http://localhost:8080").replace(/\/$/, "");
const username = process.env.ORGANIZER_USERNAME ?? "user";
const password = process.env.ORGANIZER_PASSWORD;
// The active demo Sprechtag (db/demo/R__demo_stammdaten.sql).
const AUSWERTUNG = `${baseUrl}/auswertung/00000000-0000-0000-0005-000000000001`;
const WIDTHS = [375, 768, 1280];

if (!password) {
  console.error("ORGANIZER_PASSWORD is not set.");
  process.exit(1);
}

let overflowing = false;
const browser = await chromium.launch({ channel: "chrome" });
try {
  const context = await browser.newContext({
    viewport: { width: WIDTHS[0], height: 900 },
    deviceScaleFactor: 2,
  });
  const page = await context.newPage();

  await page.goto(`${baseUrl}/login`, { waitUntil: "networkidle" });
  await page.fill('input[name="username"]', username);
  await page.fill('input[name="password"]', password);
  await page.press('input[name="password"]', "Enter");
  await page.waitForURL((url) => !url.pathname.endsWith("/login"), { timeout: 15_000 });
  await mkdir(OUT_DIR, { recursive: true });

  // 1. Match: Familie Neumann has two Termine with two Lehrkräfte.
  for (const width of WIDTHS) {
    await open(page, width);
    await search(page, "neumann");
    await shot(page, `namenssuche-treffer-${width}`);
  }

  // 2. No match.
  await open(page, 375);
  await search(page, "Meierhofer");
  await shot(page, "namenssuche-leer-375");

  // 3. Notice on stornierte matches: stornieren a Buchung of Lena Neumann, toggle stays off.
  await open(page, 1280);
  await search(page, "neumann");
  await page.locator(".auswertung__storno").first().click();
  await page.getByRole("dialog").getByRole("button", { name: "Stornieren", exact: true }).click();
  await settle(page);
  for (const width of WIDTHS) {
    await page.setViewportSize({ width, height: 900 });
    await settle(page);
    await shot(page, `namenssuche-stornierte-${width}`);
  }
  // The button in the notice switches the stornierte ones on.
  await page.locator(".auswertung__search-notice-button").click();
  await settle(page);
  await shot(page, "namenssuche-stornierte-eingeblendet-1280");
} finally {
  await browser.close();
}
process.exit(overflowing ? 1 : 0);

async function open(page, width) {
  await page.setViewportSize({ width, height: 900 });
  await page.goto(AUSWERTUNG, { waitUntil: "networkidle" });
  await settle(page);
}

async function search(page, term) {
  await page.locator(".auswertung__search input").fill(term);
  // ValueChangeMode.LAZY waits 400 ms after the last keystroke.
  await page.waitForTimeout(900);
  await settle(page);
}

async function shot(page, name) {
  const file = path.join(OUT_DIR, `${name}.png`);
  await page.screenshot({ path: file, fullPage: true });
  const tooWide = await page.evaluate(
    () => document.documentElement.scrollWidth > document.documentElement.clientWidth,
  );
  if (tooWide) {
    overflowing = true;
  }
  console.log(`  -> ${file}${tooWide ? "  (OVERFLOW!)" : ""}`);
}

async function settle(page) {
  await page
    .waitForFunction(() => document.querySelectorAll("vaadin-button:not(:defined)").length === 0)
    .catch(() => {});
  await page.waitForTimeout(500);
}
