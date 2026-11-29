// Den Zugangs-Link an die Eltern weitergeben: the dialog "Link teilen" with the complete link. The
// run closes the dialog again, without copying.

/** The active Sprechtag from the demo seed — only a veröffentlichter one has "Link kopieren". */
const SPRECHTAG = 'Elternsprechtag Klassen 5 und 6';

export default async function ({ page, baseUrl, photo, settle }) {
	await page.goto(`${baseUrl}/sprechtage`, { waitUntil: 'networkidle' });
	await settle(page);

	const row = page.locator('.sprechtag-table__row').filter({ hasText: SPRECHTAG });
	await row.locator('.sprechtag-table__menu').click();
	await page.locator('vaadin-context-menu-item').filter({ hasText: 'Link kopieren' }).click();

	const dialog = page.locator('vaadin-dialog').filter({ has: page.locator('.share-link-dialog__link') });
	await dialog.locator('.share-link-dialog__link').waitFor();
	await photo(dialog.locator('[part="overlay"]'), 'dialog');

	await dialog.getByRole('button', { name: 'Schließen' }).click();
}
