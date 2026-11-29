import { defineCollection } from 'astro:content';
import { glob } from 'astro/loaders';
import { docsLoader } from '@astrojs/starlight/loaders';
import { docsSchema } from '@astrojs/starlight/schema';
import { useCasePageSchema } from './template/schema.mjs';

export const collections = {
	docs: defineCollection({ loader: docsLoader(), schema: docsSchema() }),
	// The same files as in `docs`, only the use case pages and with their fact sheet: `docs` renders
	// them, this collection checks the frontmatter and delivers it to catalog and fact sheet.
	anwendungsfaelle: defineCollection({
		loader: glob({ base: './src/content/docs/anwendungsfaelle', pattern: ['*.{md,mdx}', '!index.*'] }),
		schema: useCasePageSchema,
	}),
};
