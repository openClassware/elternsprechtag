// Selection of the screenshot modules: the runner aborts before it starts a browser if a module has
// no page or a requested slug no module.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { selectModules } from '../screenshots/selection.mjs';

const modules = ['faelle/einen-sprechtag-absagen', 'faelle/eine-buchung-stornieren', 'referenz/welche-e-mails-eltern-bekommen'];
const pages = [
	'anwendungsfaelle/einen-sprechtag-absagen',
	'anwendungsfaelle/eine-buchung-stornieren',
	'anwendungsfaelle/einen-entwurf-loeschen',
	'referenz/welche-e-mails-eltern-bekommen',
	'referenz/glossar',
];

test('without an argument all modules run', () => {
	assert.deepEqual(selectModules({ modules, pages, requested: [] }), modules);
});

test('with a slug only this module runs', () => {
	assert.deepEqual(selectModules({ modules, pages, requested: ['eine-buchung-stornieren'] }), [
		'faelle/eine-buchung-stornieren',
	]);
});

test('a module of the reference is found by its slug', () => {
	assert.deepEqual(selectModules({ modules, pages, requested: ['welche-e-mails-eltern-bekommen'] }), [
		'referenz/welche-e-mails-eltern-bekommen',
	]);
});

test('a page without a module is allowed — it has no images', () => {
	assert.doesNotThrow(() => selectModules({ modules, pages, requested: [] }));
});

test('an orphaned module aborts and names the missing page', () => {
	assert.throws(
		() => selectModules({ modules: [...modules, 'faelle/einen-sprechtag-verlegen'], pages, requested: [] }),
		/faelle\/einen-sprechtag-verlegen\.mjs.*anwendungsfaelle\/einen-sprechtag-verlegen\.mdx/s,
	);
});

test('a module of the reference needs its page in the reference, not among the use cases', () => {
	assert.throws(
		() =>
			selectModules({
				modules: ['referenz/einen-sprechtag-absagen'],
				pages,
				requested: [],
			}),
		/referenz\/einen-sprechtag-absagen\.mjs.*referenz\/einen-sprechtag-absagen\.mdx/s,
	);
});

test('an orphaned module also aborts if only another one is requested', () => {
	assert.throws(
		() =>
			selectModules({
				modules: [...modules, 'faelle/einen-sprechtag-verlegen'],
				pages,
				requested: ['einen-sprechtag-absagen'],
			}),
		/einen-sprechtag-verlegen/,
	);
});

test('a requested slug without a module aborts and names the available ones', () => {
	assert.throws(
		() => selectModules({ modules, pages, requested: ['einen-entwurf-loeschen'] }),
		/einen-entwurf-loeschen.*einen-sprechtag-absagen, eine-buchung-stornieren, welche-e-mails-eltern-bekommen/s,
	);
});
