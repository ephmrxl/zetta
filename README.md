<p align="center">
  <img src="docs/assets/zetta-logo.png" width="120" alt="Zetta logo" />
</p>

<h1 align="center">Zetta</h1>

<p align="center">
  <em>Built on Dantotsu for Manga and Novel only — a modern Android reader with a liquid-glass UI.</em>
</p>

<p align="center">
  <a href="https://github.com/ephmrxl/zetta/releases/latest">
    <img src="https://img.shields.io/github/v/release/ephmrxl/zetta?label=latest%20release&color=8E24AA" alt="Latest Release" />
  </a>
  <a href="https://github.com/ephmrxl/zetta/actions/workflows/build-apk.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/ephmrxl/zetta/build-apk.yml?branch=main&label=build" alt="Build Status" />
  </a>
  <img src="https://img.shields.io/badge/platform-Android%208.0%2B-3DDC84?logo=android&logoColor=white" alt="Platform: Android 8.0+" />
  <a href="LICENSE.md">
    <img src="https://img.shields.io/badge/license-GPLv3%20%2F%20UPL-blue" alt="License" />
  </a>
</p>

---
<p align="center">
  <img src="docs/assets/zetta-social-preview.png" width="760" alt="Zetta banner preview" />
</p>

## Overview

**Zetta (`ζ`)** is a focused Android reader built on [Dantotsu](https://github.com/itsmechinmoy/Dantotsu) for **Manga and Novel only**. It brings manga, manhwa, manhua, and novels together in a fast, AMOLED-friendly Jetpack Compose interface with a restrained liquid-glass aesthetic.

## Key Features

- **Liquid-Glass Dark UI:** Clean, modern Jetpack Compose design across **Home**, **Search**, **Library**, and **Media Details**, with crisp `2:3` poster art and floating translucent controls.
- **Format Separation:** Dedicated, strict separation across **Manga** (`JP`), **Manhwa** (`KR`), **Manhua** (`CN`), and **Novel**.
- **English-First Titles:** Prioritizes English titles globally with romaji and native fallbacks.
- **Custom Library & Sorting:** User-created categories, Saved/Cloud view toggle, and flexible sorting (`Last Read`, `A–Z / Z–A`, `Score`, `Progress`, `Date Added`).
- **Home Screen Widget:** Customizable `2×3` liquid-glass widget with auto-scroll and manual navigation controls (per-widget source & scroll interval).
- **Metadata & Tracking:** Powered by [MangaBaka](https://mangabaka.org/) metadata with parallelized loading, progressive rendering, and TTL caching, alongside AniList and MAL read/list metadata support.
- **Built-in Readers:** Paged (LTR / RTL) and vertical webtoon modes with overscroll-to-next-chapter transitions, plus a customizable novel reader and offline downloads.
- **Bring Your Own Sources:** Ships with no bundled repositories or extensions.

## Screenshots

| Home | Search | Library | Settings |
| :---: | :---: | :---: | :---: |
| <img src="docs/assets/screenshot-home.jpg" width="210" alt="Zetta Home screen" /> | <img src="docs/assets/screenshot-search.jpg" width="210" alt="Zetta Search screen" /> | <img src="docs/assets/screenshot-library.jpg" width="210" alt="Zetta Library screen" /> | <img src="docs/assets/screenshot-settings.jpg" width="210" alt="Zetta Settings screen" /> |

## Installation & Updates

1. Download the latest signed APK from the [**GitHub Releases**](https://github.com/ephmrxl/zetta/releases) page (`zetta-fdroid-release.apk`).
2. Install on any device running **Android 8.0 (API 26)** or newer.
3. Check the Releases page or GitHub Actions builds for future updates.

### Build Locally

```bash
git clone https://github.com/ephmrxl/zetta.git
cd zetta
./gradlew :app:assembleFdroidDebug
```

## Documentation

- [`HANDOFF.md`](HANDOFF.md) — Current architecture, implementation state, and contributor guide.
- [`UPSTREAM.md`](UPSTREAM.md) — Upstream Dantotsu base commit reference.
- [`NOTICE.md`](NOTICE.md) — Third-party attributions.

## Credits

- [**Dantotsu**](https://github.com/itsmechinmoy/Dantotsu) and Saikou — upstream open-source foundation.
- [**MangaBaka**](https://mangabaka.org/) — primary series metadata provider.
- [**NuvioMobile**](https://github.com/NuvioMedia/NuvioMobile) — visual design inspiration.
- [**Mihon**](https://github.com/mihonapp/mihon) and LNReader — source ecosystems.

## License

Zetta is open-source software. See [**`LICENSE.md`**](LICENSE.md) for the complete verbatim **GNU General Public License v3.0 (GPLv3)** and **Universal Permissive License v1.0 (UPL)** texts, and [`NOTICE.md`](NOTICE.md) for third-party attributions.

## Disclaimer

Zetta is a **reader and tracker client**. It does **not** host, distribute, or provide copyrighted content, repositories, or third-party extensions. Users are responsible for any sources they choose to add and for complying with applicable laws.
