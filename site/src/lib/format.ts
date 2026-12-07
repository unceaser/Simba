/** Formatting shared by the build and the browser. */

export function formatSize(bytes: number, lang: 'en' | 'uk'): string {
  if (!bytes) return '';
  const mb = bytes / 1048576;
  const n = new Intl.NumberFormat(lang === 'uk' ? 'uk-UA' : 'en-GB', { maximumFractionDigits: 1 }).format(mb);
  return lang === 'uk' ? `${n} МБ` : `${n} MB`;
}

export function formatDate(iso: string, locale: string): string {
  return new Intl.DateTimeFormat(locale, { day: 'numeric', month: 'long', year: 'numeric' }).format(new Date(iso));
}
