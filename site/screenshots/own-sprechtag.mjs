// A Sprechtag that only one module touches. Whoever has to trigger something that changes the state
// of the data — a Buchung, an Absage —, does so here instead of on a Sprechtag of the demo seed: the
// other modules photograph the seed and have to find it the way it is written, in any order.
//
// It is created by "Duplizieren" from the abgesagter Sprechtag of the seed. No module photographs
// that one by its title; so a copy that an aborted run leaves behind under its name disturbs nobody.
// At the end the Sprechtag of the module is abgesagt — it stays as *Abgesagt*, like every
// veröffentlichter Sprechtag.

/** The abgesagter Sprechtag from the demo seed, template of every copy. */
const TEMPLATE = 'Elternsprechtag Winter';

/** Title of the own Sprechtag. All modules that need one share it — `createSprechtag` first cleans
 * up what another module has left behind under it. */
export const OWN_SPRECHTAG = 'Elternsprechtag Frühjahr';

/** The Familie whose Buchungen are made at an own Sprechtag. */
export const FAMILIE = { name: 'Anna Müller', schueler: 'Lukas Müller', email: 'anna.mueller@example.org' };

/** A row of the Sprechtag list whose title is exactly this. */
function rowWith(page, title) {
	return page
		.locator('.sprechtag-table__row')
		.filter({ has: page.locator('.sprechtag-table__title').getByText(title, { exact: true }) });
}

async function goToList(page, { baseUrl, settle }) {
	await page.goto(`${baseUrl}/sprechtage`, { waitUntil: 'networkidle' });
	await settle(page);
}

async function selectInMenu(page, row, entry) {
	await row.locator('.sprechtag-table__menu').click();
	await page.locator('vaadin-context-menu-item').filter({ hasText: entry }).click();
}

/**
 * Cleans up what an aborted run has left behind under this title: an Entwurf is gelöscht, a
 * veröffentlichter Sprechtag abgesagt. After that there are at most abgesagte ones left.
 */
async function cleanUp(page, toolkit, title) {
	for (;;) {
		await goToList(page, toolkit);
		const open = rowWith(page, title).filter({ hasNotText: 'Abgesagt' }).first();
		if ((await open.count()) === 0) return;
		if ((await open.locator('.status-badge').innerText()).includes('Entwurf')) {
			await selectInMenu(page, open, 'Löschen');
			await page.locator('vaadin-dialog.sprechtag-loeschen-dialog').getByRole('button', { name: 'Löschen' }).click();
		} else {
			await selectInMenu(page, open, 'Absagen');
			await page.locator('vaadin-dialog.sprechtag-absagen-dialog').getByRole('button', { name: 'Absagen' }).click();
		}
		await toolkit.settle(page);
	}
}

/** A date as `TT.MM.JJJJ`, the way the date field lets it be typed. */
function asInput(date) {
	const twoDigits = (number) => String(number).padStart(2, '0');
	return `${twoDigits(date.getDate())}.${twoDigits(date.getMonth() + 1)}.${date.getFullYear()}`;
}

/** Fills a field of the form and leaves it, so that the value takes effect. */
export async function setField(input, value) {
	await input.fill(value);
	await input.press('Enter');
	await input.blur();
}

/**
 * Creates a veröffentlichter Sprechtag, `inDays` days from today, with Erinnerung and Anmeldefrist
 * in days before it.
 *
 * @returns {Promise<{ id: string, link: string, title: string }>} the id (for `/auswertung/<id>`)
 *   and the Zugangs-Link of the Eltern
 */
export async function createSprechtag(page, toolkit, { title, inDays, erinnerung, anmeldefrist }) {
	const { settle } = toolkit;
	await cleanUp(page, toolkit, title);

	await selectInMenu(page, rowWith(page, TEMPLATE).first(), 'Duplizieren');
	await page.waitForURL(/\/sprechtag\/[0-9a-f-]{36}$/);
	await settle(page);
	const id = page.url().split('/').at(-1);

	const date = new Date();
	date.setDate(date.getDate() + inDays);
	const field = (label) => page.getByLabel(label, { exact: true });
	await setField(field('Titel'), title);
	await setField(field('Datum'), asInput(date));
	await setField(field('Erinnerung (Tage vor dem Sprechtag)'), String(erinnerung));
	await setField(field('Anmeldefrist (Tage vor dem Sprechtag)'), String(anmeldefrist));
	const link = await field('Link für Eltern').inputValue();
	await settle(page);
	await page.getByRole('button', { name: 'Speichern' }).click();
	await page.waitForURL((url) => !url.pathname.startsWith('/sprechtag/'));
	await goToList(page, toolkit);

	await selectInMenu(page, rowWith(page, title).filter({ hasText: 'Entwurf' }), 'Aktiv setzen');
	await rowWith(page, title).filter({ hasText: 'Aktiv' }).waitFor();
	return { id, link, title };
}

/** Absagen of the own Sprechtag — the Absage mail goes out to all who still hold a Buchung. */
export async function absagen(page, toolkit, { title }) {
	await goToList(page, toolkit);
	await selectInMenu(page, rowWith(page, title).filter({ hasText: 'Aktiv' }), 'Absagen');
	await page.locator('vaadin-dialog.sprechtag-absagen-dialog').getByRole('button', { name: 'Absagen' }).click();
	await rowWith(page, title).filter({ hasText: 'Aktiv' }).waitFor({ state: 'detached' });
}

/**
 * Buchen through the Zugangs-Link, the way a Familie does it: Angaben, Klasse, one Termin per
 * Lehrkraft, with a Notiz on request. The i-th Lehrkraft gets its i-th buchbarer Termin — that way
 * no two fall on the same time of day. Comes to a stop on the confirmation page.
 *
 * @param {{ name: string, schueler: string, email: string, klasse: string,
 *   termine: { lehrkraft: string, notiz?: string }[] }} familie
 */
export async function buchenAsFamilie(page, { settle }, link, familie) {
	await page.goto(link, { waitUntil: 'networkidle' });
	await settle(page);
	await fillForm(page, { settle }, familie);
	await page.locator('.elternsprechtag-view__footer vaadin-button').click();
	await page.getByText('Ihre Termine sind gebucht').waitFor();
	await settle(page);
}

/** Fills in the Buchung page, without submitting. */
export async function fillForm(page, { settle }, { name, schueler, email, klasse, termine }) {
	const field = (label) => page.locator(`vaadin-text-field, vaadin-email-field`).filter({ hasText: label }).locator('input');
	await field('Ihr Name').fill(name);
	await field('Name des Kindes').fill(schueler);
	await field('Ihre E-Mail-Adresse').fill(email);
	await field('E-Mail-Adresse wiederholen').fill(email);
	await page.locator('vaadin-select').click();
	await page.locator('vaadin-select-item[role=option]').filter({ hasText: klasse }).last().click();
	await settle(page);

	for (const [i, { lehrkraft, notiz }] of termine.entries()) {
		const entry = page.locator('.elternsprechtag-view__lehrkraft-item').filter({ hasText: lehrkraft });
		await entry.locator('.elternsprechtag-view__lehrkraft').click();
		await settle(page);
		await entry.locator('.elternsprechtag-view__slot:not(.elternsprechtag-view__slot--not-buchbar)').nth(i).click();
		await settle(page);
		if (notiz) {
			await entry.locator('.elternsprechtag-view__notiz-field textarea').fill(notiz);
			await entry.locator('.elternsprechtag-view__notiz-field textarea').blur();
		}
	}
	await page.keyboard.press('Tab');
	await settle(page);
}
