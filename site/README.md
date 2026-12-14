# Simba website

The home page of Simba at <https://unceaser.github.io/Simba/>, in the same six languages as the app: English (`/Simba/`), Ukrainian (`/Simba/uk/`), German (`/Simba/de/`), Spanish (`/Simba/es/`), Italian (`/Simba/it/`) and French (`/Simba/fr/`).
It is built with [Astro](https://astro.build) and plain CSS. There is no UI framework, and the only JavaScript is a few small scripts: the theme switch, the language choice, the reader demo, the screenshot viewer, the looping rows of screenshots on phones and the download card.

On a first visit, the English page sends the reader to the first of these languages their browser asks for. Once they pick a language with the switch, the site remembers it and stops redirecting.

## Commands

Run these from this folder. They need Node.js 22.23.4 or newer.

| Command           | What it does                                       |
| :---------------- | :------------------------------------------------- |
| `npm ci`          | Installs the dependencies                          |
| `npm run dev`     | Starts the dev server at `localhost:4321/Simba/`   |
| `npm run build`   | Builds the site into `dist/`                       |
| `npm run preview` | Serves the built site                              |
| `npm run check`   | Checks the types                                   |

## Where things are

- `src/i18n/`: all the text, one file per language. `en.ts` sets the shape that the other files follow, so the type check catches a missing key. `ui.ts` lists the languages.
- `src/pages/`: one page per language. Each only renders `Home` with its language.
- `src/components/`: the sections of the page. `Home.astro` puts them together.
- `src/styles/global.css`: the design tokens, colour themes and layout.
- `src/assets/shots/<lang>/` holds the app screenshots. The README there lists the demo content and credits. Missing screenshots fall back to English.
- `src/assets/previews/<lang>/` holds the theme picker images. Each palette has light and dark library screenshots. The browser loads the selected preview when it approaches the viewport.
- `src/lib/release.ts`: the latest release. It is read from the GitHub API at build time and refreshed in the browser.
- `public/`: the favicon, icons, web manifest and the link preview images (`og-<language>.jpg`).

## Adding a language

1. Copy `src/i18n/en.ts` to `src/i18n/<code>.ts`, translate it and pick a public-domain excerpt for the reader demo.
2. Add it to `languages` and `ui` in `src/i18n/ui.ts`.
3. Add `src/pages/<code>/index.astro` (a copy of another language's page) and the code to `i18n` and the sitemap in `astro.config.mjs`.
4. Add hyphenation patterns for it in `src/components/ReaderDemo.astro` (the `hyphen` package).
5. Add `public/og-<code>.jpg`, 1200 × 630.
6. Add localized screenshots in `src/assets/shots/<code>/` and a 540 × 1200 WebP file named `<palette>-<mode>.webp` in `src/assets/previews/<code>/` for each combination in `src/lib/palettes.ts`.

## Publishing

`.github/workflows/pages.yml` builds the site and deploys it to GitHub Pages in three cases:

- on every push to `main` that changes `site/`;
- after each published release, so the download card shows the new version;
- on demand, from the Actions tab.

For this to work, the repository's Pages settings must have **Build and deployment → Source** set to **GitHub Actions**.
