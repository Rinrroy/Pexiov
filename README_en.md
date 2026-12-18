# Pexiov

An unofficial Android client for pixiv with optional direct connections via ECH, rankings, search, bookmarks and collections.
Kotlin + Jetpack Compose, with liquid glass UI built on [NexioUI](https://github.com/HaoZai000/NexioUI) and [SoftGlass](https://github.com/HaoZai000/SoftGlass).

**[English]** ｜ **[简体中文](README.md)** ｜ **[繁體中文](README_zh-TW.md)** ｜ **[日本語](README_ja.md)**

> Badges are generated dynamically; GitHub's image proxy may cache them for a while (minutes to hours) — that is expected.

[![version](https://img.shields.io/github/v/release/Rinrroy/Pexiov?label=version&color=blue&cacheSeconds=60)](https://github.com/Rinrroy/Pexiov/releases/latest)
[![platform](https://img.shields.io/badge/platform-Android%2013%2B-3DDC84)](https://github.com/Rinrroy/Pexiov)
[![license](https://img.shields.io/badge/license-AGPL--3.0-blue)](LICENSE)
[![updated](https://img.shields.io/github/release-date/Rinrroy/Pexiov?label=updated&cacheSeconds=60)](https://github.com/Rinrroy/Pexiov/releases/latest)
[![downloads](https://img.shields.io/github/downloads/Rinrroy/Pexiov/total?cacheSeconds=60)](https://github.com/Rinrroy/Pexiov/releases)
[![stars](https://img.shields.io/github/stars/Rinrroy/Pexiov?cacheSeconds=60)](https://github.com/Rinrroy/Pexiov/stargazers)

> Pexiov is independent of pixiv. It uses pixiv’s public web endpoints and app-api. Please respect pixiv’s terms of service and keep request rates reasonable.

## Connect without a proxy using ECH

On **Android 17 or later**, go to **Profile → Settings → Network** and turn on **Direct connection (ECH)**. This option is off by default. It encrypts the client hello for new pixiv API and image connections. Availability depends on your network. Android 13–16 still support standard connections.

- **Test current network** checks artwork details, rankings, search and image downloads with your current settings. It also checks recommendations when you’re signed in.
- **Test over Wi-Fi only** runs a single anonymous ECH check over Wi-Fi, bypassing the system VPN without changing your settings.
- Web sign-in still uses the system WebView. If the page won’t load, choose **Sign in with a refresh token** under **Profile**. Only use your own token and keep it private.

<p align="center">
  <img src="docs/screenshots/network-ech.jpg" width="280" alt="Network settings and ECH diagnostics in Simplified Chinese">
</p>

<table>
  <tr>
    <td><img src="docs/screenshots/recommend.png" width="200" alt="For you"></td>
    <td><img src="docs/screenshots/ranking.png" width="200" alt="Ranking"></td>
    <td><img src="docs/screenshots/favorites.png" width="200" alt="Saved"></td>
    <td><img src="docs/screenshots/profile.png" width="200" alt="Profile"></td>
    <td><img src="docs/screenshots/collections.png" width="200" alt="Collections"></td>
  </tr>
  <tr>
    <td align="center">For you · pixivision</td>
    <td align="center">Ranking</td>
    <td align="center">Saved</td>
    <td align="center">Profile</td>
    <td align="center">Collections</td>
  </tr>
</table>

## Features

### Home and first launch

- Sign in to browse illustrations, manga and Ugoira posts from artists you follow in **Feed**. Pull to refresh, scroll for older works, visit artists or add favorites. Alerts are optional and controlled separately.
- Choose **Profile → Settings → Appearance → Start page** to select any of the five tabs for the next launch.
- The setup guide covers language, terms, privacy, the start page, grid columns, surface style and ECH. Reopen it under **Settings → Appearance → Setup guide**.

### Browse & read

- **For you** — personalised feed from `v1/illust/recommended`, infinite scroll via `next_url`, de-duplicated
- **pixivision carousel** on top of For you: looping pager, opens the feature article
- **Article reader** — the original HTML is parsed into native headings, paragraphs, quotes, lists, images and links, so site layout changes don't break the content; pixiv links inside open in-app
- **Ranking** — daily / weekly / monthly / original, jump to any date with the calendar
- **Grid** — 1–5 columns, true staggered layout by image ratio, row density compact / standard / relaxed
- **Cards** — full cover with a glass reflection band holding title, artist, bookmark count and rank
- **Detail & viewer** — pinch / double-tap zoom, related works, manga paging or vertical reading, save current or all
- **Artist page** — profile card plus works, follow / unfollow
- **Search** — works / artists / novels, min bookmarks and views filters, sort and date range, open by PID, per-item history delete
- **Novels** — read, save as txt, whole-novel AI translation (OpenAI-compatible endpoints, key stored locally with Keystore)

### Collections & history

- **Collections** (web collections): official recommended tags, pull to refresh, paging; open a collection to see its works, illustrations open in-app, novels open in the browser
- One-tap fallback to the original web page whenever structured data can't be parsed — never a blank screen
- **History** — artworks and artists, newest first, clearable with confirmation

### Bookmarks & downloads

- Local bookmarks, two-way sync with your public pixiv bookmarks once signed in; star directly on grid cards
- Original image saving: probes `img-original`, tries jpg / png / gif and stops on the first hit
- Downloads are sorted by type: illustrations / manga / ugoira into `Pictures/NexioPixiv/<type>`, novels into `Download/NexioPixiv/小说`
- Optional naming: `artist - title - id_pN`

### Alerts & links

- **New works from followed artists** — background polling of the follow timeline, local id diffing, system notification only when something is new (toggleable, needs notification permission); no official push channel is used
- **Link handling** — `pixiv.net`, `touch.pixiv.net`, `pixivision.net`, `pixiv.me`, plus “Open with Pexiov” in the text selection menu and default-app setup
- **Languages** — Simplified Chinese / Traditional Chinese / English / Japanese, applied instantly without recreating the current page
- R-18 / R-18G / AI three-way filtering; R-18 ranking needs login and the switch on

### Visuals

- Liquid glass bottom bar (tuned SoftGlass parameters, jelly-like drag), collapsible large title, progressive blur top bar, stack transitions
- Four material levels: liquid glass / frosted / clear / none; warm Monet color extraction (Android 12+)

## Build

```bash
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew :app:assembleDebug

export PEXIOV_KEYSTORE=/path/to/pexiov.jks
export PEXIOV_STOREPASS=yourpass
./gradlew :app:assembleRelease
```

- AGP 9.5.3 · Kotlin 2.5 · Compose BOM 2026.12.00 · minSdk 33 · compileSdk 37.2
- NexioUI 0.1.11, SoftGlass 0.1.9 (JitPack), OkHttp, Gson, Coil, Palette, Miuix

## Checks

```bash
bash tools/check_rules.sh
./gradlew :app:ktlintCheck :app:testDebugUnitTest
```

## Credits

| What | Who |
| --- | --- |
| App icon | [Alittlejelly](https://github.com/Alittlejelly) |
| Feature & data-layer reference | [Silorny / Hikari-Pixiv](https://github.com/silorny/Hikari-Pixiv) |
| UI tweaks & landscape | [Sennagi](https://github.com/Sennagi) |
| Setup guide design reference | [NexioSchedule](https://github.com/HaoZai000/NexioSchedule) |
| NexioUI / SoftGlass | [HaoZai000](https://github.com/HaoZai000) |
| Miuix | [Yukonga](https://github.com/compose-miuix-ui/miuix) |
| OkHttp / Gson | [Square](https://github.com/square/okhttp) / Google |
| Coil | [Coil-kt](https://github.com/coil-kt/coil) |

## License

AGPL-3.0, see [LICENSE](LICENSE). Upstream libraries keep their own licenses.
