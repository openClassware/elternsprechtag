// Einen Termin am Telefon nachschlagen: the Auswertung with the last name in the field "Name".
// Familie Hartmann has Termine with two Lehrkräfte in the demo seed; both blocks stay, the others
// fall away.

/** The Sprechtag from the demo seed that takes place in three days. */
const SPRECHTAG = 'Elternsprechtag Klassen 7 und 8';

const NAME = 'Hartmann';

export default async function ({ page, baseUrl, photo, settle }) {
	await page.goto(`${baseUrl}/sprechtage`, { waitUntil: 'networkidle' });
	await settle(page);

	const row = page.locator('.sprechtag-table__row').filter({ hasText: SPRECHTAG });
	await row.locator('.sprechtag-table__menu').click();
	await page.locator('vaadin-context-menu-item').filter({ hasText: 'Auswerten' }).click();
	await page.waitForURL(/\/auswertung\//);
	await settle(page);

	const sections = page.locator('.auswertung__section');
	const before = await sections.count();
	const input = page.locator('.auswertung__search input');
	await input.fill(NAME);
	// Filtering happens while typing; it is done when only the blocks with matches are left.
	await page.waitForFunction(
		([selector, count]) => document.querySelectorAll(selector).length < count,
		['.auswertung__section', before],
	);
	// No focus frame in the image; the search stays in effect.
	await input.blur();
	await settle(page);

	await photo(page.locator('.auswertung__filter'), 'suche');
	await photo(page.locator('.auswertung__sections'), 'treffer');
}
