export type ThemeChoice = 'auto' | 'light' | 'dark';
export type Palette = 'cabernet' | 'mocha' | 'graphite' | 'amoled';

interface SimbaTheme {
  readonly theme: ThemeChoice;
  readonly palette: Palette;
  readonly mode: 'light' | 'dark';
  set(next: { theme?: ThemeChoice; palette?: Palette }): void;
}

declare global {
  interface Window {
    /** Defined by the inline script in the page head (see Base.astro). */
    simba: SimbaTheme;
  }
}

const darkQuery = matchMedia('(prefers-color-scheme: dark)');
const reducedMotion = matchMedia('(prefers-reduced-motion: reduce)');

function resolve(theme: ThemeChoice): 'light' | 'dark' {
  return theme === 'auto' ? (darkQuery.matches ? 'dark' : 'light') : theme;
}

/** Starts loading the screenshots of the other theme, so they are ready when the page switches. */
let warmed = false;
export function warmOtherTheme() {
  if (warmed) return;
  warmed = true;
  const hidden = document.querySelectorAll<HTMLImageElement>('.pic--light img, .pic--dark img');
  for (const img of hidden) {
    if (img.checkVisibility()) continue;
    const r = img.closest('.phone')?.getBoundingClientRect();
    if (r && r.bottom > -innerHeight && r.top < innerHeight * 2) img.loading = 'eager';
  }
}

/**
 * Applies a theme or palette. When something visible changes, the new look spreads as a circle
 * from the control that was used (a same-document view transition).
 */
export function switchTheme(next: { theme?: ThemeChoice; palette?: Palette }, from?: Element) {
  const s = window.simba;
  const nextMode = resolve(next.theme ?? s.theme);
  const nextLook = nextMode === 'dark' ? `dark/${next.palette ?? s.palette}` : 'light';
  const curLook = s.mode === 'dark' ? `dark/${s.palette}` : 'light';
  const apply = () => s.set(next);

  if (nextLook === curLook || !from || !document.startViewTransition || reducedMotion.matches) {
    apply();
    return;
  }
  warmOtherTheme();
  const box = from.getBoundingClientRect();
  const x = box.left + box.width / 2;
  const y = box.top + box.height / 2;
  const radius = Math.hypot(Math.max(x, innerWidth - x), Math.max(y, innerHeight - y));
  const root = document.documentElement;
  root.classList.add('vt-theme');
  const t = document.startViewTransition(apply);
  t.ready
    .then(() => {
      root.animate(
        { clipPath: [`circle(0px at ${x}px ${y}px)`, `circle(${radius}px at ${x}px ${y}px)`] },
        { duration: 700, easing: 'cubic-bezier(.2, .8, .2, 1)', pseudoElement: '::view-transition-new(root)' },
      );
    })
    .catch(() => {});
  t.finished.finally(() => root.classList.remove('vt-theme'));
}
