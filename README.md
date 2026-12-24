# Zetta
 
**A manga and novel reader for Android, powered by MangaBaka metadata and an extensible source engine.**
 
![Platform](https://img.shields.io/badge/platform-Android%208.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white)
![License](https://img.shields.io/badge/license-UPL-blue)
![Status](https://img.shields.io/badge/status-in%20development-orange)
 
> [!IMPORTANT]
> This project is under active development. Features listed here describe the v1 target. See the [Roadmap](#roadmap) for current progress.
 
---
 
## Overview
 
Zetta brings manga, manhwa, manhua and novels into one library. It builds on the battle-tested reading engine of [Dantotsu](https://github.com/itsmechinmoy/Dantotsu), uses [MangaBaka](https://mangabaka.org/) as its single source of truth for metadata, and wraps both in a fluid Compose interface with a restrained liquid glass look.
 
**Design principles**
 
- **Content first.** Glass is reserved for floating surfaces. Covers and pages stay crisp.
- **Offline first.** Progress is written locally, then synced.
- **Bring your own sources.** The app ships with no extensions and no repositories.
- **Polite to APIs.** Shared rate limiting, caching and backoff.
 
## Features
 
### Discover
- **Continue Reading** carousel with blurred artwork backdrops
- **Ranked Trending** carousel
- Dedicated rows for manga, manhwa, manhua and novels, each with **See all**
- Search and browse by type, genre and sort order
 
### Read
- Paged (LTR / RTL) and vertical webtoon modes
- Novel reader with adjustable typography and themes
- Color filters, tap zones and double-page layout
- Downloads for offline reading
 
### Organize
- Local library with reading status, score and progress
- Optional cloud sync with your MangaBaka account
- Filter by type and status; grid or list view
- Backup and restore
 
### Extend
- Mihon-compatible manga extensions
- Novel sources, including LNReader plugins
- Automatic title matching with manual override
 
### Personalize
- Eight color themes, including a custom one
- AMOLED black
- Reduce transparency and animation speed controls
 
## Tech Stack
 
| Layer | Choice |
|---|---|
| Language | Kotlin |
| UI | Jetpack Compose, with existing Views retained where proven |
| Local storage | Room |
| Metadata | MangaBaka API |
| Source engine | Dantotsu, Mihon extensions, LNReader plugins |
 
## Architecture
 
```
ui/          Screens: home, search, library, settings, detail
ui/design/   Tokens, glass components, motion
domain/      Models and use cases
data/baka/   MangaBaka client, cache, rate limiter
data/local/  Room database
source/      Manga and novel extension engine
reader/      Manga and novel readers
```
 
Metadata and chapters are deliberately decoupled: MangaBaka describes a series, extensions provide its chapters, and a stored mapping links the two.
 
## Getting Started
 
### Requirements
- A recent Android Studio
- JDK 17 or newer
- Android device or emulator running 8.0 (API 26) or newer
 
### Build
 
```bash
git clone https://github.com/ephmrxl/zetta.git
cd zetta
./gradlew assembleDebug
```
 
APKs are written to `app/build/outputs/apk/`.
 
## Roadmap
 
- [ ] Project audit and base fork
- [ ] MangaBaka data layer
- [ ] Design system and navigation
- [ ] Home and See all
- [ ] Search and series details
- [ ] Library and cloud sync
- [ ] Settings and readers
- [ ] Performance pass and first release
 
## Contributing
 
Issues and pull requests are welcome.
 
1. Open an issue before starting large changes.
2. Keep each pull request focused.
3. Make sure the project builds and tests pass.
4. Include screenshots for UI changes.
 
Never commit tokens, keystores or other secrets.
 
## Disclaimer
 
This application is a reader and tracker. It does not host, distribute or bundle any content or third-party extensions. You are responsible for the sources you add and for complying with the laws that apply to you. The project is not affiliated with MangaBaka, Dantotsu, Nuvio, Mihon or LNReader.
 
## Credits
 
- [Dantotsu](https://github.com/itsmechinmoy/Dantotsu) and Saikou, the foundation of the engine
- [MangaBaka](https://mangabaka.org/), for series metadata
- [NuvioMobile](https://github.com/NuvioMedia/NuvioMobile), design inspiration
- [Mihon](https://github.com/mihonapp/mihon) and LNReader, for their source ecosystems
 
## License
 
Source code is licensed under the **Unabandon Public License (UPL)**, which extends GPLv3 and requires derivative source code to remain public. See [LICENSE.md](LICENSE.md).
 
MangaBaka's original data is licensed under [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/). Third-party data remains subject to its providers' terms. See [NOTICE.md](NOTICE.md) for full attribution.
 
