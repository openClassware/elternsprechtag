// Einen Sprechtag anlegen: the block "Termin & Zeiten" with the calculated days below Erinnerung and
// Anmeldefrist. Photographed is the form of the Entwurf from the demo seed — it is the same as when
// creating, but already has a date. The run only sets the Erinnerung, nothing is ever saved; the demo
// seed stays unchanged.

/** The Entwurf from the demo seed. */
const SPRECHTAG = 'Elternsprechtag Sommer';

export default async function ({ page, baseUrl, photo, settle }) {
	await page.goto(`${baseUrl}/sprechtage`, { waitUntil: 'networkidle' });
	await settle(page);

	const row = page.locator('.sprechtag-table__row').filter({ hasText: SPRECHTAG });
	await row.locator('.sprechtag-table__menu').click();
	await page.locator('vaadin-context-menu-item').filter({ hasText: 'Bearbeiten' }).click();
	await page.waitForURL(/\/sprechtag\//);
	await settle(page);

	// With an Erinnerung the field shows the calculated day below it, without one only "0 = keine Erinnerung".
	const erinnerung = page.locator('vaadin-integer-field').filter({ hasText: 'Erinnerung' }).locator('input');
	await erinnerung.fill('1');
	// No focus in the image: the value takes effect on leaving the field, after that nothing stays marked.
	await erinnerung.blur();
	await settle(page);

	const block = page.locator('.form-panel').filter({ has: page.locator('.form-panel__title', { hasText: 'Termin & Zeiten' }) });
	await photo(block, 'termin-und-zeiten');
}
