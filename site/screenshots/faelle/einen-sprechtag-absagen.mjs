// Einen Sprechtag absagen: the confirmation dialog with the number of affected Schüler. The run
// aborts in the dialog — nothing is ever abgesagt, the demo seed stays unchanged.

/** The veröffentlichter Sprechtag from the demo seed that has Buchungen. */
const SPRECHTAG = 'Elternsprechtag Klassen 5 und 6';

export default async function ({ page, baseUrl, photo, settle }) {
	await page.goto(`${baseUrl}/sprechtage`, { waitUntil: 'networkidle' });
	await settle(page);

	const row = page.locator('.sprechtag-table__row').filter({ hasText: SPRECHTAG });
	await row.locator('.sprechtag-table__menu').click();
	await page.locator('vaadin-context-menu-item').filter({ hasText: 'Absagen' }).click();

	const dialog = page.locator('vaadin-dialog.sprechtag-absagen-dialog');
	await dialog.locator('.sprechtag-absagen-dialog__affected').waitFor();
	await photo(dialog.locator('[part="overlay"]'), 'dialog');

	await dialog.getByRole('button', { name: 'Abbrechen' }).click();
}
