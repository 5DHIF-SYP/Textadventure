import project from './project.json' with { type: 'json' };
// Documentation website (Starlight). See docs/README.md.
import { defineConfig } from 'astro/config';
import starlight from '@astrojs/starlight';
import starlightLinksValidator from 'starlight-links-validator';
import starlightThemeBlack from 'starlight-theme-black';

export default defineConfig({
  telemetry: false,
  integrations: [
    starlight({
      title: project.name,
      description: `Technische Dokumentation des Text-Adventures ${project.name}`,
      defaultLocale: 'root',
      locales: { root: { label: 'Deutsch', lang: 'de-AT' } },
      customCss: [
        '@fontsource-variable/inter',
        '@fontsource-variable/jetbrains-mono',
        './src/styles/brand.css',
      ],
      // start page title from project.json
      routeMiddleware: './src/routeData.ts',
      lastUpdated: false,
      pagination: true,
      components: {
        // light by default, dark only on request
        ThemeProvider: './src/overrides/ThemeProvider.astro',
        ThemeSelect: './src/overrides/ThemeSelect.astro',
        // collapsible mobile menu
        SiteTitle: './src/overrides/SiteTitle.astro',
        // start page hero aligned with the content
        Hero: './src/overrides/Hero.astro',
      },
      plugins: [starlightThemeBlack({
          // no "Open in ChatGPT/Claude/v0/Scira" links: the site is internal
          docs: { showMarkdownActions: { agents: { chatgpt: false, v0: false, claude: false, scira: false } } },
          // groups fold away; only the one with the current page is open
          sidebar: { useDropdowns: true },
        }), starlightLinksValidator()],
      sidebar: [
        { label: 'Start', link: '/' },
        { label: 'Überblick', collapsed: true, items: [{ autogenerate: { directory: 'ueberblick' } }] },
        { label: 'Architektur', collapsed: true, items: [{ autogenerate: { directory: 'architektur' } }] },
        { label: 'Betrieb', collapsed: true, items: [{ autogenerate: { directory: 'betrieb' } }] },
        { label: 'Entwicklung', collapsed: true, items: [{ autogenerate: { directory: 'entwicklung' } }] },
        { label: 'Roadmap', link: '/roadmap/' },
        { label: 'Referenz', collapsed: true, items: [{ autogenerate: { directory: 'referenz' } }] },
      ],
    }),
  ],
});
