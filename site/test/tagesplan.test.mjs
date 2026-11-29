// The sample sheet of the docs comes from the ZIP that the Auswertung downloads: one PDF per
// Lehrkraft, the Kürzel at the end of the file name.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { strToU8, zipSync } from 'fflate';
import { sheetFromZip } from '../screenshots/tagesplan.mjs';

const zip = zipSync({
	'2026-10-02_1437_Herbstsprechtag_BAU.pdf': strToU8('%PDF Bauer'),
	'2026-10-02_1437_Herbstsprechtag_KRA.pdf': strToU8('%PDF Krause'),
});

test('delivers the sheet of the Lehrkraft with the Kürzel', () => {
	assert.equal(new TextDecoder().decode(sheetFromZip(zip, 'KRA')), '%PDF Krause');
});

test('if the sheet is missing, the error names the files in the ZIP', () => {
	assert.throws(() => sheetFromZip(zip, 'WAG'), /_WAG\.pdf.*Herbstsprechtag_BAU\.pdf.*Herbstsprechtag_KRA\.pdf/s);
});

test('a Kürzel matches only at the end of the file name', () => {
	const short = zipSync({ '2026-10-02_1437_KRAnkenhaus_BAU.pdf': strToU8('%PDF') });
	assert.throws(() => sheetFromZip(short, 'KRA'));
});
