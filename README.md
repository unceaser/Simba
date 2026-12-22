<div align="center">

<img src="docs/images/logo.png" width="128" alt="Simba logo" />

# Simba Reader

**A cozy reader for books, documents and manga on Android**

Books open in Simba's own typographic reader. Manga and manhwa come from the same extension
repositories that [Mihon](https://github.com/mihonapp/mihon) uses.

[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](https://www.android.com/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Version](https://img.shields.io/badge/version-1.7.0-B3202F)](../../releases)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE)

**English** · [Українська](README.uk.md)

[**Simba Reader website**](https://unceaser.github.io/Simba/) · [**Download the latest APK**](../../releases/latest)

</div>

---

## ✨ Highlights

- 📚 **Two shelves, one library.** Books and manga live on separate shelves with their own filters, statistics and "Continue reading" card.
- 🎧 **Browse like a music app.** Group your shelf by authors, genres, series and formats; for manga, also by sources and status.
- 📖 **A real book feel.** Pages curl under your finger like paper, or you can use slide, cover, fade, instant or continuous scroll.
- 🗂️ **Manga from extension repositories.** Add an extension repository by its link, install sources and read online or offline.
- ✨ **Smart catalog.** One button, and Simba sorts your manga into collections and names them itself.
- 🔁 **Backups both ways.** A full Simba backup of everything, or a `.tachibk` for Mihon; restore from either.
- 📲 **Updates from inside the app.** Simba notices new releases on its own and installs them in a couple of taps.
- 📊 **Reading statistics** for books and manga separately: weekly, monthly and yearly charts, hours of the day, a reading calendar and streaks.
- 🐱 **Three living cats** that blink, twitch their ears and meow when you tap them.

## 📖 Books

| | |
|---|---|
| **Formats** | EPUB, FB2, FB2.ZIP, MOBI / AZW / PRC, PDF, DOCX, ODT, RTF, TXT, HTML, CBZ |
| **Import** | Pick files, or add a whole folder with its subfolders. Duplicates are skipped. |
| **Typography** | Precise pagination, language-aware hyphenation, justified text, epigraphs, poems and images |
| **Fonts** | Literata, Noto Serif, Roboto and other system fonts, plus your own TTF/OTF — add a whole family at once (regular, bold, italic) |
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

1. Library → **+** → **Find manga & manhwa** → **Extensions** → **Repositories**
   (or Settings → *My data* → **Repositories**).
2. Paste the link to an extension repository: a GitHub repository or a direct link to its index.
   Simba does not come with any repository; you choose which ones to add.
3. Install extensions for the sites you like. An extension is accepted only if its signature
   matches the repository's key. Anything else needs your explicit trust.
4. Browse **Popular** / **Latest**, search with source filters, search all sources at once,
   or open the site in a WebView to pass a check.

**Reader modes:** webtoon (continuous strip), right-to-left, left-to-right and vertical pages.
It supports pinch and double-tap zoom, volume keys (switched on and off separately from books) and a smooth
move to the next chapter.
In webtoon mode you can turn on **seamless chapters**: the next chapter follows right after the
current one, with a short marker showing where one ends and the next begins.

**Extension settings:** sources that have settings (mirror/domain, language, quality and so on)
show a ⚙ button, just like in Mihon.

**Collections & smart catalog:** your own manga collections, like playlists (title menu ⋮ → Add to collection).
The **Smart catalog** button sorts your library into collections in one tap — by genre and genre pairs,
format (manga / manhwa / manhua), author, reading progress, length, publishing status, source and
language — and names each one, with a note on why the titles belong together. Your own collections stay untouched.
Don't like how it sorted things? The button next to the **Readlists** heading (or a long press on a collection)
deletes several collections at once, or everything the smart catalog made, and you can undo it.

**New chapters:** the ⟳ button at the top of the manga shelf checks every title in your library at once.
Progress shows under the top bar, and at the end Simba tells you how many new chapters it found.
Read marks stay as they were.

**Downloads:** save chapters for offline reading. Downloads keep going in the background after you close the app, with progress in a notification, and pick up where they left off if Android stops Simba.

**Backups:** Settings → *My data* → **Backups**.
- **Simba backup** (`.simba`) holds everything: books with covers, manga library, collections, quotes,
  statistics, settings, repositories and extensions. Downloaded chapters are left out.
- **Backup for Mihon** (`.tachibk`) holds your manga library, read chapters, last pages, reading
  history, reader modes and repositories, so you can open it in Mihon or Tachiyomi forks.
- **Restore** accepts either file. A Simba backup replaces the current data and restarts the app.

When you restore a Mihon / Tachiyomi `.tachibk`, Simba brings over your library, read marks and last pages, reading history (it goes into manga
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

**Updates:** Simba checks [Releases](../../releases) when it starts and once a day while it stays open.
When a new version is out, it offers to update: it downloads the APK, makes sure it is Simba signed with
the same key and hands it to the Android installer. The first time, Android asks you to allow Simba to
install apps. At the very bottom of Settings, under **Updates**, you can check by hand or turn automatic
checks off. Your books, manga and settings stay in place.

## 🛠️ Building from source

```bash
git clone <this repository>
cd Simba
./gradlew assembleRelease   # Windows: gradlew.bat assembleRelease
```

- JDK 17+ (Android Studio's bundled JDK works), Android SDK 35.
- Without a signing setup, the release build is signed with your local debug key, so you can install it right away.
  Such a build won't install over the official Simba (different key); remove that first.
- Optional: after installing via `adb`, precompile the app for a faster start:
  `adb shell cmd package compile -m speed -f com.pylypchuk.simba`
- In-app updates read the latest release of `unceaser/Simba` (`AppUpdater.REPO`). A release needs a tag
  with the version number (`1.5.0` or `v1.5.0`) and the APK attached; its description is shown as "What's new".

**Tech:** Kotlin, Jetpack Compose (Material 3), Coroutines, OkHttp, jsoup, kotlinx.serialization.
Manga extensions are loaded at runtime with a child-first class loader, as in Mihon.

## 🐱 Developers

<p align="center"><img src="docs/images/cats.png" width="460" alt="Simba, Y. Pylypchuk and Derves" /></p>

<p align="center"><b>Y. Pylypchuk</b> &amp; <b>Derves</b></p>

## ⚖️ Credits & licenses

- **Simba** is free software under the [GNU General Public License v3.0](LICENSE) or any later version.
  You may use, change and share it, but versions you share must stay open under the same license.
  Third-party parts keep their own licenses, listed below and in [`NOTICE`](NOTICE).
- **[Mihon](https://github.com/mihonapp/mihon)** / Tachiyomi: Apache License 2.0. Code in the
  `eu.kanade.tachiyomi.*` and `tachiyomi.core.*` packages is adapted from Mihon. The full notice is in
  [`app/src/main/assets/licenses/Mihon-NOTICE.txt`](app/src/main/assets/licenses/Mihon-NOTICE.txt).
- **Literata**: SIL Open Font License 1.1
  ([`Literata-OFL.txt`](app/src/main/assets/licenses/Literata-OFL.txt)).
- Simba is not affiliated with Mihon, Tachiyomi or any extension repository. Simba does not host any content:
  extensions and the sites they load belong to their respective authors.
