// Eine Lehrkraft fällt aus: the dialog with the Termine of the Lehrkraft, two vergebene ones ticked,
// so that the summary "… Termine ausgewählt · etwa … Kinder betroffen" shows something. The run aborts
// in the dialog — no Termin is ever marked entfallen, the demo seed stays unchanged.

/** The veröffentlichter Sprechtag from the demo seed: the Anmeldung is running, the mail leads back into the Buchung. */
const SPRECHTAG = 'Elternsprechtag Klassen 5 und 6';

/** The Lehrkraft with whom the demo seed has two Buchungen that hold right at the start. */
const LEHRKRAFT = 'Anna Krause';

export default async function ({ page, baseUrl, photo, settle }) {
	await page.goto(`${baseUrl}/sprechtage`, { waitUntil: 'networkidle' });
	await settle(page);

	const row = page.locator('.sprechtag-table__row').filter({ hasText: SPRECHTAG });
	await row.locator('.sprechtag-table__menu').click();
	await page.locator('vaadin-context-menu-item').filter({ hasText: 'Auswerten' }).click();
	await page.waitForURL(/\/auswertung\//);
	await settle(page);

	const block = page.locator('.auswertung__section').filter({ hasText: LEHRKRAFT });
	await block.locator('.auswertung__ausfall-button').click();

	const dialog = page.locator('vaadin-dialog.ausfall-dialog');
	const vergeben = dialog.locator('.ausfall-dialog__row').filter({ hasText: 'gebucht' });
	await vergeben.first().waitFor();
	for (let i = 0; i < 2; i++) {
		await vergeben.nth(i).locator('vaadin-checkbox').click();
		await settle(page);
	}
	await photo(dialog.locator('[part="overlay"]'), 'dialog');

	await dialog.getByRole('button', { name: 'Abbrechen' }).click();
}
