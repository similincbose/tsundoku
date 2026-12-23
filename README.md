# Tsundoku

*Tsundoku* (積ん読) is Japanese for buying books and letting them pile up unread.

A personal reading companion built with Kotlin Multiplatform and Compose Multiplatform, targeting
Android and iOS from one shared UI. Book data comes from [Open Library](https://openlibrary.org);
your library lives on the device.

- **App ID and Kotlin package (Android and iOS):** `app.tsundoku.book.reader`

## Screenshots

<p align="center">
  <img src="docs/screenshots/reading.png" width="19%" alt="Reading tab with books in progress">
  <img src="docs/screenshots/discover.png" width="19%" alt="Discover tab with trending books">
  <img src="docs/screenshots/book.png" width="19%" alt="Book page with shelf and rating">
  <img src="docs/screenshots/library.png" width="19%" alt="Library grid">
  <img src="docs/screenshots/stats.png" width="19%" alt="Reading statistics">
</p>

## Download

Get the Android APK from the [latest release](https://github.com/similincbose/tsundoku/releases/latest)
(Android 7.0 or newer). It is built without the Google Books key and the AI proxy, so Google Books
results and AI suggestions are limited or off. To turn them on, build the app with
[your own keys](#api-keys-and-services).

## What it does

- Discover trending books and browse subjects
- Search by title, author, keyword or ISBN, with paging, or scan a book's barcode
  (Google's code scanner on Android, the camera via AVFoundation on iOS). When Open Library finds
  little, or the search is in a non-Latin script such as Malayalam, Google Books results are added
- Add a book by hand when no catalogue has it, edit it later, and give it your own cover photo
- Choose your edition, so the cover, ISBN and page count match your copy
- "Buy this book" links on every book page: Google Play with the ebook price when it is sold in your
  country, otherwise a search; plus your local Amazon, and Flipkart (India) or Bookshop.org (US, UK)
- "More like this" from a book's genre, and full-screen covers
- Series labels ("Dune #1") where Open Library's editions agree on one
- Import a Goodreads or StoryGraph export: books are matched on Open Library, reviewed, then
  saved with their shelf, rating, notes, dates, owned flag and (from StoryGraph) moods and pace
- Book details: cover, authors, description, publisher, ISBN, pages, subjects, edition count
- A personal library with shelves: Want to Read, Currently Reading, Finished, On Hold, Dropped
- Track reading progress page by page, with a history of every update
- Ratings, private notes, reading history by year, and statistics
- Formats: print, ebook or audiobook; audiobooks track minutes listened, not pages
- Your own tags and content warnings on each book
- Reading streaks, and "Pick one for me" from Want to Read
- Export the library as a CSV (StoryGraph's layout, so it imports back here or into StoryGraph)
- Google Drive backup and restore (Android), into a private app folder in your Drive; cover
  photos you picked travel inside the backup
- AI suggestions, when the proxy is set up: "For you" books on the Reading tab, and suggested
  moods and pace for a book. See [server](server/README.md)
- Usage analytics and crash reports through Firebase, which readers can turn off in Settings → Privacy
- Local-first: the library, progress, history and statistics all work offline

## What Open Library does and does not provide

| Shown | Source |
|---|---|
| Search results | `GET /search.json` (`q`, `title`, `author`, `isbn`, `page`, `limit`, `fields`) |
| Trending | `GET /trending/{daily,weekly,monthly}.json` |
| Subject listings | `GET /subjects/{slug}.json` (`offset`, `limit`) |
| Description, subjects, covers | `GET /works/{id}.json` |
| Author names, first year, typical length | `search.json?q=key:/works/{id}` |
| Publisher, ISBN, exact page count | `GET /books/{edition}.json` for the work's cover edition |
| Covers | `covers.openlibrary.org/b/id/{id}-{S,M,L}.jpg`, or `/b/isbn/{isbn}` |
| Edition picker | `GET /works/{id}/editions.json` (`offset`, `limit`) |
| More like this | `GET /subjects/{slug}.json` for the book's first genre |
| Series label | The `series` field of the first 100 `/works/{id}/editions.json` entries |
| Import matching | `search.json` by `isbn`, then by title and author |
| ISBN not on Open Library | Google Books `GET /books/v1/volumes?q=isbn:{isbn}` names the book, then Open Library is searched by title |
| Books Open Library lacks | Google Books `GET /books/v1/volumes?q=…&printType=books`, on the first page of a search that found fewer than 5 books or used a non-Latin script; opened with `/volumes/{id}`. Covers from `books.google.com/books/content?id=…&fife=w{width}`, only when Google lists one |
| Missing page count or description | Google Books, by the edition's ISBN (`/volumes?q=isbn:` then `/volumes/{id}`); a description may also match by title and author. Shown with a "from Google Books" credit |
| Ebook price and store country | Google Books `GET /books/v1/volumes?q=intitle:… inauthor:…` with `saleInfo`; only an exact title by the same author counts |

There is no recommendation, rating or "popular" endpoint, so the app does not show any. The
subject list on Discover is chosen by the app; the books in each subject come live from the API.

Some catalogue quirks the code handles:

- **Merged works redirect.** `/works/{id}.json` can answer `type: /type/redirect` with a
  `location`; the repository follows up to three in a chain.
- **`description` is a string or `{type, value}`** depending on how it was entered.
- **`number_of_pages` is sometimes a quoted string.** The lenient JSON config accepts both.
- **Edition order is arbitrary.** `/works/{id}/editions.json` can lead with a translation, so
  details use the work's cover edition instead.

Caching (Open Library sends no cache headers, so the app sets its own lifetimes):

| What | Where | Fresh for |
|---|---|---|
| Trending today / this week / this month | Device (`api_cache` table) and memory | 1 h / 6 h / 24 h |
| Subject listings | Device and memory | 24 h |
| Search, book details, editions, series | Memory | 10 min |
| Books in your library | Device (`book` table), refreshed when opened | Always available offline |
| Covers | Coil's disk cache | Coil's default |

When Open Library can't be reached, Discover shows the last saved lists (up to 14 days old)
with a note saying when they were saved. Every request carries a User-Agent, as Open Library
asks of API clients.

## Structure

Compose screen → ViewModel → Repository → local (SQLDelight) / remote (Ktor) source, wired with Koin.

Modules: `composeApp` (the app), `api` (request and response types shared with the server) and
`server` (the Ktor AI proxy, see [server/README.md](server/README.md)).

- `data/remote` – `OpenLibraryApis` and the response DTOs
- `data/local` – SQLDelight mappers and `AppPreference`
- `data/repo` – `BookRepository` (Open Library) and `LibraryRepository` (the personal library)
- `data/models` – app models, status transitions and statistics
- `ui/` – one package per screen, plus `components`, `theme` and `main` (navigation)
- `composeApp/src/commonMain/sqldelight` – schema: `book` (cached metadata), `user_book`
  (personal data, keyed by work id so a book can't be added twice), `reading_progress`

Architecture notes for contributors and AI agents (key namespaces, migrations, covers, backup,
test setup) are in [CLAUDE.md](CLAUDE.md).

## API keys and services

All of these go in `local.properties`, which is git-ignored. The build writes them into a generated
source file. Every one is optional: without it the app still builds, and the feature that needs it
stays off.

```
GOOGLE_BOOKS_API_KEY=your-key
RECOMMEND_PROXY_URL=https://books.example.com
RECOMMEND_PROXY_TOKEN=the-proxy-app-token
```

- **Google Books** (free): create a key in Google Cloud with the Books API enabled. Without it, an
  ISBN that Open Library doesn't know just offers a search by title.
- **AI proxy:** deploy [server](server/README.md). The OpenRouter key
  stays on that server.
- **Firebase** (Analytics and Crashlytics): unlike the keys above, the build needs its two config files,
  `composeApp/google-services.json` and `iosApp/iosApp/GoogleService-Info.plist`, from the Firebase
  console. Both are git-ignored, so add your own. iOS gets the SDK through Swift Package Manager, which Xcode fetches on first open.
- **Google Drive backup:** needs no key, only an Android OAuth client in the same Google Cloud
  project:
  1. Turn on the **Google Drive API**.
  2. Set up the **OAuth consent screen**: External, with yourself as a test user.
  3. Add the scope `.../auth/drive.appdata`.
  4. Create an **OAuth client ID** of type Android, with package `app.tsundoku.book.reader` and the
     SHA-1 of each signing key you install with (debug and release).

  Until those steps are done, Back up now says that Google sign-in isn't set up (code 10).

## Analytics

`analytics/Events.kt` lists every event and the details it can carry. New features add theirs there in the
same change (the steps are in CLAUDE.md). To watch them arrive live in Firebase's DebugView:

```bash
adb shell setprop debug.firebase.analytics.app app.tsundoku.book.reader
```

Ordinary reports take up to a day. A parameter (`source`, `shelf`, `rating`, `book_title`...) shows in
them only after it's registered under Analytics → Custom definitions. Events carry the user property
`build`, so `debug` and `benchmark` installs can be filtered out.

Debug builds send events but no crash reports. To test Crashlytics, install the `benchmark` build.

## Building

Uses JDK 17+. On a Mac without a system Java, point `JAVA_HOME` at Homebrew's
`openjdk@21` (`/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home`).

```bash
./gradlew :composeApp:assembleDebug
```

```bash
./gradlew :composeApp:testDebugUnitTest
```

To check performance on a phone, install the `benchmark` build: release code (R8 on) signed
with the debug key and profileable, so Perfetto can attach. A debug build runs Compose several
times slower than users see it, so don't judge smoothness from it.

```bash
./gradlew :composeApp:installBenchmark
```

For a signed release APK, put the signing key's path and password in `local.properties`. The key's
alias must be `tsundoku`. Keep a copy of the key and password somewhere safe: without them, installed
apps can't be updated.

```
RELEASE_STORE_FILE=/path/to/tsundoku-release.jks
RELEASE_STORE_PASSWORD=...
```

```bash
./gradlew :composeApp:assembleRelease
```

Android won't install it over a debug-signed copy, and uninstalling that copy deletes its library, so
back up first.

For iOS, open `iosApp/iosApp.xcodeproj` in Xcode and run on a simulator or device.

### App icon

The icons come from `logo.png`, a square logo on a flat background. After changing it, rebuild every
Android and iOS size with this command (needs Python with Pillow):

```bash
python3 scripts/make_icons.py logo.png
```

## License

Copyright 2026 Similin C Bose. Licensed under the [Apache License 2.0](LICENSE).
