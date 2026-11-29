// Die Anmeldung verlängern oder wieder öffnen: the field "Anmeldefrist" of the Sprechtag whose
// Anmeldung is beendet in the demo seed, with a shorter period and the calculated new Anmeldeschluss
// below it. Nothing is ever saved; the demo seed stays unchanged.

/** The Sprechtag from the demo seed whose Anmeldung is beendet — it lies three days ahead. */
const SPRECHTAG = 'Elternsprechtag Klassen 7 und 8';

export default async function ({ page, baseUrl, photo, settle }) {
	await page.goto(`${baseUrl}/sprechtage`, { waitUntil: 'networkidle' });
	await settle(page);

	const row = page.locator('.sprechtag-table__row').filter({ hasText: SPRECHTAG });
	await row.locator('.sprechtag-table__menu').click();
	await page.locator('vaadin-context-menu-item').filter({ hasText: 'Bearbeiten' }).click();
	await page.waitForURL(/\/sprechtag\//);
	await settle(page);

	// Two days instead of seven: the Anmeldeschluss moves past today, the Anmeldung would be open again.
	const field = page.locator('vaadin-integer-field').filter({ hasText: 'Anmeldefrist' });
	const input = field.locator('input');
	await input.fill('2');
	// No focus in the image: the value takes effect on leaving the field, after that nothing stays marked.
	await input.blur();
	await field.getByText('Anmeldung bis').waitFor();
	await settle(page);

	await photo(field, 'anmeldefrist');
}
