# Simba website

The home page of Simba at <https://unceaser.github.io/Simba/>, in English (`/Simba/`) and Ukrainian (`/Simba/uk/`).
It is built with [Astro](https://astro.build) and plain CSS. There is no UI framework, and the only JavaScript is a few small scripts: the theme switch, the reader demo, the screenshot viewer and the download card.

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

- `src/i18n/ui.ts`: all the text, in both languages.
- `src/components/`: the sections of the page. `Home.astro` puts them together.
- `src/styles/global.css`: the design tokens, colour themes and layout.
- `src/assets/shots/en|uk/`: the app screenshots. They were made on an emulator with demo content, which is described in the README there.
- `src/lib/release.ts`: the latest release. It is read from the GitHub API at build time and refreshed in the browser.
- `public/`: the favicon, icons, web manifest and the link preview images (`og-en.jpg`, `og-uk.jpg`).

## Publishing

`.github/workflows/pages.yml` builds the site and deploys it to GitHub Pages in three cases:

- on every push to `main` that changes `site/`;
- after each published release, so the download card shows the new version;
- on demand, from the Actions tab.

For this to work, the repository's Pages settings must have **Build and deployment → Source** set to **GitHub Actions**.
