// Fact sheet of a use case page: the frontmatter under `anwendungsfaelle/`. The content collection
// `anwendungsfaelle` checks it in the build, catalog and fact sheet table read it.
import { z } from 'astro/zod';

/** The phases of the school procedure, in the order of the catalog. `id` is at the same time the anchor. */
export const PHASES = [
	{ id: 'vorbereiten', title: 'Vorbereiten & veröffentlichen' },
	{ id: 'buchungsphase', title: 'Buchungsphase' },
	{ id: 'kurz-vor-dem-termin', title: 'Kurz vor dem Termin' },
	{ id: 'am-tag', title: 'Am Tag' },
	{ id: 'danach', title: 'Danach' },
];

/** Exactly one actor per case. The catalog only marks what is not done by the Organizer. */
export const ACTORS = {
	organizer: 'Organisator',
	lehrkraft: 'Lehrkraft',
};

/** If the field is missing, the message says so — otherwise it names what was expected. */
function message(expected) {
	return (issue) => (issue.input === undefined ? 'Required field of the fact sheet is missing' : expected);
}

function text() {
	return z.string({ error: message('has to be text') }).trim().min(1, { error: 'must not be empty' });
}

function oneOf(values) {
	return z.enum(values, { error: message(`has to be one of ${values.join(', ')}`) });
}

export const useCasePageSchema = z.object({
	title: text(),
	/** One sentence: goal and most important consequence. At the same time the text of the catalog card. */
	description: text(),
	phase: oneOf(PHASES.map((phase) => phase.id)),
	/** Order within the phase. */
	order: z.number({ error: message('has to be a number') }).int(),
	actor: oneOf(Object.keys(ACTORS)),
	when: text(),
	prerequisite: text(),
	duration: text().optional(),
});
