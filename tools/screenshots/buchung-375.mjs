/**
 * Plays through a complete Buchung in the Eltern view at 375 x 667 px and checks after every step
 * that the document is not wider than the viewport. The route is public, no password is needed.
 *
 * Call (app has to be running, Sprechtag has to be veröffentlicht):
 *   node tools/screenshots/buchung-375.mjs <access-token>
 *
 * Writes a real Buchung into the database — run only against a local environment.
 */
import { chromium } from "playwright-core";
import { mkdir } from "node:fs/promises";
import path from "node:path";

const token = process.argv[2];
if (!token) {
  console.error("No Access-Token given. Example: node buchung-375.mjs cfe70d1d-...");
  process.exit(1);
}

const baseUrl = (process.env.BASE_URL ?? "http://localhost:8080").replace(/\/$/, "");
const OUT_DIR = path.resolve(import.meta.dirname, "../../target/screenshots");
await mkdir(OUT_DIR, { recursive: true });

const browser = await chromium.launch({ channel: "chrome" });
const context = await browser.newContext({
  viewport: { width: 375, height: 667 },
  deviceScaleFactor: 2,
  isMobile: true,
  hasTouch: true,
});
const page = await context.newPage();

const overflowing = [];

await page.goto(`${baseUrl}/elternsprechtag/${token}`, { waitUntil: "networkidle" });
await settle();
await checkOverflow("1 Buchung view loaded");
await shot("1-start");

// Step 1: fill in Angaben and select Klasse — only after that does the view know the Lehrkräfte.
await page.locator("vaadin-text-field input").first().fill("Anna Müller");
await page.locator("vaadin-text-field input").nth(1).fill("Lukas Müller");
await page.locator("vaadin-email-field input").first().fill("anna.mueller@example.com");
await page.locator("vaadin-email-field input").nth(1).fill("anna.mueller@example.com");
await page.locator("vaadin-select").click();
await page.waitForTimeout(400);
const klasse = page.locator("vaadin-select-item").first();
console.log("      Klasse:", (await klasse.textContent()).trim());
await klasse.click();
await settle();
await checkOverflow("2 Angaben filled in, Klasse selected");
await shot("2-angaben");

// Step 2: Lehrkraft
const lehrkraefte = page.locator(".elternsprechtag-view__lehrkraft");
console.log("      Lehrkräfte:", await lehrkraefte.count());
await lehrkraefte.first().click();
await settle();
await checkOverflow("3 Lehrkraft selected");
await shot("3-lehrkraft");

// Step 3: first buchbarer Termin
const slots = page.locator(
  ".elternsprechtag-view__slot:not(.elternsprechtag-view__slot--not-buchbar):not(.elternsprechtag-view__slot--zeitkonflikt)",
);
console.log("      buchbare Slots:", await slots.count());
await slots.first().click();
await settle();
await checkOverflow("4 Termin selected");
await shot("4-termin");

// Step 4: Notiz, then submit
await page.locator("vaadin-text-area textarea").fill("Bitte über Mathe sprechen.");
await settle();
const buchen = page.locator(".elternsprechtag-view__footer vaadin-button").first();
console.log("      Buchen button enabled:", !(await buchen.isDisabled()));
await buchen.click();
await page.waitForTimeout(2500);
await settle();
await checkOverflow("5 confirmation page");
await shot("5-bestaetigung");

const confirmed = (await page.locator(".elternsprechtag-view__confirm-success").count()) > 0;
console.log("      Confirmation banner visible:", confirmed);

await browser.close();

console.log(
  overflowing.length === 0
    ? "\nRESULT: no horizontal overflow"
    : `\nRESULT: overflow at ${overflowing.join(", ")}`,
);
if (!confirmed || overflowing.length > 0) {
  process.exit(1);
}

/**
 * Observable behavior instead of implementation: does the page run beyond the right edge? On a hit,
 * the first elements are named that stick out of the viewport on the right.
 */
async function checkOverflow(step) {
  const measurement = await page.evaluate(() => ({
    scrollWidth: document.documentElement.scrollWidth,
    clientWidth: document.documentElement.clientWidth,
    candidates: [...document.querySelectorAll("*")]
      .filter((el) => el.getBoundingClientRect().right > window.innerWidth + 1)
      .slice(0, 5)
      .map((el) => `${el.tagName.toLowerCase()}.${el.className || "-"}`.slice(0, 90)),
  }));
  const ok = measurement.scrollWidth <= measurement.clientWidth;
  console.log(
    `${ok ? "OK  " : "FAIL"} ${step}: scrollWidth=${measurement.scrollWidth} clientWidth=${measurement.clientWidth}`,
  );
  if (!ok) {
    console.log("      Candidates:", measurement.candidates.join(" | "));
    overflowing.push(step);
  }
}

/** Vaadin builds up the view only after the roundtrip; wait for defined custom elements. */
async function settle() {
  await page
    .waitForFunction(() => document.querySelectorAll("vaadin-button:not(:defined)").length === 0)
    .catch(() => {});
  await page.waitForTimeout(500);
}

async function shot(name) {
  await page.screenshot({ path: path.join(OUT_DIR, `buchung-375-${name}.png`), fullPage: true });
}
