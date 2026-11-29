#!/usr/bin/env node
/**
 * Screenshots of the running app at several viewport widths.
 *
 * The password comes exclusively from the environment (ORGANIZER_PASSWORD) and is never logged —
 * that way the script can also be called by someone who is not supposed to know or see the
 * credentials.
 *
 * Call (app has to be running):
 *   ORGANIZER_PASSWORD=... node screenshot.mjs /sprechtage 375 1024 1440
 *
 * Arguments in any order: everything with "/" at the beginning is a route, everything numeric a
 * width. Without a width given, the project breakpoints 375/1024/1440 take effect.
 *
 * For images that are published (README), start the app with
 * VAADIN_DEVMODE_DEVTOOLS_ENABLED=false — otherwise the control of the Vaadin dev tools sits in the
 * image at the bottom right. Hiding it by CSS does not take effect there.
 */

import { chromium } from "playwright-core";
import { mkdir } from "node:fs/promises";
import path from "node:path";

const DEFAULT_WIDTHS = [375, 1024, 1440];
const VIEWPORT_HEIGHT = 900;
const OUT_DIR = path.resolve(import.meta.dirname, "../../target/screenshots");

const baseUrl = (process.env.BASE_URL ?? "http://localhost:8080").replace(/\/$/, "");
const username = process.env.ORGANIZER_USERNAME ?? "user";
const password = process.env.ORGANIZER_PASSWORD;

const args = process.argv.slice(2);
const routes = args.filter((arg) => arg.startsWith("/"));
const widths = args.filter((arg) => /^\d+$/.test(arg)).map(Number);
const unknown = args.filter((arg) => !arg.startsWith("/") && !/^\d+$/.test(arg));

if (unknown.length > 0) {
  fail(`Unknown arguments: ${unknown.join(", ")}. Routes start with "/", widths are numbers.`);
}
if (routes.length === 0) {
  fail('No route given. Example: node screenshot.mjs /sprechtage 375 1024');
}

/**
 * Login-protected routes need the password; the public Eltern page does not — and the login page
 * itself even less so: whoever is logged in is redirected away from /login and would never get to
 * see it.
 */
const PUBLIC_PREFIXES = ["/elternsprechtag", "/login"];
const needsLogin = routes.some(
  (route) => !PUBLIC_PREFIXES.some((prefix) => route.startsWith(prefix)),
);
if (needsLogin && !password) {
  fail(
    "ORGANIZER_PASSWORD is not set — the Organizer routes are not reachable without a login.\n" +
      "PowerShell:  $env:ORGANIZER_PASSWORD = '...'\n" +
      "bash:        export ORGANIZER_PASSWORD=...",
  );
}

const browser = await chromium.launch({ channel: "chrome" });
try {
  // One context for all captures: log in once, the session is kept across all widths. The viewport
  // is changed per width instead of reloading every time.
  const context = await browser.newContext({
    viewport: { width: widths[0] ?? DEFAULT_WIDTHS[0], height: VIEWPORT_HEIGHT },
    deviceScaleFactor: 2,
  });
  const page = await context.newPage();

  if (needsLogin) {
    await login(page);
  }

  await mkdir(OUT_DIR, { recursive: true });
  for (const route of routes) {
    for (const width of widths.length > 0 ? widths : DEFAULT_WIDTHS) {
      await page.setViewportSize({ width, height: VIEWPORT_HEIGHT });
      await page.goto(baseUrl + route, { waitUntil: "networkidle" });
      await settle(page);

      const file = path.join(OUT_DIR, `${slug(route)}-${width}px.png`);
      await page.screenshot({ path: file, fullPage: true });
      console.log(`${width}px  ${route}  ->  ${file}`);
    }
  }
} finally {
  await browser.close();
}

async function login(page) {
  await page.goto(`${baseUrl}/login`, { waitUntil: "networkidle" });
  // Vaadin's <vaadin-login-form> encapsulates the fields in the shadow DOM; Playwright's CSS
  // selectors pierce open shadow roots, hence input[name=...] is enough.
  await page.fill('input[name="username"]', username);
  await page.fill('input[name="password"]', password);
  await page.press('input[name="password"]', "Enter");
  await page.waitForURL((url) => !url.pathname.endsWith("/login"), { timeout: 15_000 }).catch(() => {
    fail("Login failed: the app stayed on /login. Are ORGANIZER_USERNAME/ORGANIZER_PASSWORD correct?");
  });
  await settle(page);
}

/**
 * Vaadin builds up the view only after the first roundtrip; so networkidle alone takes effect too
 * early. Wait until the custom elements are defined, plus a short buffer for layout.
 */
async function settle(page) {
  await page
    .waitForFunction(() => document.querySelectorAll("vaadin-button:not(:defined)").length === 0)
    .catch(() => {});
  await page.waitForTimeout(400);
}

function slug(route) {
  const cleaned = route.replace(/^\/+|\/+$/g, "").replace(/[^\w.-]+/g, "-");
  return cleaned === "" ? "root" : cleaned;
}

function fail(message) {
  console.error(message);
  process.exit(1);
}
