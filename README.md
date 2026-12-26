<p align="center">
  <img src="docs/assets/zetta-logo.png" width="120" alt="Zetta logo" />
</p>

<h1 align="center">Zetta (ζ)</h1>

<p align="center">
  <strong>A focused manga, manhwa, manhua, and novel reader for Android — powered by MangaBaka metadata and an extensible source engine.</strong>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/platform-Android%208.0%2B-3DDC84?logo=android&logoColor=white" alt="Platform" />
  <img src="https://img.shields.io/badge/Kotlin-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Manga%20%26%20Novel-Only-8E24AA" alt="100% Manga & Novel" />
  <img src="https://img.shields.io/badge/license-UPL-blue" alt="License" />
</p>

---

## Overview

Zetta brings **manga, manhwa, manhua, and novels** into one cohesive Android library. Built on the reading engine of [Dantotsu](https://github.com/itsmechinmoy/Dantotsu), powered by [MangaBaka](https://mangabaka.org/) for metadata, and designed with a restrained liquid glass aesthetic inspired by [NuvioMobile](https://github.com/NuvioMedia/NuvioMobile) — with anime strictly disabled (`FeatureFlags.ANIME_ENABLED = false`).

**Design principles**

- **100% Manga & Novel.** Zero anime UI, extensions, workers, or background services.
- **Content first.** Glass is reserved for floating surfaces. Covers (`2:3`) and reading pages stay crisp.
- **English-first metadata.** Prioritizes English titles globally with romaji/native fallbacks.
- **Offline first.** Progress is written locally first, then synced.
- **Bring your own sources.** No bundled extensions or repositories.
- **Polite & fast.** Parallelized loading, progressive rendering, and TTL caching.

## Highlights

### Home & Discovery
- **Recently Updated Hero Carousel:** Library-only items with actual new chapter releases and `#6BF170` new chapter badge (`isAdult` filtered unless opted in via `PrefName.AdultOnly`).
- **Ranked Trending Carousel:** Large numbered rankings (`1 2 3 ...`) with refined spacing.
- **Continue Reading & Top Rated rows**, plus a floating **`Manga | Manhwa | Novel`** pill above the bottom navigation bar.
- **Consistent `2:3` poster aspect ratio** across Home, Search, Library, and Media Details.

### Search & Library
- Strict separation across **`Manga` (`JP`)**, **`Manhwa` (`KR`)**, **`Manhua` (`CN`)**, and **`Novel`**.
- **Custom user-created Library categories** and **Saved / Cloud** toggle.
- Flexible sorting: **Last Read / Recently Updated**, **A–Z**, **Z–A**, **Score**, **Progress**, and **Date Added**.
- Floating **`ZettaBottomNavBar`** with full `"Library"` label.

### Home Screen Widget
- **`2×3` Liquid Glass widget** supporting both **auto-scroll** and **manual navigation**.
- Per-widget configuration for **content source** (`Continue Reading`, `New Updates`, `Saved Library`, `Trending`) and **scroll interval** (`Off`, `4s`, `6s`, `10s`).

### Reader & Extensions
- Paged (LTR / RTL), vertical webtoon mode, and **overscroll to next chapter** transition.
- Novel reader with adjustable typography and themes.
- Downloads for offline reading and bring-your-own Mihon-compatible manga extensions & novel plugins (including LNReader).

## Tech Stack

| Layer | Choice |
|---|---|
| Language | Kotlin |
| UI | Jetpack Compose (with proven reader XML retained) |
| Metadata | [MangaBaka API](https://mangabaka.org/) (`api.mangabaka.org`, parallel + 12m TTL cache) |
| Source engine | Dantotsu, Mihon-compatible extensions, LNReader plugins |
| CI / Releases | GitHub Actions ([`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml)) |

## Getting Started

### Requirements
- JDK 21 (or Android Studio with compatible JDK)
- Android device or emulator running **Android 8.0 (API 26)** or newer

### Build Locally

```bash
git clone https://github.com/ephmrxl/zetta.git
cd zetta
./gradlew :app:assembleFdroidDebug
```

Prebuilt APKs are also published as regular GitHub Releases via [Actions](.github/workflows/build-apk.yml) (`prerelease: false`, `make_latest: "true"`).

## Documentation

- [`HANDOFF.md`](HANDOFF.md) — Current architecture, implementation state, hard rules, and next steps.
- [`UPSTREAM.md`](UPSTREAM.md) — Fork base commit from Dantotsu.
- [`NOTICE.md`](NOTICE.md) — Third-party attributions.

## Contributing

Issues and pull requests are welcome.

1. Keep each pull request focused.
2. Respect `FeatureFlags.ANIME_ENABLED = false`.
3. Never commit tokens, keystores, or other secrets.
4. Include screenshots for UI changes.

## Disclaimer

This application is a reader and tracker. It does not host, distribute, or bundle any content or third-party extensions. You are responsible for the sources you add and for complying with applicable laws. This project is not affiliated with MangaBaka, Dantotsu, Nuvio, Mihon, or LNReader.

## Credits

- [Dantotsu](https://github.com/itsmechinmoy/Dantotsu) and Saikou, the foundation of the engine
- [MangaBaka](https://mangabaka.org/), for series metadata
- [NuvioMobile](https://github.com/NuvioMedia/NuvioMobile), visual design inspiration
- [Mihon](https://github.com/mihonapp/mihon) and LNReader, for their source ecosystems

## License

Source code is licensed under the **Unabandon Public License (UPL)**, which extends GPLv3 and requires derivative source code to remain public. See [LICENSE.md](LICENSE.md).

MangaBaka's original data is licensed under [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/). Third-party data remains subject to its providers' terms. See [NOTICE.md](NOTICE.md) for full attribution.
