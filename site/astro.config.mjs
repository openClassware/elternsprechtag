// @ts-check
import { defineConfig } from 'astro/config';
import starlight from '@astrojs/starlight';
import starlightLinksValidator from 'starlight-links-validator';
import { satteri } from '@astrojs/markdown-satteri';
import { templateCheck, templateCheckMarkdown } from './src/template/check.mjs';

// Without base path: the site lies on a subdomain of its own.
export default defineConfig({
	site: 'https://docs.openclassware.de',
	// The template of the use case pages and the alt texts of the whole site as a build check: a
	// violation makes the build fail. Starlight attaches its own plugins to the same processor.
	markdown: {
		processor: satteri({ mdastPlugins: [templateCheck()] }),
	},
	integrations: [
		starlight({
			title: 'Elternsprechtag',
			// Only one language, as root locale: no /de/ prefixes in the URLs. `lang` stands as
			// <html lang="de"> in every page, from that Pagefind selects the German stemming
			// ("Lehrkräfte" matches *Lehrkraft*).
			defaultLocale: 'root',
			locales: {
				root: { label: 'Deutsch', lang: 'de' },
			},
			social: [
				{ icon: 'github', label: 'GitHub', href: 'https://github.com/openClassware/elternsprechtag' },
			],
			components: {
				PageTitle: './src/components/PageTitle.astro',
				Footer: './src/components/Footer.astro',
			},
			// The five areas by kind of document, in fixed order. Pages of an area are added by
			// themselves as soon as they lie in its directory.
			sidebar: [
				{ label: 'Einstieg', items: [{ autogenerate: { directory: 'einstieg' } }] },
				{ label: 'Anwendungsfälle', items: [{ autogenerate: { directory: 'anwendungsfaelle' } }] },
				{ label: 'Betrieb', items: [{ autogenerate: { directory: 'betrieb' } }] },
				{ label: 'Datenschutz', items: [{ autogenerate: { directory: 'datenschutz' } }] },
				{ label: 'Referenz', items: [{ autogenerate: { directory: 'referenz' } }] },
			],
			// A dead internal link makes the build fail, locally as in CI.
			plugins: [starlightLinksValidator()],
		}),
		templateCheckMarkdown(),
	],
});
