// Check rules of the use case page template, against example files in `examples/`. The plugin runs
// here through the same Sätteri compile as in the Astro build, only without Astro around it.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { basename } from 'node:path';
import { markdownToHtml, mdxToJs } from 'satteri';
import { templateCheck } from '../src/template/check.mjs';
import { useCasePageSchema } from '../src/template/schema.mjs';

const AS_USE_CASE_PAGE = new URL('../src/content/docs/anwendungsfaelle/', import.meta.url);
const AS_OTHER_PAGE = new URL('../src/content/docs/einstieg/', import.meta.url);

function build(example, directory = AS_USE_CASE_PAGE) {
	const source = readFileSync(new URL(`examples/${example}`, import.meta.url), 'utf8');
	const options = { mdastPlugins: [templateCheck()], fileURL: new URL(basename(example), directory) };
	return example.endsWith('.mdx') ? mdxToJs(source, options) : markdownToHtml(source, options);
}

function doesNotBuild(example, rule, directory) {
	assert.throws(
		() => build(example, directory),
		(error) => {
			assert.match(error.message, new RegExp(example.replace('.', '\\.')), 'Message names the file');
			assert.match(error.message, rule, 'Message names the violated rule');
			return true;
		},
	);
}

test('a use case page with all sections in the fixed order builds', () => {
	assert.doesNotThrow(() => build('valid.mdx'));
});

test('the real use case page "Einen Sprechtag absagen" keeps to the template', () => {
	assert.doesNotThrow(() => build('../../src/content/docs/anwendungsfaelle/einen-sprechtag-absagen.mdx'));
});

test('a missing required section breaks the build', () => {
	doesNotBuild('missing-required-h2.mdx', /Required section "Was danach passiert" is missing/);
});

test('an unknown H2 breaks the build', () => {
	doesNotBuild('unknown-h2.mdx', /Section "Tipps" is not provided for in the template/);
});

test('a wrong order breaks the build', () => {
	doesNotBuild('wrong-order.mdx', /"Schritte" has to stand before "Was danach passiert"/);
});

test('an empty section breaks the build', () => {
	doesNotBuild('empty-section.mdx', /Section "Regeln" is empty/);
});

test('"Schritte" without <Steps> breaks the build', () => {
	doesNotBuild('steps-section-without-steps.mdx', /"Schritte" needs a <Steps> list/);
});

test('"Wenn …" without an H3 breaks the build', () => {
	doesNotBuild('wenn-without-h3.mdx', /"Wenn …" needs at least one ### heading/);
});

test('an H3 under "Wenn …" that does not start with "…" breaks the build', () => {
	doesNotBuild('wenn-h3-without-ellipsis.mdx', /"Etwas schiefgeht" under "Wenn …" has to start with "…"/);
});

test('an image without alt text breaks the build', () => {
	doesNotBuild('image-without-alt.mdx', /Image "\/dialog\.png" has no alt text/);
});

test('"Screenshot" alone counts as an empty alt text', () => {
	doesNotBuild('image-alt-screenshot.mdx', /Image "\/dialog\.png" has no alt text/);
});

test('the alt text is checked on the whole site, not only on use case pages', () => {
	doesNotBuild('page-with-empty-alt.md', /Image "\/uebersicht\.png" has no alt text/, AS_OTHER_PAGE);
});

test('a data-alt in raw HTML does not count as alt text', () => {
	doesNotBuild('page-with-data-alt.md', /Image "\/dialog\.png" has no alt text/, AS_OTHER_PAGE);
});

test('the line number counts in the file, even if the plugin gets the text without frontmatter', () => {
	const file = new URL('examples/page-with-empty-alt.md', import.meta.url);
	const withoutFrontmatter = readFileSync(file, 'utf8').replace(/^---[\s\S]*?---\r?\n/, '');
	assert.throws(
		() => markdownToHtml(withoutFrontmatter, { mdastPlugins: [templateCheck()], fileURL: file }),
		/Line 7: Image "\/uebersicht\.png"/,
	);
});

test('the section rules apply only to use case pages', () => {
	assert.doesNotThrow(() => build('unknown-h2.mdx', AS_OTHER_PAGE));
});

const factSheet = {
	title: 'Einen Sprechtag absagen',
	description: 'Ein Satz.',
	phase: 'kurz-vor-dem-termin',
	order: 2,
	actor: 'organizer',
	when: 'Kurz vor dem Termin',
	prerequisite: 'Der Sprechtag ist veröffentlicht',
};

function errorsFor(frontmatter) {
	const result = useCasePageSchema.safeParse(frontmatter);
	assert.equal(result.success, false);
	return result.error.issues.map((issue) => `${issue.path.join('.')}: ${issue.message}`).join('\n');
}

test('a complete fact sheet is valid, the duration is optional', () => {
	assert.equal(useCasePageSchema.safeParse(factSheet).success, true);
	assert.equal(useCasePageSchema.safeParse({ ...factSheet, duration: 'unter einer Minute' }).success, true);
});

test('a missing required field is invalid', () => {
	const { prerequisite, ...without } = factSheet;
	assert.match(errorsFor(without), /prerequisite: Required field of the fact sheet is missing/);
});

test('an unknown phase is invalid and names the allowed ones', () => {
	assert.match(errorsFor({ ...factSheet, phase: 'irgendwann' }), /phase: .*vorbereiten, buchungsphase, kurz-vor-dem-termin, am-tag, danach/);
});

test('an unknown actor is invalid', () => {
	assert.match(errorsFor({ ...factSheet, actor: 'eltern' }), /actor: .*organizer, lehrkraft/);
});
