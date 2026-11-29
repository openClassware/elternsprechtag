#!/usr/bin/env node
/**
 * Generates the screenshots and mail texts of the site from a running `demo` instance.
 *
 *   npm run screenshots                 all modules
 *   npm run screenshots -- <slug> ...   only these
 *
 * At most one module per page: `faelle/<slug>.mjs` for a use case page, `referenz/<slug>.mjs` for a
 * page of the reference. What it generates ends up under `src/assets/screenshots/<slug>/` (gitignored)
 * and is emptied before every run of the module.
 * Every module runs in a browser context of its own, freshly logged in — so the order is arbitrary.
 * Destructive flows are photographed by a module only up to the open dialog, so that the demo seed
 * stays unchanged. Whoever has to trigger something — the mails —, does so on an own Sprechtag
 * (`own-sprechtag.mjs`) that no other module touches.
 *
 * Environment: ORGANIZER_PASSWORD (mandatory, is never printed), ORGANIZER_USERNAME (default
 * `user`), BASE_URL (default `http://localhost:8080`), MAIL_ABLAGE (the mail directory of the app,
 * only for modules that pick up mails).
 */
import { chromium } from 'playwright-core';
import { readdir, rm } from 'node:fs/promises';
import path from 'node:path';
import { pathToFileURL } from 'node:url';
import { AREAS, selectModules } from './selection.mjs';
import { VIEWPORT, capture, fileStore, highlight, login, mailbox, settle } from './toolkit.mjs';

const SITE = path.resolve(import.meta.dirname, '..');
const PAGES = path.join(SITE, 'src/content/docs');
const OUTPUT = path.join(SITE, 'src/assets/screenshots');

const baseUrl = (process.env.BASE_URL ?? 'http://localhost:8080').replace(/\/$/, '');
const username = process.env.ORGANIZER_USERNAME ?? 'user';
const password = process.env.ORGANIZER_PASSWORD;
const mails = mailbox(process.env.MAIL_ABLAGE);

/** The files of a directory as `<prefix>/<slug>`, without the overview page `index`. */
const paths = async (directory, prefix, extension) =>
	(await readdir(directory).catch(() => []))
		.filter((file) => extension.test(file) && !file.startsWith('index.'))
		.map((file) => `${prefix}/${file.replace(extension, '')}`);
const all = async (list) => (await Promise.all(list)).flat();

let selection;
try {
	selection = selectModules({
		modules: await all(Object.keys(AREAS).map((module) => paths(path.join(import.meta.dirname, module), module, /\.mjs$/))),
		pages: await all(Object.values(AREAS).map((area) => paths(path.join(PAGES, area), area, /\.mdx?$/))),
		requested: process.argv.slice(2),
	});
} catch (error) {
	abort(error.message);
}
if (!password) {
	abort(
		'ORGANIZER_PASSWORD is not set — without a login the Organizer pages are not reachable.\n' +
			"PowerShell:  $env:ORGANIZER_PASSWORD = '...'\n" +
			'bash:        export ORGANIZER_PASSWORD=...',
	);
}

const browser = await chromium.launch({ channel: 'chrome' });
let failed = 0;
try {
	for (const modulePath of selection) {
		const slug = path.basename(modulePath);
		const target = path.join(OUTPUT, slug);
		await rm(target, { recursive: true, force: true });
		const context = await browser.newContext(VIEWPORT);
		try {
			const page = await context.newPage();
			await login(page, { baseUrl, username, password });
			const { default: module } = await import(pathToFileURL(path.join(import.meta.dirname, `${modulePath}.mjs`)).href);
			await module({ page, baseUrl, photo: capture(target), storeFile: fileStore(target), highlight, settle, mails });
			console.log(`✔ ${slug}`);
		} catch (error) {
			failed++;
			console.error(`✖ ${slug}: ${error.message}`);
		} finally {
			await context.close();
		}
	}
} finally {
	await browser.close();
}
if (failed > 0) abort(`${failed} of ${selection.length} screenshot modules failed.`);

function abort(message) {
	console.error(message);
	process.exit(1);
}
