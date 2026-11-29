// Eine Buchung stornieren: the confirmation dialog with Schüler, time of day, Lehrkraft and the
// toggle for the request for deletion. The run aborts in the dialog — nothing is ever storniert, the
// demo seed stays unchanged.

/** The veröffentlichter Sprechtag from the demo seed. */
const SPRECHTAG = 'Elternsprechtag Klassen 5 und 6';

/** A Buchung that holds at this Sprechtag. */
const SCHUELER = 'Emre Yilmaz';

export default async function ({ page, baseUrl, photo, settle }) {
	await page.goto(`${baseUrl}/sprechtage`, { waitUntil: 'networkidle' });
	await settle(page);

	const row = page.locator('.sprechtag-table__row').filter({ hasText: SPRECHTAG });
	await row.locator('.sprechtag-table__menu').click();
	await page.locator('vaadin-context-menu-item').filter({ hasText: 'Auswerten' }).click();
	await page.waitForURL(/\/auswertung\//);
	await settle(page);

	const buchung = page.locator('.auswertung__row').filter({ hasText: SCHUELER }).first();
	await buchung.locator('.auswertung__storno').click();

	const dialog = page.locator('vaadin-dialog.buchung-stornieren-dialog');
	await dialog.locator('.buchung-stornieren-dialog__angaben-entfernen').waitFor();
	await photo(dialog.locator('[part="overlay"]'), 'dialog');

	await dialog.getByRole('button', { name: 'Abbrechen' }).click();
}
