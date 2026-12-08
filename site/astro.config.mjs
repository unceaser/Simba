// @ts-check
import { defineConfig, fontProviders } from 'astro/config';
import sitemap from '@astrojs/sitemap';

// GitHub Pages: https://unceaser.github.io/Simba/
export default defineConfig({
  site: 'https://unceaser.github.io',
  base: '/Simba',
  trailingSlash: 'always',

  // The same languages as the app (src/i18n/ui.ts)
  i18n: {
    locales: ['en', 'uk', 'de', 'es', 'it', 'fr'],
    defaultLocale: 'en',
    routing: { prefixDefaultLocale: false },
  },

  integrations: [
    sitemap({
      i18n: { defaultLocale: 'en', locales: { en: 'en', uk: 'uk', de: 'de', es: 'es', it: 'it', fr: 'fr' } },
    }),
  ],

  // Self-hosted variable fonts with metric-matched fallbacks (no layout shift)
  fonts: [
    {
      provider: fontProviders.fontsource(),
      name: 'Noto Serif',
      cssVariable: '--font-serif',
      weights: ['400 900'],
      styles: ['normal'],
      subsets: ['latin', 'cyrillic'],
      fallbacks: ['Georgia', 'serif'],
    },
    {
      provider: fontProviders.fontsource(),
      name: 'Roboto',
      cssVariable: '--font-sans',
      weights: ['300 800'],
      styles: ['normal'],
      subsets: ['latin', 'cyrillic'],
      fallbacks: ['system-ui', 'sans-serif'],
    },
    {
      // The default font of Simba's reader
      provider: fontProviders.fontsource(),
      name: 'Literata',
      cssVariable: '--font-book',
      weights: ['400', '700'],
      styles: ['normal'],
      subsets: ['latin', 'cyrillic'],
      fallbacks: ['Georgia', 'serif'],
    },
  ],

  image: {
    responsiveStyles: true,
  },

  prefetch: {
    prefetchAll: false,
    defaultStrategy: 'hover',
  },

  build: {
    inlineStylesheets: 'auto',
  },

  devToolbar: { enabled: false },
});
