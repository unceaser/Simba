<div align="center">

<img src="docs/images/logo.png" width="128" alt="Simba logo" />

# Simba

**A cozy reader for books, documents and manga on Android**

Books open in Simba's own typographic reader. Manga and manhwa come from the same extension
repositories that [Mihon](https://github.com/mihonapp/mihon) uses.

![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Version](https://img.shields.io/badge/version-1.4.1-B3202F)

**English** · [Українська](README.uk.md)

[**Download the latest APK**](../../releases/latest)

</div>

---

## ✨ Highlights

- 📚 **Two shelves, one library.** Books and manga live on separate shelves with their own filters, statistics and "Continue reading" card.
- 🎧 **Browse like a music app.** Group your shelf by authors, genres, series and formats; for manga, also by sources and status.
- 📖 **A real book feel.** Pages curl under your finger like paper, or you can use slide, cover, fade, instant or continuous scroll.
- 🗂️ **Manga from extension repositories.** Add a repo such as [keiyoushi/extensions](https://github.com/keiyoushi/extensions), install sources and read online or offline.
- 🔁 **Move over from Mihon.** Import a `.tachibk` backup with your library, read chapters, last pages, history and repositories.
- 📊 **Reading statistics** for books and manga separately: weekly, monthly and yearly charts, hours of the day, a reading calendar and streaks.
- 🐱 **Three living cats** that blink, twitch their ears and meow when you tap them.

## 📖 Books

| | |
|---|---|
| **Formats** | EPUB, FB2, FB2.ZIP, MOBI / AZW / PRC, PDF, DOCX, ODT, RTF, TXT, HTML, CBZ |
| **Import** | Pick files, or add a whole folder with its subfolders. Duplicates are skipped. |
| **Typography** | Precise pagination, language-aware hyphenation, justified text, epigraphs, poems and images |
| **Fonts** | Literata, Noto Serif, Roboto and other system fonts, plus your own TTF/OTF |
| **Page turns** | Book curl (follows your finger), slide, cover, fade, instant, or continuous scroll; volume keys |
| **Position** | Every book reopens exactly where you left it, down to the pixel |
| **Quotes** | Select text across pages, save quotes and jump back to the page you came from |
| **Reading lists** | Your own collections, like playlists. Reorder them by drag and drop |
| **Genres & series** | Read from EPUB/FB2 metadata, or set them yourself from the book menu |
| **Sleep timer** | The screen fades and the phone locks when you stop touching it |
| **PDF & comics** | Paged or vertical scrolling, pinch zoom, night mode |

## 🗂️ Manga & manhwa

Simba includes part of the **Mihon** engine: the source API, the networking layer
(OkHttp, Cloudflare handling via WebView, rate limiting) and the extension loader. This means
**the same extensions work in Simba as in Mihon.**

1. Library → **+** → **Find manga & manhwa** → **Extensions** → **Repositories**.
2. Paste a repository link, for example `https://github.com/keiyoushi/extensions`.
   You can also tap the ready-made *keiyoushi/extensions* chip.
3. Install extensions for the sites you like. An extension is accepted only if its signature
   matches the repository's key. Anything else needs your explicit trust.
4. Browse **Popular** / **Latest**, search with source filters, search all sources at once,
   or open the site in a WebView to pass a check.

**Reader modes:** webtoon (continuous strip), right-to-left, left-to-right and vertical pages.
It supports pinch and double-tap zoom, volume keys and a smooth move to the next chapter.

**Extension settings:** sources that have settings (mirror/domain, language, quality and so on)
show a ⚙ button, just like in Mihon.

**Downloads:** save chapters for offline reading. Downloads continue while the app is open.

**Import from Mihon:** Settings → *My data* → **Import from Mihon**, then pick a `.tachibk` file.
Simba brings over your library, read marks and last pages, reading history (it goes into manga
statistics), the reader mode of each title and your extension repositories. Afterwards it offers to
install the missing extensions in one tap. Importing again never overwrites your progress.

> **Note.** Some ROMs block network access for newly installed apps. If the catalog doesn't load, open
> *Settings → Apps → Simba → Mobile data & Wi-Fi* and allow network access.

## 🌍 Languages

English · Українська · Deutsch · Español · Italiano · Français. The app follows your system language by
default; you can change it in Settings.

## 📥 Installation

1. Download `Simba-x.y.z.apk` from [**Releases**](../../releases/latest).
2. Open the file on your phone and allow installing from this source if asked.

Requires **Android 8.0** or newer.

## 🛠️ Building from source

```bash
git clone <this repository>
cd Simba
./gradlew assembleRelease   # Windows: gradlew.bat assembleRelease
```

- JDK 17+ (Android Studio's bundled JDK works), Android SDK 35.
- The release build is signed with the debug key so you can install it right away.
  Use your own key before publishing to a store.
- Optional: after installing via `adb`, precompile the app for a faster start:
  `adb shell cmd package compile -m speed -f com.pylypchuk.simba`
- Optional font: Bookerly is not included (it belongs to Amazon). If you have the right to use it, put
  `bookerly_regular/bold/italic/bold_italic.ttf` into `app/src/main/assets/fonts/` and it will
  appear in the font list.

**Tech:** Kotlin, Jetpack Compose (Material 3), Coroutines, OkHttp, jsoup, kotlinx.serialization.
Manga extensions are loaded at runtime with a child-first class loader, as in Mihon.

## 🐱 Developers

<p align="center"><img src="docs/images/cats.png" width="460" alt="Simba, Y. Pylypchuk and Derves" /></p>

<p align="center"><b>Y. Pylypchuk</b> &amp; <b>Derves</b></p>

## ⚖️ Credits & licenses

- **[Mihon](https://github.com/mihonapp/mihon)** / Tachiyomi: Apache License 2.0. Code in the
  `eu.kanade.tachiyomi.*` and `tachiyomi.core.*` packages is adapted from Mihon. The full notice is in
  [`app/src/main/assets/licenses/Mihon-NOTICE.txt`](app/src/main/assets/licenses/Mihon-NOTICE.txt).
- **Literata**: SIL Open Font License 1.1
  ([`Literata-OFL.txt`](app/src/main/assets/licenses/Literata-OFL.txt)).
- Simba is not affiliated with Mihon, Tachiyomi or keiyoushi. Simba does not host any content:
  extensions and the sites they load belong to their respective authors.
