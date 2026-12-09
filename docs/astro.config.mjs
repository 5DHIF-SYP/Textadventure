// Documentation website (Starlight). See docs/README.md.
import { defineConfig } from 'astro/config';
import starlight from '@astrojs/starlight';
import starlightLinksValidator from 'starlight-links-validator';
import starlightThemeBlack from 'starlight-theme-black';

export default defineConfig({
  telemetry: false,
  integrations: [
    starlight({
      title: 'Answer Key',
      description: 'Technische Dokumentation des Text-Adventures Answer Key',
      defaultLocale: 'root',
      locales: { root: { label: 'Deutsch', lang: 'de-AT' } },
      customCss: [
        '@fontsource-variable/inter',
        '@fontsource-variable/jetbrains-mono',
        './src/styles/brand.css',
      ],
      lastUpdated: false,
      pagination: true,
      components: {
        // light by default, dark only on request
        ThemeProvider: './src/overrides/ThemeProvider.astro',
        ThemeSelect: './src/overrides/ThemeSelect.astro',
      },
      plugins: [starlightThemeBlack({}), starlightLinksValidator()],
      sidebar: [
        { label: 'Start', link: '/' },
        { label: 'Überblick', items: [{ autogenerate: { directory: 'ueberblick' } }] },
        { label: 'Architektur', items: [{ autogenerate: { directory: 'architektur' } }] },
        { label: 'Betrieb', items: [{ autogenerate: { directory: 'betrieb' } }] },
        { label: 'Entwicklung', items: [{ autogenerate: { directory: 'entwicklung' } }] },
        { label: 'Roadmap', link: '/roadmap/' },
        { label: 'Referenz', items: [{ autogenerate: { directory: 'referenz' } }] },
      ],
    }),
  ],
});
