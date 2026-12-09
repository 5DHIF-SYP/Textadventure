// Documentation website (Starlight). See docs/README.md.
import { defineConfig } from 'astro/config';
import starlight from '@astrojs/starlight';
import starlightLinksValidator from 'starlight-links-validator';
import starlightThemeNova from 'starlight-theme-nova';
import starlightThemeRapide from 'starlight-theme-rapide';
import starlightThemeBlack from 'starlight-theme-black';

// Design prototype: DOCS_THEME selects one of the candidate themes.
const themes = {
  nova: () => starlightThemeNova(),
  rapide: () => starlightThemeRapide(),
  black: () => starlightThemeBlack({}),
  default: () => null,
};
const theme = (themes[process.env.DOCS_THEME ?? 'nova'] ?? themes.default)();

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
      plugins: [...(theme ? [theme] : []), starlightLinksValidator()],
      sidebar: [
        { label: 'Start', link: '/' },
        {
          label: 'Architektur',
          items: [{ label: 'System und Bausteine', link: '/architektur/system/' }],
        },
        {
          label: 'Referenz',
          items: [
            { label: 'Umsetzungsstand', link: '/referenz/umsetzungsstand/' },
            { label: 'Anforderungen', link: '/referenz/anforderungen/' },
          ],
        },
      ],
    }),
  ],
});
