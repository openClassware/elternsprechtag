// Stammdaten pflegen: the Klassen page and the confirmation dialog before Stilllegen. The run aborts
// in the dialog — nothing is ever stillgelegt, the demo seed stays unchanged. Also the Fächer and
// Lehraufträge pages.

export default async function ({ page, baseUrl, photo, settle }) {
	await page.goto(`${baseUrl}/stammdaten/klassen`, { waitUntil: 'networkidle' });
	await settle(page);

	await page.locator('.stammdaten-table__row').first().waitFor();
	await photo(page.locator('.stammdaten-view'), 'klassen');

	await page.locator('.stammdaten-table__row').first().getByRole('button', { name: 'Stilllegen' }).click();

	const dialog = page.locator('vaadin-dialog.stilllegen-dialog');
	await dialog.locator('.stilllegen-dialog__consequence').waitFor();
	await photo(dialog.locator('[part="overlay"]'), 'stilllegen-dialog');

	await dialog.getByRole('button', { name: 'Abbrechen' }).click();

	await page.goto(`${baseUrl}/stammdaten/faecher`, { waitUntil: 'networkidle' });
	await settle(page);

	await page.locator('.stammdaten-table__row').first().waitFor();
	await photo(page.locator('.stammdaten-view'), 'faecher');

	// Lehraufträge: the Gesamtliste for the Schuljahreswechsel; read only, nothing is marked.
	await page.goto(`${baseUrl}/stammdaten/lehrauftraege`, { waitUntil: 'networkidle' });
	await settle(page);

	await page.locator('.stammdaten-table__row').first().waitFor();
	await photo(page.locator('.stammdaten-view'), 'lehrauftraege');

	await page.goto(`${baseUrl}/stammdaten/lehrkraefte`, { waitUntil: 'networkidle' });
	await settle(page);

	await page.locator('.stammdaten-table__row').first().waitFor();
	await photo(page.locator('.stammdaten-view'), 'lehrkraefte');

	// The Lehrkraft page with its Lehraufträge: open the selection under the first line and the
	// dialog before Stilllegen, then abort both — the seed stays unchanged.
	await page.locator('.stammdaten-table__row a.stammdaten-table__anchor').first().click();
	await page.locator('.lehrauftraege__row').first().waitFor();
	await photo(page.locator('.stammdaten-view'), 'lehrkraft-seite');

	const line = page.locator('.lehrauftraege__row').first();
	await line.getByRole('button', { name: 'Klassen hinzufügen' }).click();
	await line.locator('.lehrauftraege__picker').waitFor();
	await photo(line, 'klassen-hinzufuegen');
	await line.getByRole('button', { name: 'Abbrechen' }).click();

	await line.getByRole('button', { name: 'Lehrauftrag stilllegen' }).click();
	const stilllegen = page.locator('vaadin-dialog.stilllegen-dialog');
	await stilllegen.locator('.stilllegen-dialog__consequence').waitFor();
	await photo(stilllegen.locator('[part="overlay"]'), 'lehrauftrag-stilllegen-dialog');
	await stilllegen.getByRole('button', { name: 'Abbrechen' }).click();
}
