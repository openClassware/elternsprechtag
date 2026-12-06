// Einen Sprechtag veröffentlichen, Abschnitt "Termine ergänzen": the confirmation dialog that names
// the Lehrkräfte without Termine. The run aborts in the dialog — nothing is ever ergänzt.
//
// The entry only exists where a Lehrkraft got a Lehrauftrag after the Veröffentlichen. The demo seed
// has no such Sprechtag; where there is none, the module takes no photo and the run goes on.

export default async function ({ page, baseUrl, photo, settle }) {
	await page.goto(`${baseUrl}/sprechtage`, { waitUntil: 'networkidle' });
	await settle(page);

	for (const menu of await page.locator('.sprechtag-table__menu').all()) {
		await menu.click();
		const entry = page.locator('vaadin-context-menu-item').filter({ hasText: 'Termine ergänzen' });
		if ((await entry.count()) === 0) {
			await page.keyboard.press('Escape');
			continue;
		}
		await entry.click();
		const dialog = page.locator('vaadin-dialog.termine-ergaenzen-dialog');
		await dialog.locator('.termine-ergaenzen-dialog__message').waitFor();
		await photo(dialog.locator('[part="overlay"]'), 'dialog');
		await dialog.getByRole('button', { name: 'Abbrechen' }).click();
		return;
	}
}
