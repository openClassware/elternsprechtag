// Einem Löschverlangen nachkommen: the confirmation "Angaben der Familie entfernen" at a row of the
// abgeschlossener Sprechtag, and the block of a Lehrkraft with a row whose Angaben are already
// removed. The run aborts in the dialog — nothing is ever removed; the removed row comes ready made
// from the demo seed.

/** The abgeschlossener Sprechtag from the demo seed. */
const SPRECHTAG = 'Elternsprechtag Herbst';

/** A Familie with Buchungen that hold at this Sprechtag. */
const SCHUELER = 'Jonas Wolf';

/** The placeholder of the Buchung whose Angaben the demo seed has already removed. */
const PLACEHOLDER = 'Schueler-7c1e4a90-001';

export default async function ({ page, baseUrl, photo, settle }) {
	await page.goto(`${baseUrl}/sprechtage`, { waitUntil: 'networkidle' });
	await settle(page);

	const row = page.locator('.sprechtag-table__row').filter({ hasText: SPRECHTAG });
	await row.locator('.sprechtag-table__menu').click();
	await page.locator('vaadin-context-menu-item').filter({ hasText: 'Auswerten' }).click();
	await page.waitForURL(/\/auswertung\//);
	await settle(page);

	const buchung = page.locator('.auswertung__row').filter({ hasText: SCHUELER }).first();
	await buchung.locator('.auswertung__angaben-entfernen').click();

	const dialog = page.locator('vaadin-dialog.angaben-entfernen-dialog');
	await dialog.locator('.angaben-entfernen-dialog__further').waitFor();
	await photo(dialog.locator('[part="overlay"]'), 'dialog');
	await dialog.getByRole('button', { name: 'Abbrechen' }).click();
	await dialog.waitFor({ state: 'hidden' });

	const block = page.locator('.auswertung__section').filter({ hasText: PLACEHOLDER });
	await photo(block, 'zeile');
}
