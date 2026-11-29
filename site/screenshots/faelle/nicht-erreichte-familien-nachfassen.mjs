// Nicht erreichte Familien nachfassen: the notice in the list and the block "Nicht erreicht" at the
// top of the Auswertung. Both exist only because the demo seed has a failed Ausfall mail at the
// Sprechtag whose Anmeldung is beendet (Issue #207). The run changes nothing.

/** The Sprechtag from the demo seed with the failed Ausfall mail. */
const SPRECHTAG = 'Elternsprechtag Klassen 7 und 8';

export default async function ({ page, baseUrl, photo, highlight, settle }) {
	await page.goto(`${baseUrl}/sprechtage`, { waitUntil: 'networkidle' });
	await settle(page);

	const row = page.locator('.sprechtag-table__row').filter({ hasText: SPRECHTAG });
	const notice = row.locator('.sprechtag-table__not-reached');
	await highlight(notice);
	await photo(row, 'hinweis-in-der-liste');

	await notice.click();
	await page.waitForURL(/\/auswertung\//);
	await settle(page);

	await photo(page.locator('.auswertung__not-reached'), 'block-nicht-erreicht');
}
