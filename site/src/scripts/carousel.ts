/**
 * On phones the rows of screenshots ([data-carousel]) scroll sideways. This makes them loop:
 * the first screenshot comes again after the last one, so swiping one way is enough to see them all.
 *
 * The row gets copies of its screenshots on each side. When a swipe comes to rest on a copy,
 * the row jumps to the same screenshot among the originals, which looks identical.
 * Dots under the row show which screenshot is in the middle; tapping a dot scrolls to it.
 */

const narrow = matchMedia('(width < 720px)');
const calm = matchMedia('(prefers-reduced-motion: reduce)');

export function loopCarousels() {
  const rows = [...document.querySelectorAll<HTMLElement>('[data-carousel]')];
  const live = new Map<HTMLElement, () => void>();
  const sync = () => {
    for (const row of rows) {
      const undo = live.get(row);
      if (narrow.matches && !undo) {
        live.set(row, loop(row));
      } else if (!narrow.matches && undo) {
        undo();
        live.delete(row);
      }
    }
  };
  sync();
  narrow.addEventListener('change', sync);
}

/** Turns one row into a loop and starts it at its middle screenshot; returns what puts the row back. */
function loop(row: HTMLElement): () => void {
  const originals = [...row.children] as HTMLElement[];
  const n = originals.length;
  // Quick swipes one after another leave no pause to jump back, so each side gets room for ten of them
  const sets = Math.ceil(10 / n);
  const copies = () =>
    Array.from({ length: sets }, () =>
      originals.map((el) => {
        const copy = el.cloneNode(true) as HTMLElement;
        copy.dataset.copy = '';
        // Screen readers and the keyboard get only the originals; a tap still opens the screenshot
        copy.setAttribute('aria-hidden', 'true');
        for (const b of copy.querySelectorAll<HTMLElement>('button, a')) b.tabIndex = -1;
        return copy;
      }),
    ).flat();
  row.prepend(...copies());
  row.append(...copies());
  // Whole sets of copies before and after the originals: item k shows screenshot k % n
  const items = [...row.children] as HTMLElement[];
  const first = sets * n;

  const dots = document.createElement('div');
  dots.className = 'carousel-dots';
  dots.setAttribute('aria-hidden', 'true');
  dots.append(...originals.map(() => document.createElement('span')));
  row.after(dots);

  const middle = (el: Element) => {
    const r = el.getBoundingClientRect();
    return r.left + r.width / 2;
  };
  /** The item closest to the middle of the row. */
  const nearest = () => {
    const mid = middle(row);
    let best = 0;
    let gap = Infinity;
    items.forEach((el, k) => {
      const d = Math.abs(middle(el) - mid);
      if (d < gap) {
        gap = d;
        best = k;
      }
    });
    return best;
  };
  const shift = (dx: number, behavior: ScrollBehavior) => row.scrollTo({ left: row.scrollLeft + dx, behavior });

  let current = -1;
  const mark = () => {
    const i = nearest() % n;
    if (i === current) return;
    dots.children[current]?.classList.remove('is-current');
    dots.children[i].classList.add('is-current');
    current = i;
  };

  // At rest on a copy: jump to the same screenshot among the originals, so there is room on both sides again
  const settle = () => {
    const k = nearest();
    if (k < first || k >= first + n) shift(middle(items[first + (k % n)]) - middle(items[k]), 'instant');
  };

  const stop = new AbortController();
  const opts = { passive: true, signal: stop.signal };
  let touching = false;
  let timer = 0;
  let frame = 0;
  // Not every browser has scrollend: a short pause in scroll events means the same
  const rest = () => {
    clearTimeout(timer);
    timer = window.setTimeout(() => touching || settle(), 150);
  };
  row.addEventListener(
    'scroll',
    () => {
      frame ||= requestAnimationFrame(() => {
        frame = 0;
        mark();
      });
      rest();
    },
    opts,
  );
  row.addEventListener('scrollend', () => touching || settle(), opts);
  row.addEventListener('touchstart', () => (touching = true), opts);
  const lift = (e: TouchEvent) => {
    touching = e.touches.length > 0;
    if (!touching) rest();
  };
  row.addEventListener('touchend', lift, opts);
  row.addEventListener('touchcancel', lift, opts);

  dots.addEventListener(
    'click',
    (e) => {
      const i = [...dots.children].indexOf(e.target as Element);
      if (i < 0) return;
      // Of the items with this screenshot, go to the closest one
      const mid = middle(row);
      let dx = Infinity;
      items.forEach((el, k) => {
        const d = middle(el) - mid;
        if (k % n === i && Math.abs(d) < Math.abs(dx)) dx = d;
      });
      shift(dx, calm.matches ? 'instant' : 'smooth');
    },
    { signal: stop.signal },
  );

  // The pictures are lazy: load all of them once the row is close, so a jump never shows an empty screen.
  // Only the pictures of the current theme; after a theme change, those of the new one.
  let near = false;
  const load = () => {
    for (const img of row.querySelectorAll('img')) if (img.checkVisibility()) img.loading = 'eager';
  };
  const watch = new IntersectionObserver(
    ([e]) => {
      if (!e.isIntersecting) return;
      near = true;
      load();
      watch.disconnect();
    },
    { rootMargin: '50% 0px' },
  );
  watch.observe(row);
  addEventListener('simba:theme', () => near && requestAnimationFrame(load), { signal: stop.signal });

  // Start at the middle screenshot, with a neighbour peeking in on each side
  shift(middle(items[first + Math.floor(n / 2)]) - middle(row), 'instant');
  mark();

  return () => {
    stop.abort();
    watch.disconnect();
    clearTimeout(timer);
    cancelAnimationFrame(frame);
    for (const el of items) if (el.dataset.copy !== undefined) el.remove();
    dots.remove();
    row.scrollLeft = 0;
  };
}
