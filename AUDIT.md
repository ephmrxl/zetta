# AUDIT.md

## 1. Struktur Repositori
- **Root:** Repo berhasil diinisialisasi dengan codebase Dantotsu (upstream commit: 1c0e9329fea70af754e673a83b621461a0282ed9).
- **Git:** Terinisialisasi dan terhubung ke remote `origin` (Zetta) dan `upstream` (Dantotsu).
- **Lisensi:** File `LICENSE.md`, `NOTICE.md`, dan `UPSTREAM.md` telah dibuat.

## 2. Analisis Kodebase (app/)
- **Modul Gradle:** Proyek menggunakan struktur monorepo dengan modul utama `app`. Konfigurasi diatur dalam `build.gradle.kts` dan `settings.gradle.kts` di root.
- **UI (XML vs Compose):**
  - **Home, Search, Library:** Sebagian besar masih menggunakan Fragments/XML (misal: `HomeFragment.kt`, `MediaDetailsActivity.kt`).
  - **Jetpack Compose:** Ditemukan penggunaan Compose (misal: `HomeScreen.kt`, `BigHomeScreen.kt`, `BigHomeSpotlight.kt`) yang menunjukkan Dantotsu sedang dalam tahap transisi ke Compose.
- **Titik Masuk (Anime):**
  - Manifest: `AndroidManifest.xml` (banyak activity/service anime).
  - Ekstensi: `AddonLoader.kt`, `AddonManager.kt` (mencakup `animeextension`).
  - Worker/Notif: `AnimeDownloaderService.kt`, `AnimeWatchFragment.kt`.
  - Auth: `Anilist.kt`, `MAL.kt`.

## 3. Build Check
- `./gradlew` tersedia di root. Namun, karena environment ini tidak memiliki Android SDK yang terkonfigurasi, build belum bisa dijalankan (gagal mendeteksi `JAVA_HOME` atau `ANDROID_HOME`).

## 4. Status Fase 0B
- Setup selesai. Codebase dasar Dantotsu sudah tersedia. Siap untuk masuk ke Fase 1.
