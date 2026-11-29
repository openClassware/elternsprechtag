// Reading the mail directory of the app: structure as in `FileBenachrichtigungSender` (An, Betreff,
// empty line, text). The page shows subject and text, not the address.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { newFiles, parseMail, toTextBlock } from '../screenshots/mails.mjs';

const ABSAGE = [
	'An: mueller@example.org',
	'Betreff: Sprechtag „Frühjahr“ am 12. März 2027 abgesagt',
	'',
	'Guten Tag,',
	'',
	'der Sprechtag muss leider abgesagt werden.',
].join('\n');

test('reads Empfänger, subject and text', () => {
	assert.deepEqual(parseMail(ABSAGE), {
		to: 'mueller@example.org',
		subject: 'Sprechtag „Frühjahr“ am 12. März 2027 abgesagt',
		text: 'Guten Tag,\n\nder Sprechtag muss leider abgesagt werden.',
	});
});

test('also reads files with Windows line endings', () => {
	assert.equal(parseMail(ABSAGE.replaceAll('\n', '\r\n')).text, 'Guten Tag,\n\nder Sprechtag muss leider abgesagt werden.');
});

test('a file without a header is an error, not an empty mail', () => {
	assert.throws(() => parseMail('Guten Tag,'), /An:.*Betreff:/s);
});

test('the text block shows subject and text, but no address', () => {
	const block = toTextBlock(parseMail(ABSAGE));
	assert.equal(block, 'Betreff: Sprechtag „Frühjahr“ am 12. März 2027 abgesagt\n\nGuten Tag,\n\nder Sprechtag muss leider abgesagt werden.\n');
	assert.doesNotMatch(block, /mueller@example\.org/);
});

test('new are only finished mails that were not there before, in dispatch order', () => {
	const before = ['0001727000000000-000001.txt'];
	const now = ['0001727000000002-000003.txt', '0001727000000000-000001.txt', '0001727000000001-000002.txt', '0001727000000003-000004.schreibt'];
	assert.deepEqual(newFiles(before, now), ['0001727000000001-000002.txt', '0001727000000002-000003.txt']);
});
