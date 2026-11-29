// The area Einstieg and the start page. Every card of the start page leads to a page that exists.
// Every "bewusst nein" from `ABDECKUNG.md` stands on *Was die Anwendung kann – und was nicht*, as one
// H3 under "Was sie bewusst nicht kann". Only the number is checked there: the page speaks the
// language of the users, the yardstick that of the glossary — the two are never verbatim the same.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { existsSync, readFileSync } from 'node:fs';

const ABDECKUNG = new URL('../../docs/arc/ABDECKUNG.md', import.meta.url);
const DOCS = new URL('../src/content/docs/', import.meta.url);
const PAGE = new URL('einstieg/was-die-anwendung-kann-und-was-nicht.md', DOCS);
const SECTION = '## Was sie bewusst nicht kann';

/** The rows of the case tables whose column "Stufe" is set to "bewusst nein". */
function bewusstNeinInYardstick() {
	return readFileSync(ABDECKUNG, 'utf8')
		.split('\n')
		.filter((line) => line.startsWith('|'))
		.map((line) => line.split('|').map((cell) => cell.trim()))
		.filter((cells) => cells[4] === 'bewusst nein')
		.map((cells) => cells[1]);
}

/** The H3s between "Was sie bewusst nicht kann" and the next H2. */
function entriesOnPage() {
	const lines = readFileSync(PAGE, 'utf8').split('\n');
	const start = lines.indexOf(SECTION);
	assert.notEqual(start, -1, `The page has no section "${SECTION.slice(3)}"`);
	const rest = lines.slice(start + 1);
	const end = rest.findIndex((line) => line.startsWith('## '));
	return (end === -1 ? rest : rest.slice(0, end)).filter((line) => line.startsWith('### '));
}

test('every card of the start page leads to an existing page', () => {
	const startPage = readFileSync(new URL('index.mdx', DOCS), 'utf8');
	const targets = [...startPage.matchAll(/<LinkCard[^>]*?href="\/([^"]*)\/"/gs)].map((match) => match[1]);
	assert.equal(targets.length, 4, 'The start page has four entry cards, one per group of readers');
	for (const target of targets) {
		const candidates = ['.md', '.mdx', '/index.md', '/index.mdx'].map((extension) => new URL(target + extension, DOCS));
		assert.ok(candidates.some(existsSync), `The card to /${target}/ leads to no page`);
	}
});

test('every "bewusst nein" from ABDECKUNG.md stands on "Was die Anwendung kann – und was nicht"', () => {
	const yardstick = bewusstNeinInYardstick();
	assert.ok(yardstick.length > 0, 'ABDECKUNG.md has no row "bewusst nein" — table format changed?');
	assert.equal(
		entriesOnPage().length,
		yardstick.length,
		`ABDECKUNG.md classifies ${yardstick.length} cases as "bewusst nein":\n  ${yardstick.join('\n  ')}`,
	);
});
