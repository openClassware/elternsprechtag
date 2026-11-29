// Welche E-Mails Eltern bekommen: every mail is triggered at an own Sprechtag and its text picked up
// from the mail directory of the app, not copied by hand. If a text in the app changes, it also
// changes on the page with the next run. One text file is stored per mail, which the page embeds; if
// one is missing, the build aborts.
//
// The Erinnerung comes from the Erinnerung scheduler, not from a click. So that it comes within the
// run, the Sprechtag lies exactly as many days ahead as the Erinnerung goes out before it, and the app
// runs with a beat of seconds instead of once in the morning (ELTERNSPRECHTAG_ERINNERUNG_CRON).
import { toTextBlock } from '../mails.mjs';
import { FAMILIE as MUELLER, OWN_SPRECHTAG, absagen, buchenAsFamilie, createSprechtag, setField } from '../own-sprechtag.mjs';

const FAMILIE = {
	...MUELLER,
	klasse: '8a',
	// Three Lehrkräfte: one Buchung is umgebucht, two Termine become entfallen one after the other —
	// once before and once after the Anmeldeschluss —, and for the Absage one still has to hold after
	// that.
	termine: [
		{ lehrkraft: 'Julia Schmidt', notiz: 'Leseförderung besprechen' },
		{ lehrkraft: 'Stefan Koch' },
		{ lehrkraft: 'Laura Fischer' },
	],
};

export default async function (toolkit) {
	const { page, baseUrl, settle, storeFile, mails } = toolkit;
	const storeMail = async (name, mail) => storeFile(`${name}.txt`, toTextBlock(mail));

	const sprechtag = await createSprechtag(page, toolkit, {
		title: OWN_SPRECHTAG,
		inDays: 2,
		erinnerung: 2,
		anmeldefrist: 1,
	});
	const goToAuswertung = async () => {
		await page.goto(`${baseUrl}/auswertung/${sprechtag.id}`, { waitUntil: 'networkidle' });
		await settle(page);
	};
	const lehrkraft = (name) => page.locator('.auswertung__section').filter({ hasText: name });

	// Buchungsbestätigung and — with the next run of the scheduler — Erinnerung.
	let snapshot = await mails.snapshot();
	await buchenAsFamilie(page, toolkit, sprechtag.link, FAMILIE);
	await storeMail('bestaetigung', await mails.waitFor(snapshot, /^Ihre Termine/));
	await storeMail(
		'erinnerung',
		await mails.waitFor(snapshot, /^Erinnerung/, { timeout: 60_000 }).catch((error) => {
			throw new Error(`${error.message}\nIs the app running with ELTERNSPRECHTAG_ERINNERUNG_CRON='*/5 * * * * *'? See site/README.md.`);
		}),
	);

	// Umbuchen: the same Lehrkraft, another buchbarer Termin.
	await goToAuswertung();
	await lehrkraft('Julia Schmidt').locator('.auswertung__row').filter({ hasText: FAMILIE.schueler }).locator('.auswertung__umbuchen').click();
	const umbuchen = page.locator('vaadin-dialog.umbuchen-dialog');
	await umbuchen.locator('.umbuchen-dialog__selection input').click();
	await page.locator('vaadin-combo-box-item').nth(2).click();
	snapshot = await mails.snapshot();
	await umbuchen.getByRole('button', { name: 'Umbuchen' }).click();
	await storeMail('umbuchung', await mails.waitFor(snapshot, /^Ihre Termine/));

	// Ausfall of a Lehrkraft — while the Anmeldung is running, with the link back into the Buchung …
	await recordAusfall('Stefan Koch', 'ausfall');

	// … and after the Anmeldeschluss without it. The longer Anmeldefrist closes the Anmeldung immediately.
	await page.goto(`${baseUrl}/sprechtag/${sprechtag.id}`, { waitUntil: 'networkidle' });
	await settle(page);
	await setField(page.getByLabel('Anmeldefrist (Tage vor dem Sprechtag)', { exact: true }), '3');
	await settle(page);
	await page.getByRole('button', { name: 'Speichern' }).click();
	await page.waitForURL((url) => !url.pathname.startsWith('/sprechtag/'));
	await recordAusfall('Laura Fischer', 'ausfall-nach-anmeldeschluss');

	// The Absage hits the one Buchung that still holds.
	snapshot = await mails.snapshot();
	await absagen(page, toolkit, sprechtag);
	await storeMail('absage', await mails.waitFor(snapshot, /abgesagt$/));

	async function recordAusfall(name, file) {
		await goToAuswertung();
		await lehrkraft(name).locator('.auswertung__ausfall-button').click();
		const dialog = page.locator('vaadin-dialog.ausfall-dialog');
		await dialog.locator('.ausfall-dialog__row').filter({ hasText: 'gebucht' }).first().locator('vaadin-checkbox').click();
		await settle(page);
		snapshot = await mails.snapshot();
		await dialog.getByRole('button', { name: 'Termine entfallen lassen' }).click();
		await storeMail(file, await mails.waitFor(snapshot, /Termin entfällt$/));
	}
}
