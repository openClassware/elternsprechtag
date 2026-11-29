// What the screenshot modules share: login, waiting for Vaadin, capture of a detail, storing of
// generated files, the highlighting frame and the mailbox with the mails of the app. A module gets
// this from the runner, ready wired.
import { mkdir, readFile, readdir, writeFile } from 'node:fs/promises';
import path from 'node:path';
import { newFiles, parseMail } from './mails.mjs';

/** How the pages appear on the desktop: a laptop window, sharp for Retina displays. */
export const VIEWPORT = { viewport: { width: 1280, height: 800 }, deviceScaleFactor: 2 };

/**
 * Logs in as the Organizer. The credentials come from the environment and are never printed — as
 * with `tools/screenshots`.
 */
export async function login(page, { baseUrl, username, password }) {
	await page.goto(`${baseUrl}/login`, { waitUntil: 'networkidle' });
	// <vaadin-login-form> encapsulates the fields in the open shadow DOM; Playwright pierces it.
	await page.fill('input[name="username"]', username);
	await page.fill('input[name="password"]', password);
	await page.press('input[name="password"]', 'Enter');
	await page
		.waitForURL((url) => !url.pathname.endsWith('/login'), { timeout: 15_000 })
		.catch(() => {
			throw new Error('Login failed: the app stayed on /login. Are ORGANIZER_USERNAME/ORGANIZER_PASSWORD correct?');
		});
	await settle(page);
}

/**
 * Vaadin builds up the view only after the first roundtrip, `networkidle` alone takes effect too
 * early. It waits until the Vaadin components are defined, plus a short buffer for the layout. Only
 * `vaadin-*`: on the Eltern page Flow's own container (`flow-container-root-…`) stays undefined
 * forever — the condition would never become true, every call would run into the timeout, and the
 * polling in step with the screen refresh brought the tab to a crash after a while.
 */
export async function settle(page) {
	await page
		.waitForFunction(() => ![...document.querySelectorAll(':not(:defined)')].some((e) => e.localName.startsWith('vaadin-')))
		.catch(() => {});
	await page.waitForTimeout(300);
}

/**
 * Highlights an element with a plain frame. There are no arrows and numbers — the text of the use
 * case page says what matters.
 */
export async function highlight(locator) {
	await locator.evaluate((element) => {
		element.style.outline = '3px solid #d97706';
		element.style.outlineOffset = '4px';
	});
}

/**
 * Delivers the capture function of a module: it photographs the detail of a locator to
 * `<target>/<name>.png`. There are no whole pages. If the selector does not match, the run fails.
 */
export function capture(target) {
	return async (locator, name) => {
		await mkdir(target, { recursive: true });
		await locator.waitFor({ state: 'visible', timeout: 10_000 });
		const file = path.join(target, `${name}.png`);
		await locator.screenshot({ path: file, animations: 'disabled' });
		return file;
	};
}

/**
 * Delivers the store of a module for generated files that are not details — such as a sample PDF for
 * download. They lie next to the images under `<target>/<name>`, likewise gitignored and emptied
 * before every run of the module.
 */
export function fileStore(target) {
	return async (name, content) => {
		await mkdir(target, { recursive: true });
		const file = path.join(target, name);
		await writeFile(file, content);
		return file;
	};
}

/**
 * The mailbox of a run: the mail directory of the app, if it runs with ELTERNSPRECHTAG_MAIL_ABLAGE.
 * `snapshot()` remembers what is already there; `waitFor(snapshot, subject)` delivers the first mail
 * stored after that whose subject matches. The app sends in the background after saving, so the mail
 * comes a moment after the click — with the Erinnerung scheduler only with its next run.
 *
 * Without a directory only the access fails, not the run: only a module that needs mails needs the
 * mail directory.
 */
export function mailbox(directory) {
	const missing = () => {
		throw new Error(
			'MAIL_ABLAGE is not set — without the mail directory of the app there are no mail texts.\n' +
				'The app has to run with ELTERNSPRECHTAG_MAIL_ABLAGE on the same directory, see site/README.md.',
		);
	};
	if (!directory) return { snapshot: missing, waitFor: missing };

	const list = async () => {
		await mkdir(directory, { recursive: true });
		return readdir(directory);
	};
	return {
		snapshot: list,
		async waitFor(before, subject, { timeout = 30_000 } = {}) {
			const end = Date.now() + timeout;
			while (Date.now() < end) {
				for (const file of newFiles(before, await list())) {
					const mail = parseMail(await readFile(path.join(directory, file), 'utf8'));
					if (subject.test(mail.subject)) return mail;
				}
				await new Promise((resume) => setTimeout(resume, 250));
			}
			throw new Error(`No mail with subject ${subject} in ${directory} after ${timeout / 1000} s.`);
		},
	};
}
