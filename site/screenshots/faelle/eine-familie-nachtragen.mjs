// Eine Familie nachtragen: the block "Ihre Angaben" with the toggle for Familien without an email
// address of their own. The toggle exists only with a configured Stellvertreteradresse — that one is
// set by the docs instance (.github/actions/docs-site). Nothing is ever nachgetragen.

/** The veröffentlichter Sprechtag from the demo seed. */
const SPRECHTAG = 'Elternsprechtag Klassen 5 und 6';

export default async function ({ page, baseUrl, photo, settle }) {
	await page.goto(`${baseUrl}/sprechtage`, { waitUntil: 'networkidle' });
	await settle(page);

	const row = page.locator('.sprechtag-table__row').filter({ hasText: SPRECHTAG });
	await row.locator('.sprechtag-table__menu').click();
	await page.locator('vaadin-context-menu-item').filter({ hasText: 'Auswerten' }).click();
	await page.waitForURL(/\/auswertung\//);
	await settle(page);

	await page.locator('.auswertung__nachtragen-button').click();
	await page.waitForURL(/\/nachtragen\//);
	await settle(page);

	const angaben = page.locator('.elternsprechtag-view__section').filter({ has: page.locator('.nachtragen-view__stellvertreteradresse-toggle') });
	await photo(angaben, 'angaben');
}
