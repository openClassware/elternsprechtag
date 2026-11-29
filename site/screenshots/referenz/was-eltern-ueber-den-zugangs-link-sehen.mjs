// Was Eltern über den Zugangs-Link sehen: the Buchung page, filled in until just before submitting,
// the confirmation after it and the Hinweisseiten. The Buchung page and the Hinweisseiten come from
// the Sprechtage of the demo seed, whose Zugangs-Links are speaking (`demo-aktiv` …) — nothing is
// submitted there. The confirmation needs a real Buchung, that one is made at an own Sprechtag, which
// is abgesagt at the end.
import { FAMILIE, OWN_SPRECHTAG, absagen, buchenAsFamilie, createSprechtag, fillForm } from '../own-sprechtag.mjs';


export default async function (toolkit) {
	const { page, baseUrl, photo, settle } = toolkit;
	const openZugangsLink = async (token) => {
		await page.goto(`${baseUrl}/elternsprechtag/${token}`, { waitUntil: 'networkidle' });
		await settle(page);
	};

	// The Buchung page: head with date and Anmeldeschluss, then the selected Termine.
	await openZugangsLink('demo-aktiv');
	await photo(page.locator('.elternsprechtag-view__head'), 'kopf');
	await fillForm(page, toolkit, {
		...FAMILIE,
		klasse: '5a',
		termine: [{ lehrkraft: 'Anna Krause', notiz: 'Leseförderung besprechen' }, { lehrkraft: 'Michael Kern' }],
	});
	await photo(page.locator('.elternsprechtag-view__section').nth(1), 'termine');
	await photo(page.locator('.elternsprechtag-view__section').nth(2), 'auswahl');
	await photo(page.locator('.elternsprechtag-view__footer'), 'buchen');

	// The Hinweisseiten, one each per state of the Sprechtag.
	for (const [token, name] of [
		['demo-anmeldung-beendet', 'anmeldung-beendet'],
		['demo-abgeschlossen', 'vorbei'],
		['demo-abgesagt', 'abgesagt'],
	]) {
		await openZugangsLink(token);
		await photo(page.locator('.elternsprechtag-view__card'), name);
	}
	await openZugangsLink('demo-entwurf');
	await photo(page.locator('.elternsprechtag-view__message'), 'nicht-verfuegbar');

	// The confirmation after buchen, at an own Sprechtag.
	const sprechtag = await createSprechtag(page, toolkit, {
		title: OWN_SPRECHTAG,
		inDays: 14,
		erinnerung: 1,
		anmeldefrist: 1,
	});
	await buchenAsFamilie(page, toolkit, sprechtag.link, {
		...FAMILIE,
		klasse: '8a',
		termine: [{ lehrkraft: 'Julia Schmidt' }, { lehrkraft: 'Stefan Koch' }],
	});
	await photo(page.locator('.elternsprechtag-view__card'), 'bestaetigung');
	await absagen(page, toolkit, sprechtag);
}
