<p align="center">
  <img src="docs/logo.png" width="128" alt="Pexiov logo">
</p>

<h1 align="center">Pexiov</h1>

<p align="center"><b>An unofficial Android client for pixiv · liquid glass UI · illustrations, manga and novels in one place</b></p>

<p align="center">
  <a href="https://github.com/Rinrroy/Pexiov/releases/latest"><img src="https://img.shields.io/github/v/release/Rinrroy/Pexiov?label=version&color=blue&cacheSeconds=60" alt="version"></a>
  <a href="https://github.com/Rinrroy/Pexiov"><img src="https://img.shields.io/badge/platform-Android%2013%2B-3DDC84" alt="platform"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPL--3.0-blue" alt="license"></a>
  <a href="https://github.com/Rinrroy/Pexiov/releases/latest"><img src="https://img.shields.io/github/release-date/Rinrroy/Pexiov?label=updated&cacheSeconds=60" alt="updated"></a>
  <a href="https://github.com/Rinrroy/Pexiov/releases"><img src="https://img.shields.io/github/downloads/Rinrroy/Pexiov/total?cacheSeconds=60" alt="downloads"></a>
  <a href="https://github.com/Rinrroy/Pexiov/stargazers"><img src="https://img.shields.io/github/stars/Rinrroy/Pexiov?cacheSeconds=60" alt="stars"></a>
</p>

<p align="center">
  <a href="https://github.com/Rinrroy/Pexiov/releases/download/v1.6.137/Pexiov-1.6.137.apk"><b>⬇️ Download Pexiov-1.6.137.apk</b></a>
  &nbsp;·&nbsp; Android 13+
  &nbsp;·&nbsp; <a href="https://github.com/Rinrroy/Pexiov/releases/tag/v1.6.137">Release notes and SHA-256</a>
</p>

<p align="center">
  <a href="README.md">简体中文</a> ｜ <b>English</b> ｜ <a href="README_zh-TW.md">繁體中文</a> ｜ <a href="README_ja.md">日本語</a>
</p>

---

Pexiov is an unofficial Android client for pixiv, written in Kotlin + Jetpack Compose, with a liquid glass UI built on [NexioUI](https://github.com/HaoZai000/NexioUI) and [SoftGlass](https://github.com/HaoZai000/SoftGlass). Browse illustrations, play Ugoira, and follow manga and novel series.

### Highlights

- **Liquid glass UI**: glass navigation bar, progressive blur top bar, morph transitions and predictive back, four surface styles and wallpaper colors, with each of the four home tabs keeping its own top bar state.
- **For you, rankings and search**: personalized recommendations and native pixivision features, daily / weekly / monthly / original rankings plus PixShaft special boards, and search for works, artists and novels with tag combinations, live suggestions, sorting and filters.
- **Stars and bookmarks**: tap a star to save locally and sync to pixiv, hold to change visibility and tags, and customize what tapping the bookmark button does.
- **Reading**: pinch to zoom, original-frame Ugoira playback, horizontal page turns or vertical scrolling for manga, 1–5 column waterfall layouts and adjustable spacing.
- **Series tracking and comments**: series tracking, pixiv cloud novel tracking, and separate illustrations / novels tabs for follows. Read comments right on the detail page, and post comments, replies and stamp stickers or delete your own comments.
- **AI translation**: dual-language novel reading with resumable translation; manga dialogue is translated in place back into speech bubbles, covering horizontal, vertical, joined and irregular bubbles.
- **Native FANBOX pages**: browse FANBOX recommendations and your following feed, search, creator plans and post details in the app, and translate post text.
- **Network and privacy**: direct connections without a proxy (ECH) automatically step aside when a system VPN or proxy is active; anonymous usage stats can be turned off; API keys and tokens are encrypted on device.

### Community ports

- iOS: [Akina114/Pexiov-iOS](https://github.com/Akina114/Pexiov-iOS) (SwiftUI rewrite, separate repo, unsigned IPA)
- HarmonyOS NEXT: [trusts3596-create/Pexiov-ohos](https://github.com/trusts3596-create/Pexiov-ohos) (ArkTS / ArkUI rewrite, debug-signed HAP)
- Windows: [Linglu233/Pexiov-Windows](https://github.com/Linglu233/Pexiov-Windows) (Electron desktop port, portable build)

> Pexiov is independent of pixiv. It uses pixiv’s public web endpoints and app-api. Please respect pixiv’s terms of service and keep request rates reasonable.

## Sign-in

Web sign-in uses the system WebView. If the page won’t load, choose **Sign in with a refresh token** under **Profile**. Only use your own token and keep it private. Until the page finishes loading, the sign-in screen uses the theme background and a progress indicator, so entering or leaving it no longer flashes white. If the sign-in page fails to load or times out, Pexiov shows a message with options to retry or sign in with a Refresh Token.

## Screenshots (some show earlier versions)

<table>
  <tr>
    <td><img src="docs/screenshots/detail-live.webp" width="200" alt="Work detail"></td>
    <td><img src="docs/screenshots/feed.webp" width="200" alt="Feed · following"></td>
    <td><img src="docs/screenshots/novel-reader.webp" width="200" alt="Novel reader"></td>
    <td><img src="docs/screenshots/manga-a.webp" width="200" alt="Manga translation"></td>
    <td><img src="docs/screenshots/home.webp" width="200" alt="For you"></td>
  </tr>
  <tr>
    <td align="center">Work detail</td>
    <td align="center">Feed · following</td>
    <td align="center">Novel reader</td>
    <td align="center">Manga dialogue translation</td>
    <td align="center">For you</td>
  </tr>
</table>

<table>
  <tr>
    <td><img src="docs/screenshots/recommend.webp" width="200" alt="For you"></td>
    <td><img src="docs/screenshots/ranking.webp" width="200" alt="Ranking"></td>
    <td><img src="docs/screenshots/favorites.webp" width="200" alt="Saved"></td>
    <td><img src="docs/screenshots/profile.webp" width="200" alt="Profile"></td>
    <td><img src="docs/screenshots/collections.webp" width="200" alt="Collections"></td>
  </tr>
  <tr>
    <td align="center">For you · pixivision</td>
    <td align="center">Ranking</td>
    <td align="center">Saved</td>
    <td align="center">Profile</td>
    <td align="center">Collections</td>
  </tr>
</table>

<table>
  <tr>
    <td><img src="docs/screenshots/ranking-special.webp" width="200" alt="Special rankings"></td>
    <td><img src="docs/screenshots/search-topic-artists.webp" width="200" alt="Topic artists"></td>
  </tr>
  <tr>
    <td align="center">Special rankings · Consistent artists</td>
    <td align="center">Search · Topic artists</td>
  </tr>
</table>

## Features

### Getting started

On first launch, choose a language, review the privacy notice and set your start page, column count, surface style and network preferences. Tap or hold the practice star without changing your bookmarks. Upgrades skip the guide. Revisit it under **Profile → Settings → Startup & controls → Setup guide**.

Choose **For you, Ranking, Feed** or **Profile** under **Profile → Settings → Startup & controls → Start page**. The change applies on the next launch. Sign in to browse followed artists’ posts in chronological order in **Feed**. **Profile → Following** groups public and private follows and shows previews of each artist’s work.

### App updates

Pexiov checks for stable releases when you open the app or return from the background. Manage automatic checks, pop-ups and background notifications in **Profile → App updates → More → Update settings**. To check manually, use **Profile → App updates**; the update page also includes the changelog for each version.

**Profile → Cache** lists image cache, novel and manga translations, tag translations and update packages separately, with one-tap clear-all or per-category clearing.

Starting with v1.6.85, Pexiov checks the GitHub release page first and falls back to the API if needed. Tap **Download & install** to start the download. After verification, Android asks you to confirm installation. If an older version hits a rate limit, install the APK linked above over your existing app.

### Feedback

**Profile → Feedback** has contact links, GitHub Issues, in-app feedback and the roadmap. In-app feedback accepts bug reports and feature requests; you get a ticket ID and can follow its progress under My feedback. The roadmap page shows public progress on new features and fixes.

### Local stars and pixiv bookmarks

| Action | Result |
| --- | --- |
| Tap a work’s star | Saves it locally first. If signed in, Pexiov also bookmarks it on pixiv. **New bookmarks are public by default.** Existing visibility and tags stay intact. |
| Tap a filled star | Removes only the local star. The pixiv bookmark stays in place. |
| Hold the star | When signed in, choose public or private, edit tags or confirm removal from pixiv. |
| Profile → My likes | Switch between Local, Public and Private. Filter account bookmarks by tag or view untagged works. Retry unconfirmed syncs in Local. |
| Profile → Account → Sync public bookmarks | Refreshes the current account’s local copy of public bookmarks. It never uploads your local collection in bulk. |

The bookmark button at the top right of a work supports tap to bookmark and hold to edit, with glass press highlights and drag rebound.

### Browse, search and mute

- Sign in for personalized recommendations. Browse daily, weekly, monthly and original rankings by date. Choose 1–5 columns and adjust spacing while preserving image proportions. The Ranking tab also has a Special rankings segment with PixShaft’s Love at First Sight, Consistent Artists, Wallpapers, Single Works and Gallery Works boards, each with its own filters (hidden gems, hit rate, phone / desktop and more) and paging.
- Search for works, artists and novels, or open a work by PID. Works are searched by keyword by default; prefix a term with `#` to search a tag, and combine multiple tags like `#cat #girl`. Artwork search supports sorting by popularity or date, a date range, and view/bookmark filters; novel search also supports popularity sort and date sorting with a date range. Signed-in users get live tag suggestions, with local suggestions available when signed out or offline. Search remembers your last sort order and date range. Single-column, waterfall and novel results load more as you approach the bottom, with a retry option on failure. When sorting by popularity, signed-in users refresh their membership status on the first page: members follow the response cursor to load the full popularity results; non-members borrow a shared session from pixshaft.com to keep paging, and fall back to the first 30 popular preview works if the borrow fails. Searching in the Users tab also lists PixShaft’s representative artists for the topic tag, each with up to three sample works and a link to their artist page.
- Hold a trending tag to save it. Tap saved tags to combine search terms. Hold a search history entry to remove it.
- Mute artists, tags or individual works from a work or artist page. Undo mutes under **Profile → Manage mutes**. All accounts on the device share these rules. Separate filters cover R-18, R-18G and AI-generated content. Adult rankings require sign-in and opt-in. The R-18 / R-18G switches also sync to your pixiv account’s web browsing settings (requires in-app web sign-in).
- Read pixivision features in the app. The feature top bar can share the original link. Manga-related tags under **Article tags** are highlighted and marked **Manga feature**; tap one to search it. Collections support tag filters, pull to refresh and pagination. Illustrations in collections open in Pexiov and novels open in a browser.

### Reading, series and translation

- Pinch to zoom. Read manga horizontally or vertically and jump via thumbnails. Tap a Ugoira on its detail page to pause or resume playback. Save it as an animated GIF or download the still cover.
- Export novels as TXT or resume reading from **Profile → History**. **Clearing history also clears novel reading positions.**
- Sign in and open **Chapters and tracking** on a manga or novel page. The series list is stored locally per account. **Profile → Followed series** checks for updates on entry and supports manual refresh. Artist notifications are a separate option.
- **Feed** has an Illustrations / Manga / Novels switch for followed accounts; **Followed series** also lists **pixiv cloud tracking**, which reads novel series you track on your pixiv account (requires in-app web sign-in).
- Illustration and novel detail pages embed the comment section: read comments, expand replies and open the full comment page. After signing in to pixiv in the in-app web view you can post comments, replies and stamp stickers (4 sets, 40 stickers) and delete your own comments.
- **Profile → FANBOX** or a fanbox.cc link opens native FANBOX pages: recommendation and following feeds, search and tags, creator plans and post lists, post details (paid-only posts prompt you to join) and post translation.
- Configure two OpenAI-compatible services and Ollama. Import `prompt-inject.md` or dsh-purge `/override` JSON rules. Resume interrupted translations, identify refusals and retry individual paragraphs. Translation sends the source text to the selected service. API keys are encrypted locally.
- For works detected as manga, the full-screen reader can translate dialogue page by page with AI and place the translated text back into the speech bubbles: horizontal and vertical text, joined and irregular bubbles, plus reversed light text on dark bubbles. Switch between original and translation, retranslate a page, translate all pages, fill missed lines and cache progress per page. Feature articles themselves are not translated; only dialogue inside manga pages is translated.

### Downloads and preferences

- Save the current page or all pages from a work, or select individual pages in the full-screen viewer. **Profile → Download queue** supports pause, resume and individual or batch retries. Pending work resumes when you reopen the app. Clearing completed entries keeps gallery files intact.
- Images go to `Pictures/NexioPixiv` and novels to `Download/NexioPixiv`. Optional type folders and artist, title and page-based image names are available. **Settings → Save settings → Gallery save order** controls the page order of new image saves: the default **Forward** matches the app’s page order, while **Reverse** puts the last page first. Only saves queued afterwards are affected; existing queue entries and GIFs stay unchanged. The order is visible in galleries that show the newest save first; your gallery’s own sort order still applies.
- Open pixiv links and selected text in the app. Switch between Simplified Chinese, Traditional Chinese, English and Japanese. Customize the glass navigation bar, progressive blur, four surface styles and wallpaper colors. Each of the four home tabs keeps its own top bar state, so progressive blur stays stable across switches, refreshes and swipes, while the navigation bar stays in sync with horizontal swipes. Direct connections without a proxy (ECH) live under **Settings → Network** and automatically step aside while a system VPN or proxy is running, resuming once it disconnects.

## Build

```bash
export ANDROID_HOME=/path/to/android-sdk
./gradlew :app:assembleDebug

export PEXIOV_KEYSTORE=/path/to/pexiov.jks
read -rsp "Keystore password: " PEXIOV_STOREPASS
export PEXIOV_STOREPASS
./gradlew :app:assembleRelease
unset PEXIOV_STOREPASS
```

For a signed release, use your own keystore with the alias `pexiov` and matching key and store passwords. APKs signed with a different certificate cannot update an existing installation in place.

This project depends on NexioUI `0.2.2-pexiov1`: official NexioUI 0.2.2 with a local patch, `docs/nexioui-0.2.2-pexiov1.patch` (fixes a misaligned submenu anchor). **That version is not on JitPack**, so before building run `bash tools/build-nexioui-patch.sh` once to publish the patched artifact to `mavenLocal` (it clones upstream 0.2.2 and builds it locally). SoftGlass `0.1.12` is built from this repository's `renderer/` module via `includeBuild("renderer")`, not from JitPack. Library features such as `BottomBar.horizontalItems` are already part of 0.2.2; the detail-page card morph uses the library’s official morph APIs (`rememberMorphTransition` / `MorphOverlayPage` / `LiveMirroredMorphBackdrop` with `morphSourceExclusion`), and predictive back goes through the library’s `rememberNavigationBack` / `NexioNavStack.predictiveBackEnabled` / `LocalNexioPredictiveBackEnabled`.

- AGP 9.5.3 · Kotlin 2.5 · Compose BOM 2026.12.00 · minSdk 33 · compileSdk 37.2
- NexioUI 0.2.2-pexiov1 (mavenLocal, see above), SoftGlass 0.1.12 (this repo's `renderer/`), OkHttp, Gson, Coil, Palette, Miuix, pixiv-premium-session

The borrow and PixShaft data APIs connect directly to upstream (borrow: pixshaft.com, data: open.pixshaft.com); developer credentials are injected at build time from `local.properties` / the `PIXSHAFT_CLIENT_ID` / `PIXSHAFT_CLIENT_SECRET` environment variables and embedded in the app, as agreed with the author. Builds without credentials do not borrow, and non-member popularity search falls back directly to the first 30 popular preview works (upstream limits borrowing to 5 times per device every 5 hours). Note: borrowing a shared session sends your pixiv account UID and search terms to pixshaft.com (this is not anonymous analytics); see section 5 of the in-app privacy policy.

## Checks

```bash
bash tools/check_rules.sh
./gradlew :app:ktlintCheck :app:testDebugUnitTest :app:assembleDebug
```

[`build.yml`](.github/workflows/build.yml) builds a debug APK on pushes to any branch and when a PR is opened, reopened, or updated with new commits. A separate job runs convention checks, ktlint, and unit tests in parallel with the build.

Under **Actions → Build → Run workflow**, choose `debug` or `release` and optionally enter a full commit SHA. Leave it blank to build the selected branch or tag. Branch, PR, and manual builds include the build type and the first eight characters of the commit SHA in the filename, for example `Pexiov-debug-197a803f.apk` or `Pexiov-release-197a803f.apk`.

Manual and tagged release builds use `apksigner` to sign and verify the APK. Actions uploads one signed APK and its R8 mapping file, such as `Pexiov-release-197a803f-mapping.txt`, as separate artifacts. Signing requires the repository secrets `KEYSTORE_BASE64` and `KEYSTORE_PASSWORD`. `KEY_ALIAS` defaults to `pexiov` and `KEY_PASSWORD` defaults to the keystore password.

Pushing a tag starting with `v` or `V` builds a release APK and publishes a GitHub Release with generated notes and the APK attached. For example, `v1.6.135` produces `Pexiov-1.6.135.apk` and `Pexiov-1.6.135-mapping.txt`.

## Credits

| What | Who |
| --- | --- |
| Previous app icon | [Alittlejelly](https://github.com/Alittlejelly) |
| Feature & data-layer reference | [Silorny / Hikari-Pixiv](https://github.com/silorny/Hikari-Pixiv) |
| UI tweaks & landscape | [Sennagi](https://github.com/Sennagi) |
| Community contributions | [suiren0219](https://github.com/suiren0219) / [tanxue0118](https://github.com/tanxue0118) / [SystemTemp](https://github.com/SystemTemp) |
| Setup guide design reference | [NexioSchedule](https://github.com/HaoZai000/NexioSchedule) |
| NexioUI / SoftGlass | [HaoZai000](https://github.com/HaoZai000) |
| Miuix | [Yukonga](https://github.com/compose-miuix-ui/miuix) |
| OkHttp / Gson | [Square](https://github.com/square/okhttp) / Google |
| Coil | [Coil-kt](https://github.com/coil-kt/coil) |

## License

AGPL-3.0, see [LICENSE](LICENSE). Upstream libraries keep their own licenses.
