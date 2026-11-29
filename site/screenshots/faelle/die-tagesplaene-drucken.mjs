// Die Tagespläne drucken: the header of the Auswertung with the button "Pläne herunterladen (ZIP)",
// framed. Nothing is downloaded here; the sheet itself is shown by the page "Das Tagesplan-Blatt
// lesen".

/** The Sprechtag from the demo seed that takes place in three days. */
const SPRECHTAG = 'Elternsprechtag Klassen 7 und 8';

export default async function ({ page, baseUrl, photo, highlight, settle }) {
	await page.goto(`${baseUrl}/sprechtage`, { waitUntil: 'networkidle' });
	await settle(page);

	const row = page.locator('.sprechtag-table__row').filter({ hasText: SPRECHTAG });
	await row.locator('.sprechtag-table__menu').click();
	await page.locator('vaadin-context-menu-item').filter({ hasText: 'Auswerten' }).click();
	await page.waitForURL(/\/auswertung\//);
	await settle(page);

	await highlight(page.locator('.auswertung__print-link vaadin-button'));
	await photo(page.locator('.auswertung__header'), 'kopf');
}
