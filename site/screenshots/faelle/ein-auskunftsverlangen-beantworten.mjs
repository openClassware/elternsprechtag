// Ein Auskunftsverlangen beantworten: the search for Familie Wolf at the abgeschlossener Sprechtag.
// They have three Termine that hold and one stornierte Buchung there; the notice below the search
// names the stornierte one, a click brings it into the plan.

/** The abgeschlossener Sprechtag from the demo seed. */
const SPRECHTAG = 'Elternsprechtag Herbst';

const NAME = 'Wolf';

export default async function ({ page, baseUrl, photo, settle }) {
	await page.goto(`${baseUrl}/sprechtage`, { waitUntil: 'networkidle' });
	await settle(page);

	const row = page.locator('.sprechtag-table__row').filter({ hasText: SPRECHTAG });
	await row.locator('.sprechtag-table__menu').click();
	await page.locator('vaadin-context-menu-item').filter({ hasText: 'Auswerten' }).click();
	await page.waitForURL(/\/auswertung\//);
	await settle(page);

	const input = page.locator('.auswertung__search input');
	await input.fill(NAME);
	// Filtering happens while typing; it is done when the notice on the stornierte Buchung stands.
	const notice = page.locator('.auswertung__search-notice');
	await notice.waitFor({ state: 'visible' });
	// No focus frame in the image; the search stays in effect.
	await input.blur();
	await settle(page);
	await photo(notice, 'hinweis');

	await notice.locator('.auswertung__search-notice-button').click();
	await page.locator('.auswertung__row--storniert').first().waitFor({ state: 'visible' });
	await settle(page);
	await photo(page.locator('.auswertung__sections'), 'treffer');
}
