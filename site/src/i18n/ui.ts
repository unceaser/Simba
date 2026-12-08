import en, { type Dict } from './en';
import uk from './uk';
import de from './de';
import es from './es';
import it from './it';
import fr from './fr';

/** The site speaks the same languages as the app; each name is written in its own language. */
export const languages = {
  en: 'English',
  uk: 'Українська',
  de: 'Deutsch',
  es: 'Español',
  it: 'Italiano',
  fr: 'Français',
} as const;
export type Lang = keyof typeof languages;
export type { Dict };

export const ui: Record<Lang, Dict> = { en, uk, de, es, it, fr };

/** Path of the same page in another language, e.g. "/Simba/uk/". */
export function localePath(lang: Lang, base = import.meta.env.BASE_URL): string {
  const root = base.endsWith('/') ? base : `${base}/`;
  return lang === 'en' ? root : `${root}${lang}/`;
}

export const fill = (s: string, vars: Record<string, string>) => s.replace(/\{(\w+)\}/g, (_, k) => vars[k] ?? '');
