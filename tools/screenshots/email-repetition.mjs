#!/usr/bin/env node
/**
 * One-off script for Issue #111: the second input "E-Mail-Adresse wiederholen" of the Eltern view at
 * 375, 1024 and 1440 px — empty, with transposed letters after leaving the field, and matching.
 * Checks per capture field error, footer text and Buchen button as well as that the page does not
 * overflow sideways.
 *
 * Expects the demo data (profile `demo`, Zugangs-Link `demo-aktiv`). Submits nothing, so it writes
 * nothing into the database. The route is public, no password is needed.
 *
 * Call (app has to be running), from the project root:
 *   node tools/screenshots/email-repetition.mjs
 */

import { chromium } from "playwright-core";
import { mkdir } from "node:fs/promises";
import path from "node:path";

const OUT_DIR = path.resolve(import.meta.dirname, "../../target/screenshots");
const baseUrl = (process.env.BASE_URL ?? "http://localhost:8080").replace(/\/$/, "");
const ZUGANGS_LINK = `${baseUrl}/elternsprechtag/demo-aktiv`;
const WIDTHS = [375, 1024, 1440];

const errors = [];
const browser = await chromium.launch({ channel: "chrome" });
try {
  await mkdir(OUT_DIR, { recursive: true });
  for (const width of WIDTHS) {
    const context = await browser.newContext({
      viewport: { width, height: width === 375 ? 667 : 900 },
      deviceScaleFactor: 2,
    });
    const page = await context.newPage();
    await page.goto(ZUGANGS_LINK, { waitUntil: "networkidle" });
    await settle(page);

    const email = page.locator("vaadin-email-field").nth(0);
    const repetition = page.locator("vaadin-email-field").nth(1);

    // Angaben and one Termin — only with a selection does the footer name its blockers.
    await page.locator("vaadin-text-field input").nth(0).fill("Anna Müller");
    await page.locator("vaadin-text-field input").nth(1).fill("Lukas Müller");
    await email.locator("input").fill("anna.mueller@example.com");
    await page.locator("vaadin-select").click();
    await page.waitForTimeout(400);
    await page.locator("vaadin-select-item").first().click();
    await settle(page);
    await page.locator(".elternsprechtag-view__lehrkraft").first().click();
    await settle(page);
    await page
      .locator(
        ".elternsprechtag-view__slot:not(.elternsprechtag-view__slot--not-buchbar):not(.elternsprechtag-view__slot--zeitkonflikt)",
      )
      .first()
      .click();
    await settle(page);

    await check(page, width, "leer", { fieldError: false, buttonEnabled: false });

    // Transposed letters: while typing the field is silent, after leaving it reports.
    await repetition.locator("input").fill("anna.meuller@example.com");
    await settle(page);
    await check(page, width, "tippt", { fieldError: false, buttonEnabled: false });
    await repetition.locator("input").blur();
    await settle(page);
    await check(page, width, "abweichend", { fieldError: true, buttonEnabled: false });

    // Corrected, with different spelling and surrounding spaces: counts as equal.
    await repetition.locator("input").fill(" Anna.Mueller@example.com ");
    await settle(page);
    await check(page, width, "gleich", { fieldError: false, buttonEnabled: true });

    await context.close();
  }
} finally {
  await browser.close();
}

console.log(errors.length === 0 ? "\nRESULT: everything as expected" : `\nRESULT: ${errors.join(", ")}`);
if (errors.length > 0) {
  process.exit(1);
}

async function check(page, width, state, expected) {
  const step = `${width}-${state}`;
  const repetition = page.locator("vaadin-email-field").nth(1);
  const fieldError = await repetition.evaluate((el) => el.hasAttribute("invalid"));
  const buttonEnabled = !(await page
    .locator(".elternsprechtag-view__footer vaadin-button")
    .first()
    .isDisabled());
  const footer = (await page.locator(".elternsprechtag-view__footer-status").textContent()).trim();
  const widths = await page.evaluate(() => ({
    scroll: document.documentElement.scrollWidth,
    client: document.documentElement.clientWidth,
  }));

  const ok =
    fieldError === expected.fieldError &&
    buttonEnabled === expected.buttonEnabled &&
    widths.scroll <= widths.client;
  console.log(
    `${ok ? "OK  " : "FAIL"} ${step}: FieldError=${fieldError} Button=${buttonEnabled} ` +
      `Overflow=${widths.scroll > widths.client} Footer="${footer}"`,
  );
  if (!ok) {
    errors.push(step);
  }
  // Detail around the form — the whole page would be too long with the Termin grid open.
  await page
    .locator(".elternsprechtag-view__form")
    .screenshot({ path: path.join(OUT_DIR, `email-wiederholung-${step}.png`) });
  await page.screenshot({ path: path.join(OUT_DIR, `email-wiederholung-${step}-seite.png`) });
}

/** Vaadin builds up the view only after the roundtrip; wait for defined custom elements. */
async function settle(page) {
  await page
    .waitForFunction(() => document.querySelectorAll("vaadin-button:not(:defined)").length === 0)
    .catch(() => {});
  await page.waitForTimeout(500);
}
