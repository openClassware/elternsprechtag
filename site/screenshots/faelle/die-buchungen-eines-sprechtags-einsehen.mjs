// Die Buchungen eines Sprechtags einsehen: the filter row of the Auswertung with "Stornierte
// anzeigen" switched on and the block of a Lehrkraft in which a stornierte row stands. The toggle
// exists only because the demo seed has a stornierte Buchung at the veröffentlichter Sprechtag.

/** The veröffentlichter Sprechtag from the demo seed. */
const SPRECHTAG = 'Elternsprechtag Klassen 5 und 6';

/** The Lehrkraft with whom the demo seed has a stornierte Buchung. */
const LEHRKRAFT = 'Anna Krause';

export default async function ({ page, baseUrl, photo, settle }) {
	await page.goto(`${baseUrl}/sprechtage`, { waitUntil: 'networkidle' });
	await settle(page);

	const row = page.locator('.sprechtag-table__row').filter({ hasText: SPRECHTAG });
	await row.locator('.sprechtag-table__menu').click();
	await page.locator('vaadin-context-menu-item').filter({ hasText: 'Auswerten' }).click();
	await page.waitForURL(/\/auswertung\//);
	await settle(page);

	await page.locator('.auswertung__stornierte-toggle').click();
	const block = page.locator('.auswertung__section').filter({ hasText: LEHRKRAFT });
	await block.locator('.auswertung__row--storniert').waitFor();
	await settle(page);

	await photo(page.locator('.auswertung__filter'), 'filter');
	await photo(block, 'plan-mit-stornierter');
}
