// Einen Entwurf löschen: the confirmation dialog with the title of the Entwurf. The run aborts in the
// dialog — nothing is ever gelöscht, the demo seed stays unchanged.

/** The Entwurf from the demo seed. */
const SPRECHTAG = 'Elternsprechtag Sommer';

export default async function ({ page, baseUrl, photo, settle }) {
	await page.goto(`${baseUrl}/sprechtage`, { waitUntil: 'networkidle' });
	await settle(page);

	const row = page.locator('.sprechtag-table__row').filter({ hasText: SPRECHTAG });
	await row.locator('.sprechtag-table__menu').click();
	await page.locator('vaadin-context-menu-item').filter({ hasText: 'Löschen' }).click();

	const dialog = page.locator('vaadin-dialog.sprechtag-loeschen-dialog');
	await dialog.locator('.sprechtag-loeschen-dialog__message').waitFor();
	await photo(dialog.locator('[part="overlay"]'), 'dialog');

	await dialog.getByRole('button', { name: 'Abbrechen' }).click();
}
