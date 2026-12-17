# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

Tsundoku is a reading tracker: Kotlin Multiplatform + Compose Multiplatform, one shared UI for Android and iOS. App ID and Kotlin package: `app.tsundoku.book.reader`. README.md covers features, the Open Library endpoints used, caching lifetimes and API-key setup; server/README.md covers the AI proxy and its deployment.

## Commands

There is no system Java on the dev Mac. Prefix Gradle with the Homebrew JDK:

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
```

| What | Command |
|---|---|
| All app tests (commonTest + androidUnitTest) | `./gradlew :composeApp:testDebugUnitTest` |
| One class / one test | `./gradlew :composeApp:testDebugUnitTest --tests "app.tsundoku.book.reader.BookRepositoryTest"` (append `.method_name` for one test) |
| Debug APK | `./gradlew :composeApp:assembleDebug` → `composeApp/build/outputs/apk/debug/composeApp-debug.apk` |
| Check iOS code compiles (no simulator needed) | `./gradlew :composeApp:compileKotlinIosSimulatorArm64` |
| Fast Android compile check | `./gradlew :composeApp:compileDebugKotlinAndroid` |
| Release-like build for performance work | `./gradlew :composeApp:installBenchmark` (R8 on, debug-signed, profileable) |
| Server tests / jar | `./gradlew :server:test`, `./gradlew :server:fatJar` |
| App icons from `logo.png` | `python3 scripts/make_icons.py logo.png` |

Test results land in `composeApp/build/test-results/testDebugUnitTest/*.xml`; grep them for `<failure` when `-q` output is terse. Run the iOS compile check after touching `commonMain` APIs or any `expect`/`actual`.

## Device testing

The OnePlus Nord holds the owner's real library (the realme RMX3430 has only test books). Install with `adb install -r` (keeps data), never uninstall, never use **Clear library** or **Restore**, and don't save test books unless asked. Before installing a build that adds a database migration, copy the database off first:

```bash
adb exec-out run-as app.tsundoku.book.reader cat databases/booktracker.db > backup.db
```

## Modules

- `composeApp`: the app. `commonMain` holds almost everything; `androidMain`/`iosMain` hold `actual`s (platform module, file and photo pickers, barcode scanner, Drive sign-in, `CoverFiles`).
- `api`: request/response types shared by the app and the server, so a contract change breaks the build on both sides.
- `server`: Ktor proxy that holds the OpenRouter key (see server/README.md).

## Architecture

Compose screen → ViewModel → repository → SQLDelight (local) / Ktor (remote), wired with Koin (`di/`: `platformModule`, `networkModule`, `dataModule`, `viewModelModule`). ViewModels that take a runtime argument (a work key, a prefill) are registered as `viewModel { params -> Foo(params.get(), get()) }` and obtained with `koinViewModel(key = …) { parametersOf(…) }` in `ui/main/MainScreen.kt`. Navigation is string routes in `BookTrackerRoutes` (`ui/main/BookTrackerNavigation.kt`); route arguments must be URL-safe (query values go through `encodeURLParameter`).

### Book identity: three key namespaces

Every book everywhere (library, routes, backups) is identified by a `workKey` string, and its prefix decides where its data comes from (helpers in `data/models/BookMapper.kt`):

| Prefix | Source | Details loaded by | Editions / series |
|---|---|---|---|
| `OL…W` (bare) | Open Library work | `BookRepository.getDetails` (follows merge redirects) | yes |
| `GB_<volumeId>` | Google Books volume | `BookRepository.getGoogleDetails` | none |
| `MB_<random>` | typed in by the reader | the library only (`BookDetailsViewModel.loadManual`), never the network | none |

Use `isOpenLibraryKey` / `isGoogleBooksKey` / `isManualKey` to gate anything Open Library–specific (edition picker, series lookup, "Open Library" metadata row).

### Remote data (`BookRepository`)

Open Library is primary. Search also asks Google Books (`searchGoogle`) on page 1 when Open Library returns fewer than 5 books or the query has non-Latin letters (Malayalam etc.); Google results are appended, deduplicated by ISBN and normalised title. `fillGaps` fills a missing page count/description from Google afterwards and records the credit in `DataSource` (`isCredited` decides whether the UI shows "from Google Books"). `getStoreInfo` asks Google for the ebook price behind the page's "Buy this book" links; `StoreLinks` builds those, and every shop but Google Play is a title-and-author search (no availability check). Responses are cached in memory for 10 minutes; trending and subject listings are also saved on device via `PageCache` and served stale when offline.

### Local data (`LibraryRepository`, SQLDelight)

- `book` holds catalogue metadata; `user_book` holds the reader's data; `library_entry` is a **view** joining both plus `chosen_edition`, so every library query maps to one row type.
- `refreshMetadata` merges and never erases a known value with a gap; `updateDetails` (manual books' edit form) does clear blanked fields.
- Schema lives in `composeApp/src/commonMain/sqldelight/.../database/*.sq`; migrations are `N.sqm` (N → N+1). With `1.sqm`…`9.sqm` the schema is version 10, so the next migration is `10.sqm`. A migration that changes a column the view uses must `DROP VIEW library_entry` and recreate it (see `9.sqm`). `LibraryRepositoryTest.migration_from_version_1_keeps_every_book_and_rating` migrates 1 → latest; extend it for new columns.
- Adding a `book` column also means: `Book.sq` upsert, `DatabaseMapper`, `LibraryRepository.mergeWithCached`/`writeBook`, and `BackupRepository` (both `export` and `restore`, with a **defaulted** field in the `@Serializable` row so older backups still restore).

### Covers

`CoverUrls.of(coverId, isbn, size, coverUrl)` is the single resolver, in this order: the reader's own photo (`localcover:<file>`), Open Library cover id, Google Books (`coverUrl` + `&fife=w{size}`), then Open Library by ISBN (`default=false` so a miss 404s and the cloth fallback in `BookCover` shows). Google serves an "image not available" picture rather than an error, so a Google `coverUrl` is stored only when the API listed `imageLinks`. Every `BookCover`/`BookTile`/`BookRow` call site passes `coverUrl`.

Loading is in `ui/covers/CoverLoader.kt`. Open Library redirects covers with ids from 8,000,000 twice through archive.org, so `ArchiveCovers` asks archive.org directly (`CoverUrls.archiveUrl`) and falls back to Open Library's address, which stays the cache key. `coverHttpClient` (expect/actual) allows more connections than the engines' defaults. A screen with a long list of books calls `PrefetchCovers`, which saves covers to disk ahead of scrolling; never prefetch ISBN covers, which Open Library limits to 100 in 5 minutes.

Picked photos are JPEGs in app storage (`CoverFiles`, expect/actual; Android needs `CoverFiles.init` from `BaseApp`). Books store the relative `localcover:` form because iOS moves the app container on updates. File access goes through the `CoverStorage` interface (`DeviceCoverStorage` in production) so tests can use an in-memory fake.

### Backup

`BackupRepository` exports the whole library as one JSON document (books, user data, editions, progress, reads, goals, and cover photos as base64 under `covers`). `restore` replaces everything in one transaction. `GoogleDriveApis` writes it to Drive's hidden `appDataFolder` with a resumable upload (simple/multipart uploads cap at 5 MB). The app's `Json` has `ignoreUnknownKeys`, so additive format changes don't need a `FORMAT_VERSION` bump.

### Secrets and build config

`local.properties` (git-ignored) supplies `GOOGLE_BOOKS_API_KEY`, `RECOMMEND_PROXY_URL` and `RECOMMEND_PROXY_TOKEN`. The `generateApiKeys` task in `composeApp/build.gradle.kts` writes them into a generated `ApiKeys` object under `build/generated/apiKeys`; every one is optional and its feature turns off when blank. The OpenRouter key exists only in the server's `.env`.

### Analytics and crash reports

`Analytics` (`analytics/`) is the one interface to Firebase: `FirebaseAnalyticsClient` in Kotlin on Android and in Swift on iOS, passed into `MainViewController`. ViewModels take it as a last constructor parameter defaulting to `NoAnalytics`; those registered by hand in `ViewModelModule` must be given `get()`, or they silently track nothing. Composables use `LocalAnalytics`, and lists wrap their click in `trackedBookClick(source, …)`.

- **Every new feature ships with its analytics, in the same change.** Each new screen, button, link, toggle, filter, sheet, saved form and failure a reader can meet gets logged; when a feature changes or goes, update or remove its events too. The steps:
  1. Add the event to `Events`, and any new detail to `Params` (a `Param` type, so a name typed out as text doesn't compile). Reuse existing params first, as Firebase reports on 50 at most. Put values in `Sources`, `Results`, `Actions` or `Dialogs` rather than typing them out.
  2. Log it where the action happens with `analytics.log(Events.X, Params.Y to value)`, usually in the ViewModel. A new list of books uses `trackedBookClick(Sources.X, …)`; a new route logs its own `screen_view`, named by the start of the route.
  3. A new setting calls `trackSetting`, and also gets a `UserProperties` entry if reports should be grouped by it.
  4. Cover it in `AnalyticsTest` if it's near anything the reader writes.
- **No silent failures.** Never swallow an error with a bare `getOrNull()` or `catch (_: …)`: log an event for what the reader lost, and call `analytics.recordError(Sources.X, error)` unless it's only the connection (`ApiErrorMapper.map(error)` tells them apart). Results handed back from platform code (`TextFileResult.Failed`, `DriveAccess.Unavailable`, …) carry a `cause` for this.
- `recordError` sends an error's type and stack, never its message, which can quote a search, the API key in an address, or saved text. Keep it so in both clients.
- `networkReports` (on the one `HttpClient`) logs every failed or slow request, so lookups needn't log their own; screens still log `load_failed` when the reader sees an error.
- Debug builds send events but never crash reports (each platform's client switches Crashlytics off); test Crashlytics on `benchmark`.
- Crash reports carry the `CrashKeys` (screen, book) and every user property. Open web links with `rememberLinkOpener`: `uriHandler.openUri` alone crashes when no app can open the link.
- Never log what the reader wrote: notes, tags, their own moods and warnings, search text, hand-added titles. Log counts and lengths, and use `bookParams`/`eventParams()` for books, which already hide manual ones. `AnalyticsTest` checks for leaks.
- What's collected is described to readers in Settings → Privacy; keep that text true.

## Threading

`viewModelScope` runs on Main. Repositories take a `CoroutineDispatcher` constructor parameter and do database/disk work inside `withContext(dispatcher)`; anything else that touches files (cover photos) uses `withContext(ioDispatcher)`. Keep dispatchers injectable: tests pass their `StandardTestDispatcher`.

## Performance

- Judge smoothness only on the `benchmark` build (R8, profileable); debug Compose is several times slower.
- `composeApp/src/androidMain/baselineProfiles/baseline-prof.txt` lists the whole app package for ahead-of-time compilation (the app is small; libraries ship their own profiles). To apply it on a sideloaded install: launch once, then `adb shell cmd package bg-dexopt-job app.tsundoku.book.reader` (`cmd package compile -f -m speed-profile` fails on the OnePlus test phone). Check with `adb shell dumpsys package dexopt` → `status=speed-profile`.
- Quick numbers without a trace: cold start `adb shell am start -W -n app.tsundoku.book.reader/.MainActivity` (TotalTime), jank `adb shell dumpsys gfxinfo app.tsundoku.book.reader reset`, scroll with `input swipe`, then `dumpsys gfxinfo …` (the phone runs at 90 Hz, an 11 ms budget). For traces, record with the on-device `perfetto` and query with the android-profiler skill's `trace_processor`.
- Every `item`/`items` in a screen's `LazyColumn` gets a stable `key` and a `contentType`. Sections that appear after loading ("For you", a library entry) otherwise shift later items by index and Compose rebuilds them all.
- `BookCover` sits in every list: keep its animated reads in `graphicsLayer {}` lambdas, store only the load outcome (not every loader state), and don't reintroduce `BoxWithConstraints` there.
- A `graphicsLayer { alpha = … }` on a single image or shape should set `compositingStrategy = CompositingStrategy.ModulateAlpha`; the default renders anything fading through an offscreen buffer (traced as `flush layers` + `shader_compile` on the RenderThread).
- Opening a book page misses about 2 frames on the Nord: its first content frame and Home's teardown when the 220 ms fade ends. Tried and rejected: removing the navigation fade (worse, since all the work lands in visible frames) and composing the page in two steps (no clear gain in an interleaved A/B).
- `dumpsys gfxinfo` percentiles are noisy across a long session (the phone warms up) and count frames presented late behind a miss. Compare versions interleaved (A, B, A) with 8+ samples each, and confirm with the trace's `actual_frame_timeline_slice` (`jank_type` containing "App Deadline Missed").
- Don't use `Modifier.shadow` on covers or other large repeated items: on a low-end GPU (realme RMX3430, 60 Hz) elevation shadows made 64% of Library-grid frames miss. `BookCover` draws its own cheap shadow (`coverShadow`).
- `BaseApp.warmUp` builds the first screen's Koin dependencies (HTTP client, JSON, database, repositories) on a background thread during start-up; first-frame composition on the realme fell from ~64 ms to ~33 ms. Add a dependency there if a new first-screen ViewModel pulls in something heavy.
- Test phones: OnePlus Nord (mid-range, 90 Hz, holds the owner's real library) and realme RMX3430 (low-end, 60 Hz, test data only). Check both: the realme exposes GPU and start-up costs the Nord hides.

## Tests

- `commonTest`: pure logic and `BookRepository` against `FakeOpenLibrary`, a Ktor `MockEngine` that answers by path (`server.on("/search.json", json)`, or by path + query parameter) and records `server.requests`. `server.googleBooks` is a `GoogleBooksApis` on the same engine.
- `androidUnitTest`: anything needing SQLDelight (`testDatabase()` is an in-memory JDBC driver with the real schema), plus ViewModel, backup and recommendation tests. Helpers: `TestClock` (move time with `advanceDays`), `testBook()`.
- Code that would reach `CoverFiles` must be given a fake `CoverStorage`; on the JVM `CoverFiles` is never initialised and fails, sometimes on a background thread where the failure surfaces in the *next* test as `UncaughtExceptionsBeforeTest`.
