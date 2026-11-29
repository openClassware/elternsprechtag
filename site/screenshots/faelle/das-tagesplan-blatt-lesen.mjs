// Das Tagesplan-Blatt lesen: downloads the ZIP of the Tagespläne, the way the Organizer does it, and
// shows the first page of Anna Krause's sheet as an image. The same PDF lies next to it as a sample
// for download — generated in this run, not in the repo.
import { readFile } from 'node:fs/promises';
import { captureFirstPage, sheetFromZip } from '../tagesplan.mjs';

/** The Sprechtag from the demo seed that takes place in three days. */
const SPRECHTAG = 'Elternsprechtag Klassen 7 und 8';

/** Anna Krause has vergebene Termine there in the demo seed, one with a Notiz, and buchbare in between. */
const KUERZEL = 'KRA';

export default async function ({ page, baseUrl, photo, storeFile, settle }) {
	await page.goto(`${baseUrl}/sprechtage`, { waitUntil: 'networkidle' });
	await settle(page);

	const row = page.locator('.sprechtag-table__row').filter({ hasText: SPRECHTAG });
	await row.locator('.sprechtag-table__menu').click();
	await page.locator('vaadin-context-menu-item').filter({ hasText: 'Auswerten' }).click();
	await page.waitForURL(/\/auswertung\//);
	await settle(page);

	const [download] = await Promise.all([
		page.waitForEvent('download'),
		page.locator('.auswertung__print-link').click(),
	]);
	const pdf = sheetFromZip(await readFile(await download.path()), KUERZEL);

	await storeFile('tagesplan-beispiel.pdf', pdf);
	await captureFirstPage({ context: page.context(), pdf, photo, name: 'blatt' });
}
