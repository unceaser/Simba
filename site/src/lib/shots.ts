import type { ImageMetadata } from 'astro';
import type { Lang } from '../i18n/ui';

/** Screenshots made on a separate emulator with demo content (see src/assets/shots/README.md). */
const files = import.meta.glob<{ default: ImageMetadata }>('../assets/shots/*/*.webp', { eager: true });

export type ShotName =
  | 'about-dark' | 'about-light'
  | 'curl-crimson' | 'curl-paper'
  | 'details-dark' | 'details-light'
  | 'grid-dark' | 'grid-light'
  | 'lib-dark' | 'lib-light'
  | 'look-font' | 'look-theme' | 'look-theme-dark'
  | 'manga-dark' | 'manga-light' | 'manga-reader'
  | 'palette-amoled' | 'palette-graphite' | 'palette-mocha'
  | 'quotes' | 'readlists'
  | 'reader-controls' | 'reader-crimson' | 'reader-paper'
  | 'stats-dark' | 'stats-light';

export function shot(lang: Lang, name: ShotName): ImageMetadata {
  const key = `../assets/shots/${lang}/${name}.webp`;
  const mod = files[key];
  if (!mod) throw new Error(`Missing screenshot ${key}`);
  return mod.default;
}
