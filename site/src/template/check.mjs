// Build check of the template as a Sätteri mdast plugin: a violation makes the build fail, locally as
// in CI. Use case pages under `anwendungsfaelle/` are checked against the fixed sequence of sections,
// on the whole site it checks the alt texts. All violations of a file stand in one message.
import { readdirSync, readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { markdownToHtml } from 'satteri';

/** The allowed H2s of a use case page, verbatim and in fixed order. */
export const SECTIONS = [
	{ title: 'Ist das der richtige Fall?', required: false },
	{ title: 'Schritte', required: true },
	{ title: 'Was danach passiert', required: true },
	{ title: 'Regeln', required: false },
	{ title: 'Wenn …', required: false },
	{ title: 'Wege drumherum', required: false },
	{ title: 'Verwandte Fälle', required: true },
];

const CONTENT_DIRECTORY = 'src/content/docs/';
const USE_CASE_PAGES = `${CONTENT_DIRECTORY}anwendungsfaelle/`;

/** Alt texts that describe nothing and therefore count as empty. */
const MEANINGLESS = new Set(['', 'screenshot', 'bild']);

/** The plugin for `satteri({ mdastPlugins })`: throws per file with all its violations. */
export function templateCheck() {
	return ({ fileURL }) => {
		if (!fileURL) return;
		const path = fileURLToPath(fileURL).replaceAll('\\', '/');
		return {
			name: 'template-check',
			options: { position: true },
			before(root, ctx) {
				const violations = [...checkAltTexts(root)];
				if (isUseCasePage(path)) violations.push(...checkSections(root));
				if (violations.length === 0) return;
				const offset = frontmatterLines(path, ctx.source);
				throw new Error(
					`${displayName(path)} violates the template of the docs site (see site/README.md):\n` +
						violations
							.map((violation) => violation.replace(/^Line (\d+)/, (_, number) => `Line ${Number(number) + offset}`))
							.map((violation) => `  - ${violation}`)
							.join('\n'),
				);
			},
		};
	};
}

/**
 * Checks all `.md` pages itself before every build. In the Astro build the plugin is not enough for
 * that: Starlight's loader already renders `.md` when loading, only reports an error there, and leaves
 * unchanged files out entirely in the next build. `.mdx` runs through the plugin every time.
 */
export function templateCheckMarkdown() {
	let content;
	return {
		name: 'template-check-markdown',
		hooks: {
			'astro:config:setup': ({ config }) => {
				content = new URL('content/docs/', config.srcDir);
			},
			'astro:build:start': () => {
				const messages = [];
				for (const file of readdirSync(content, { recursive: true })) {
					if (!file.endsWith('.md')) continue;
					const fileURL = new URL(file.replaceAll('\\', '/'), content);
					try {
						markdownToHtml(readFileSync(fileURL, 'utf8'), { mdastPlugins: [templateCheck()], fileURL });
					} catch (error) {
						messages.push(error.message);
					}
				}
				if (messages.length > 0) throw new Error(messages.join('\n\n'));
			},
		},
	};
}

/**
 * With `.md` the plugin gets the text without frontmatter. So that the line numbers are right in the
 * file, the lines of the frontmatter are added.
 */
function frontmatterLines(path, source) {
	try {
		const file = readFileSync(path, 'utf8').replaceAll('\r\n', '\n');
		const text = source.replaceAll('\r\n', '\n');
		const core = text.trim();
		const inFile = file.lastIndexOf(core);
		if (!core || inFile < 0) return 0;
		return linesBefore(file, inFile) - linesBefore(text, text.indexOf(core));
	} catch {
		return 0;
	}
}

function linesBefore(text, position) {
	return text.slice(0, position).split('\n').length - 1;
}

function isUseCasePage(path) {
	const position = path.lastIndexOf(USE_CASE_PAGES);
	return position >= 0 && !/^index\.mdx?$/.test(path.slice(position + USE_CASE_PAGES.length));
}

function displayName(path) {
	const position = path.lastIndexOf(CONTENT_DIRECTORY);
	return position >= 0 ? path.slice(position) : path;
}

/** The rules for the sections of a use case page. */
export function checkSections(root) {
	const violations = [];
	const sections = splitAt(root.children, 2);
	let last;

	for (const { heading, content } of sections) {
		if (!heading) continue; // Introduction before the first H2
		const title = textOf(heading);
		const position = SECTIONS.findIndex((section) => section.title === title);
		const location = line(heading);

		if (position < 0) {
			violations.push(
				`${location}Section "${title}" is not provided for in the template. Allowed are only: ` +
					SECTIONS.map((section) => `"${section.title}"`).join(', '),
			);
			continue;
		}
		if (last && position <= last.position) {
			violations.push(`${location}"${title}" has to stand before "${last.title}" (fixed order of the template)`);
		}
		last = { position, title };

		if (content.length === 0) {
			violations.push(`${location}Section "${title}" is empty. An optional section is then omitted entirely`);
			continue;
		}
		if (title === 'Schritte' && !contains(content, isSteps)) {
			violations.push(`${location}"Schritte" needs a <Steps> list`);
		}
		if (title === 'Wenn …') violations.push(...checkWenn(content, location));
	}

	const present = new Set(sections.filter((s) => s.heading).map((s) => textOf(s.heading)));
	for (const { title, required } of SECTIONS) {
		if (required && !present.has(title)) violations.push(`Required section "${title}" is missing`);
	}
	return violations;
}

/** Under "Wenn …" one `### … <condition>` stands per variant, at least one. */
function checkWenn(content, location) {
	const violations = [];
	const cases = splitAt(content, 3).filter((part) => part.heading);
	if (cases.length === 0) {
		violations.push(`${location}"Wenn …" needs at least one ### heading of the form "… <condition>"`);
	}
	for (const node of content) {
		if (node.type === 'heading' && node.depth !== 3) {
			violations.push(`${line(node)}"${textOf(node)}" under "Wenn …" has to be a ### heading`);
		}
	}
	for (const { heading, content: body } of cases) {
		const title = textOf(heading);
		if (!title.startsWith('…')) {
			violations.push(`${line(heading)}"${title}" under "Wenn …" has to start with "…"`);
		}
		if (body.length === 0) violations.push(`${line(heading)}"${title}" under "Wenn …" is empty`);
	}
	return violations;
}

/** Every image of the site has an alt text that describes something. */
export function checkAltTexts(root) {
	const violations = [];
	visit(root, (node) => {
		for (const { source, alt } of imagesIn(node)) {
			if (alt !== undefined && MEANINGLESS.has(alt.trim().toLowerCase())) {
				violations.push(
					`${line(node)}Image "${source}" has no alt text. "Screenshot" or "Bild" alone ` +
						'count as empty — describe what is to be seen',
				);
			}
		}
	});
	return violations;
}

/**
 * The images of a node with their alt text. If the attribute is missing, it is empty (`''`); a JSX
 * expression (`alt={…}`) cannot be evaluated and stays `undefined`.
 */
function imagesIn(node) {
	switch (node.type) {
		case 'image':
		case 'imageReference':
			return [{ source: node.url ?? node.identifier, alt: node.alt ?? '' }];
		case 'mdxJsxFlowElement':
		case 'mdxJsxTextElement': {
			if (!['img', 'Image', 'Picture'].includes(node.name)) return [];
			const attribute = (name) => node.attributes.find((a) => a.type === 'mdxJsxAttribute' && a.name === name);
			const source = attribute('src')?.value;
			const alt = attribute('alt');
			return [
				{
					source: typeof source === 'string' ? source : `{${source?.value ?? ''}}`,
					alt: alt === undefined ? '' : typeof alt.value === 'string' ? alt.value : alt.value == null ? '' : undefined,
				},
			];
		}
		case 'html':
			return [...node.value.matchAll(/<img\b[^>]*>/gi)].map(([tag]) => ({
				// `\s` before it instead of `\b`: otherwise `data-alt=` would match as alt text.
				source: /\ssrc\s*=\s*["']([^"']*)["']/i.exec(tag)?.[1] ?? '',
				alt: /\salt\s*=\s*["']([^"']*)["']/i.exec(tag)?.[1] ?? '',
			}));
		default:
			return [];
	}
}

/** Splits a sequence of nodes at the headings of one level; what stands before has no heading. */
function splitAt(nodes, level) {
	const parts = [{ heading: undefined, content: [] }];
	for (const child of nodes) {
		if (child.type === 'heading' && child.depth === level) parts.push({ heading: child, content: [] });
		else parts.at(-1).content.push(child);
	}
	return parts;
}

function isSteps(node) {
	return node.type === 'mdxJsxFlowElement' && node.name === 'Steps';
}

function contains(nodes, condition) {
	return nodes.some((child) => condition(child) || contains(child.children ?? [], condition));
}

function visit(node, visitor) {
	visitor(node);
	for (const child of node.children ?? []) visit(child, visitor);
}

function textOf(node) {
	if ('value' in node && typeof node.value === 'string') return node.value;
	return (node.children ?? []).map(textOf).join('').trim();
}

function line(node) {
	const number = node.position?.start?.line;
	return number ? `Line ${number}: ` : '';
}
