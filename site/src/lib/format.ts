/** Formatting shared by the build and the browser; `locale` is a dictionary's `date` (e.g. "fr-FR"). */

export function formatSize(bytes: number, locale: string): string {
  if (!bytes) return '';
  const n = new Intl.NumberFormat(locale, { maximumFractionDigits: 1 }).format(bytes / 1048576);
  const unit = locale.startsWith('uk') ? 'МБ' : locale.startsWith('fr') ? 'Mo' : 'MB';
  return `${n} ${unit}`;
}

export function formatDate(iso: string, locale: string): string {
  const s = new Intl.DateTimeFormat(locale, { day: 'numeric', month: 'long', year: 'numeric' }).format(new Date(iso));
  // French writes the first day of a month as "1er"
  return locale.startsWith('fr') ? s.replace(/^1(?=\s)/, '1er') : s;
}

/** "released {date}" filled in; Italian "il" becomes "l’" before 8 and 11 (l’8 dicembre). */
export function formatReleased(template: string, iso: string, locale: string): string {
  const s = template.replace('{date}', formatDate(iso, locale));
  return locale.startsWith('it') ? s.replace(/\bil (?=(?:8|11)\b)/, 'l’') : s;
}
