// The Tagesplan sheet as an image: the Auswertung delivers a ZIP with one PDF per Lehrkraft. From it
// the sheet of one Lehrkraft is pulled and its first page drawn in the browser with pdf.js — so it
// needs no native canvas in Node, only the Chrome that is running anyway.
import { readFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import { unzipSync } from 'fflate';

/**
 * The PDF of the Lehrkraft from the ZIP of the Tagespläne. The Kürzel stands at the end of the file
 * name (`<asOf>_<Sprechtag>_<Kürzel>.pdf`); if the sheet is missing, the error names what is in the
 * ZIP.
 *
 * @param {Uint8Array} zip
 * @param {string} kuerzel
 * @returns {Uint8Array}
 */
export function sheetFromZip(zip, kuerzel) {
	const files = unzipSync(zip);
	const name = Object.keys(files).find((file) => file.endsWith(`_${kuerzel}.pdf`));
	if (!name) {
		throw new Error(`No sheet *_${kuerzel}.pdf in the ZIP. It contains:\n  ${Object.keys(files).join('\n  ')}`);
	}
	return files[name];
}

/** An origin that never goes to the network: every request to it is answered by the route below. */
const ORIGIN = 'http://tagesplan.invalid';

const PAGE = `<!doctype html>
<meta charset="utf-8">
<style>
	body { margin: 0; padding: 16px; background: #fff; }
	.sheet { display: inline-block; line-height: 0; border: 1px solid #c8c8c8; }
</style>
<div class="sheet"><canvas></canvas></div>
<script type="module">
	import * as pdfjs from './pdf.mjs';
	pdfjs.GlobalWorkerOptions.workerSrc = './pdf.worker.mjs';
	try {
		const pdfDocument = await pdfjs.getDocument({ url: './sheet.pdf' }).promise;
		const page = await pdfDocument.getPage(1);
		// In the layout as large as the sheet in points, drawn in the pixel density of the window.
		const viewport = page.getViewport({ scale: 1 });
		const canvas = document.querySelector('canvas');
		const density = window.devicePixelRatio;
		canvas.width = Math.round(viewport.width * density);
		canvas.height = Math.round(viewport.height * density);
		canvas.style.width = viewport.width + 'px';
		canvas.style.height = viewport.height + 'px';
		await page.render({ canvasContext: canvas.getContext('2d'), viewport: page.getViewport({ scale: density }) }).promise;
		document.body.dataset.state = 'done';
	} catch (error) {
		document.body.dataset.state = 'Error: ' + error;
	}
</script>`;

const PDFJS = (file) => fileURLToPath(import.meta.resolve(`pdfjs-dist/build/${file}`));

/**
 * Draws the first page of the PDF in a page of its own within the context and photographs it as
 * `<name>.png`. If pdf.js fails, the run fails with its message.
 */
export async function captureFirstPage({ context, pdf, photo, name }) {
	const responses = {
		'/sheet.html': { body: PAGE, contentType: 'text/html' },
		'/sheet.pdf': { body: Buffer.from(pdf), contentType: 'application/pdf' },
		'/pdf.mjs': { body: await readFile(PDFJS('pdf.min.mjs')), contentType: 'text/javascript' },
		'/pdf.worker.mjs': { body: await readFile(PDFJS('pdf.worker.min.mjs')), contentType: 'text/javascript' },
	};
	const page = await context.newPage();
	try {
		await page.route(`${ORIGIN}/**`, (route) => {
			const response = responses[new URL(route.request().url()).pathname];
			return response ? route.fulfill({ status: 200, ...response }) : route.fulfill({ status: 404 });
		});
		await page.goto(`${ORIGIN}/sheet.html`);
		const state = await page.waitForFunction(() => document.body.dataset.state, null, { timeout: 15_000 });
		const result = await state.jsonValue();
		if (result !== 'done') throw new Error(`pdf.js could not draw the sheet. ${result}`);
		await photo(page.locator('.sheet'), name);
	} finally {
		await page.close();
	}
}
