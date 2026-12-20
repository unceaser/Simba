import type { APIRoute } from 'astro';
import { languages, localePath, type Lang } from '../i18n/ui';

// Share canonical paths with Base.astro, including the GitHub Pages base path.
export const GET: APIRoute = ({ site }) => {
  if (!site) throw new Error('Set site in astro.config.mjs to generate sitemap.xml');

  const entries = (Object.keys(languages) as Lang[]).map((lang) => {
    const href = new URL(localePath(lang), site).href.replaceAll('&', '&amp;');
    return `  <url><loc>${href}</loc></url>`;
  });
  const xml = `<?xml version="1.0" encoding="UTF-8"?>
<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">
${entries.join('\n')}
</urlset>
`;
  return new Response(xml, { headers: { 'Content-Type': 'application/xml; charset=utf-8' } });
};
