// Einen Sprechtag bearbeiten: the block "Termin & Zeiten" of a veröffentlichter Sprechtag, with
// locked date, locked times and the reason below them. Nothing is ever saved.

/** The veröffentlichter Sprechtag from the demo seed. */
const SPRECHTAG = 'Elternsprechtag Klassen 5 und 6';

export default async function ({ page, baseUrl, photo, settle }) {
	await page.goto(`${baseUrl}/sprechtage`, { waitUntil: 'networkidle' });
	await settle(page);

	const row = page.locator('.sprechtag-table__row').filter({ hasText: SPRECHTAG });
	await row.locator('.sprechtag-table__menu').click();
	await page.locator('vaadin-context-menu-item').filter({ hasText: 'Bearbeiten' }).click();
	await page.waitForURL(/\/sprechtag\//);
	await settle(page);

	const block = page.locator('.form-panel').filter({ has: page.locator('.form-panel__title', { hasText: 'Termin & Zeiten' }) });
	await block.getByText('Liegt seit dem Veröffentlichen fest').waitFor();
	await photo(block, 'gesperrte-zeiten');
}
