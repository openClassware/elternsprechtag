// Which screenshot modules a run executes. Pure and without file system, so that it stays checkable
// by plain `node --test`; the runner reads the directories and passes the paths in.

/**
 * Which module directory belongs to which area of the site: `faelle/<slug>.mjs` photographs
 * `anwendungsfaelle/<slug>.mdx`, `referenz/<slug>.mjs` the page of the same name in the reference.
 */
export const AREAS = { faelle: 'anwendungsfaelle', referenz: 'referenz' };

const slug = (path) => path.slice(path.indexOf('/') + 1);
const pageFor = (module) => `${AREAS[module.slice(0, module.indexOf('/'))]}/${slug(module)}`;

/**
 * @param {{ modules: string[], pages: string[], requested: string[] }} input
 *   `modules`: modules as `<directory>/<slug>` (such as `faelle/einen-sprechtag-absagen`),
 *   `pages`: pages as `<area>/<slug>`, `requested`: slugs from the command line (empty = all).
 * @returns {string[]} the modules to execute as `<directory>/<slug>`
 */
export function selectModules({ modules, pages, requested }) {
	// Orphaned modules abort every run, also one for another module: otherwise a renamed or deleted
	// page would only be noticed in the full run in CI.
	const orphaned = modules.filter((module) => !pages.includes(pageFor(module)));
	if (orphaned.length > 0) {
		throw new Error(
			'Orphaned screenshot modules — every module belongs to a page:\n' +
				orphaned
					.map((module) => `  - screenshots/${module}.mjs has no src/content/docs/${pageFor(module)}.mdx`)
					.join('\n'),
		);
	}

	if (requested.length === 0) return modules;
	const unknown = requested.filter((wanted) => !modules.some((module) => slug(module) === wanted));
	if (unknown.length > 0) {
		throw new Error(
			`No screenshot module for ${unknown.join(', ')}. Available: ${modules.map(slug).join(', ') || '(none)'}`,
		);
	}
	return requested.map((wanted) => modules.find((module) => slug(module) === wanted));
}
