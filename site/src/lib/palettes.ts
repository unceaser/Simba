// AppPalette in SettingsRepository.kt, in the same order as the Android picker.
// The three extra light schemes and all surface blends come from Theme.kt.
type Tones = {
  seed: string;
  badge: string;
  light: readonly [string, string, string];
  dark: readonly [string, string, string];
  reader: boolean;
};

const pair = (seed: string, paper: string, ink: string, accent: string, night: string, text: string, highlight: string, badge: string, reader = true): Tones =>
  ({ seed, light: [paper, ink, accent], dark: [night, text, highlight], badge, reader });

export const palettes = {
  matcha: pair('#88B04B', '#EDF3D9', '#29351F', '#41631F', '#192113', '#E4EED4', '#BCD986', '#779E40'),
  emerald: pair('#009473', '#E5F5ED', '#12362E', '#00644F', '#0C211D', '#D9EFE4', '#60DDB3', '#00886D'),
  lagoon: pair('#45B5AA', '#DCF4F5', '#103338', '#00616B', '#09232C', '#D0EDF1', '#61DCE1', '#158C94'),
  blue: pair('#0F4C81', '#E6F1FC', '#152F4B', '#0F4C81', '#101D31', '#DCE9F9', '#89C7FF', '#175E98'),
  peri: pair('#6667AB', '#EFEDFF', '#292747', '#504894', '#1C1932', '#E9E4FF', '#BAB4FF', '#6463AB'),
  amethyst: pair('#5F4B8B', '#F2E8FC', '#332046', '#693696', '#21132F', '#EEE2FA', '#D1A4FF', '#7545A6'),
  orchid: pair('#B163A3', '#FCEAF6', '#41223E', '#843771', '#291627', '#F6DFEF', '#F4AEE0', '#A55394'),
  quartz: pair('#F7CAC9', '#FBE6EA', '#421E2D', '#8C314E', '#301620', '#F7E0E5', '#F7B2BD', '#C56580'),
  cabernet: pair('#BB2649', '#FFF8F6', '#231918', '#B3261E', '#160F10', '#F3E4E2', '#FF6F61', '#B3202F', false),
  tangerine: pair('#DD4124', '#FFECDC', '#432518', '#A13B15', '#2A1913', '#FFE5D6', '#FFAC7C', '#C94E23'),
  amber: pair('#F0C05A', '#FBEBCF', '#382917', '#79480C', '#281B0F', '#F8E8CD', '#F0C05A', '#D38C23'),
  sun: pair('#F5DF4D', '#FFF5CB', '#392F13', '#735400', '#251F10', '#F7EACB', '#F5DF4D', '#E0B923'),
  mocha: pair('#A47864', '#F4E5D8', '#38251B', '#774127', '#15110F', '#F1E6DF', '#F08A70', '#865943', false),
  graphite: pair('#8794A5', '#E6ECF2', '#192430', '#384C63', '#121214', '#ECEBEF', '#FF6F61', '#4D6179', false),
  amoled: pair('#A0A0A0', '#FFFFFF', '#101010', '#000000', '#000000', '#EDEDED', '#FF6F61', '#000000', false),
};

export type Palette = keyof typeof palettes;
export const paletteIds = Object.keys(palettes) as Palette[];
export const modes = ['light', 'dark'] as const;
type Mode = typeof modes[number];

// Android ColorUtils.blendARGB truncates each channel in sRGB.
function mix(a: string, b: string, ratio: number) {
  return '#' + [1, 3, 5].map(i => {
    const channel = (s: string) => parseInt(s.slice(i, i + 2), 16);
    return Math.floor(channel(a) * (1 - ratio) + channel(b) * ratio).toString(16).padStart(2, '0');
  }).join('');
}

export function scheme(id: Palette, mode: Mode) {
  const p = palettes[id];
  const [base, ink, accent] = p[mode];
  const dark = mode === 'dark';
  const surface = (level: number) => dark ? mix(base, ink, level) : mix('#ffffff', base, level);
  const text = (fade: number) => mix(ink, base, fade);
  // The original red light theme and four classic dark themes live in global.css.
  if (id === 'cabernet' || (dark && !p.reader)) return { bg: base };
  const night = id === 'mocha' ? '#271810' : id === 'graphite' ? '#151D28' : p.dark[0];
  return {
    bg: dark ? base : surface(.34),
    'surface-lowest': dark ? mix(base, '#000000', .25) : '#fff',
    'surface-low': surface(dark ? .028 : .55),
    surface: surface(dark ? .052 : .80),
    'surface-high': surface(dark ? .082 : 1),
    'surface-highest': dark ? surface(.12) : text(.95),
    'on-bg': ink, 'on-variant': text(.24), outline: text(.43), 'outline-variant': text(.79),
    primary: accent, 'on-primary': dark ? base : '#fff',
    'primary-container': mix(base, p.seed, dark ? .29 : .34), 'on-primary-container': ink,
    'crimson-1': mix(p.light[2], p.seed, .14),
    'crimson-2': mix(p.light[2], night, .42),
    'crimson-3': mix(night, '#000000', .15),
    'tile-gradient': 'var(--hero-gradient)', 'tab-gradient': 'var(--hero-gradient)',
  };
}

// Generate once at build time. Changing the root attributes updates every section.
const badgeCss = paletteIds.map(id => {
  const center = palettes[id].badge;
  const edge = id === 'cabernet' ? '#7A111B' : mix(center, '#000000', .28);
  return `:root[data-palette="${id}"]{--badge-center:${center};--badge-edge:${edge}}`;
}).join('');

export const paletteCss = badgeCss + paletteIds.flatMap(id => modes.map(mode => {
  const tokens = Object.entries(scheme(id, mode)).map(([key, value]) => `--${key}:${value}`).join(';');
  return `:root[data-palette="${id}"][data-mode="${mode}"]{${tokens}}`;
})).join('');
