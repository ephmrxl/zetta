<p align="center">
  <img src="docs/assets/zetta-logo.png" width="120" alt="Zetta logo" />
</p>

<h1 align="center">Zetta (ζ) — Handoff</h1>

> Dokumen ini adalah sumber kebenaran status proyek **Zetta** untuk developer dan AI coding agent.
> Diperbarui sesuai kondisi aktual branch **`main`** (basis commit `879b9bd`, diperiksa ulang **26 Desember 2026**).

- **Repo:** `https://github.com/ephmrxl/zetta` (`main`)
- **Nama aplikasi / ikon:** **Zetta (`ζ`)** — aset logo ada di [`docs/assets/zetta-logo.png`](docs/assets/zetta-logo.png) ([`SVG`](docs/assets/zetta-logo.svg)) dan social preview `1280×640` di [`docs/assets/zetta-social-preview.png`](docs/assets/zetta-social-preview.png)
- **Target package:** `com.zetta.app` *(kenyataan di `app/build.gradle.kts` saat ini masih `applicationId = "ani.dantotsu"`, belum dimigrasikan)*
- **Platform:** Android saja, `minSdk 26` (Android 8.0)
- **Upstream fork:** [Dantotsu (`itsmechinmoy/Dantotsu`)](https://github.com/itsmechinmoy/Dantotsu) — commit basis tercatat di [`UPSTREAM.md`](UPSTREAM.md) (`1c0e9329fea70af754e673a83b621461a0282ed9`)
- **Gambar referensi UI:** `docs/referensi/`

---

## 1. Status Terkini di `main`

### Branding & Identitas
- Nama dan branding aplikasi telah diperbarui ke **Zetta (`ζ`)**, termasuk ikon launcher adaptif (`ic_launcher_background.xml` + `ic_launcher_foreground.xml` bergaya squircle AMOLED dengan glow violet `#8E24AA` dan halo lavender `#D0BCFF`).
- **`FeatureFlags.ANIME_ENABLED = false`** (`app/src/main/java/ani/dantotsu/FeatureFlags.kt`) ditegakkan secara konstan di UI, view model, worker, download queue, settings, sharing/deep link, widget, dan search. **100% Manga (termasuk Manhwa, Manhua, OEL) & Novel saja.**
- Halaman **Settings → About** (`SettingsAboutActivity.kt` & `strings.xml`) telah diperbarui dengan versi Zetta, tautan repo GitHub (`https://github.com/ephmrxl/zetta`), serta dialog **Credits & Licenses**.

### UI & Navigasi
- **`HomeScreen` (`HomeScreen.kt`, `HomeFragment.kt`, `ZettaHomeComponents.kt`):**
  - **Hero Carousel (`Recently Updated`):** Hanya menampilkan item **Library** yang benar-benar memiliki rilis chapter baru, dilengkapi badge chapter baru berwarna `#6BF170` (`StatusReleasing`). Konten `isAdult` disaring kecuali `PrefName.AdultOnly` aktif.
  - **Urutan baris utama:** `Recently Updated` (Hero Carousel) → **`Trending`** bernomor (`1 2 3 ...` dengan jarak digit peringkat yang sudah diperbaiki) → **`Continue Reading`** → baris **Top Rated** / **Popular** (serta baris format terkait).
  - **Floating Category Pill (`ZettaFloatingCategoryBar.kt`):** Pill mengambang **`Manga | Manhwa | Novel`** disejajarkan rapi di atas `ZettaBottomNavBar`.
  - **English-first titles secara global:** Judul bahasa Inggris diprioritaskan di seluruh aplikasi (`MangaBakaQueries`, `Media`, `HomeScreen`, `MediaCards`, `MediaDetailsActivity`, `MediaInfoFragment`, `ListViewModel`) dengan fallback ke romaji/native jika judul Inggris tidak tersedia.
  - **Rasio poster konsisten `2:3`:** Seluruh kartu cover diselaraskan ke rasio `2:3` agar seragam dengan `MediaDetailsViews` dan bebas cropping berlebih.
- **`ZettaBottomNavBar` (`ZettaBottomNavBar.kt`):**
  - Pill mengambang ala Nuvio dengan label penuh **`"Library"`** (tanpa pemotongan/ellipsis).
- **`Search` & `Library` (`ZettaSearchScreen.kt`, `SearchActivity.kt`, `MangaFragment.kt`, `LibraryCategoriesStore.kt`):**
  - Pemisahan format ketat menjadi **`Manga` (`JP`)**, **`Manhwa` (`KR`)**, **`Manhua` (`CN`)**, dan **`Novel`**.
  - **Custom Library Categories:** Pengguna dapat membuat dan mengelola kategori Library kustom (`LibraryCategoriesStore`).
  - **Opsi pengurutan Library (`LibrarySortOption` + `PrefName.LibrarySortOrder`):**
    - `Last Read / Recently Updated` (`last_read`)
    - `Alphabetical (A–Z)` (`title_asc`)
    - `Alphabetical (Z–A)` (`title_desc`)
    - `Score / Rating (High–Low)` (`score_desc`)
    - `Progress / Chapters Read` (`progress_desc`)
    - `Date Added` (`date_added`)
  - Toggle **Saved** (lokal) vs **Cloud**, toggle tampilan **Grid / List**, dan shortcut **Downloads**.

### Home Screen Widget (`2×3` Liquid Glass)
- Diimplementasikan di `app/src/main/java/ani/dantotsu/widgets/zetta/`:
  - `ZettaWidgetProvider.kt`, `ZettaWidgetService.kt`, `ZettaWidgetConfigureActivity.kt`, `ZettaWidgetPrefs.kt`
  - Layout: `widget_zetta_carousel.xml`, `widget_zetta_carousel_manual.xml`, `widget_zetta_card.xml`
- Mendukung **auto-scroll** dan **navigasi manual (prev/next)** dengan desain liquid glass, indikator status releasing, dan konfigurasi per instance widget:
  - **Content source:** `Continue Reading`, `New Updates (Library)`, `Saved Library`, `Trending Manga / Novel`
  - **Auto-scroll interval:** `Off`, `4s`, `6s`, `10s`

### Optimasi MangaBaka
- Loading feed `Home` di-**paralelkan** dengan **progressive rendering** (setiap baris muncul segera saat selesai dimuat tanpa saling memblokir) di `HomeFragment.kt` dan `AnilistViewModel.kt`.
- **TTL cache** (`FEED_TTL_MS = 12 menit`) di `MangaBakaQueries.kt` untuk cache memori maupun disk agar mengurangi request berulang dan menjaga performa.
- Perbaikan null-safety pada `tryWithSuspend` di `searchSeries`.

### Reader & Pembersihan
- **Overscroll to next chapter:** Deteksi dan transisi overscroll ke chapter berikutnya telah dipulihkan di `Swipy.kt` dan `MangaReaderActivity.kt`.
- **Pembersihan UI/resource duplikat & tidak terpakai:**
  - Menghapus duplikasi composable `NotificationBadge`.
  - Menghapus file menu XML yang tidak lagi dipakai: `country_filter_menu.xml`, `list_sort_menu.xml`, `menu_media.xml`, `menu_profile.xml`, `sortby_filter_menu.xml`.
- **ProGuard / R8 release rules:** Keep rules untuk ML Kit & Firebase telah ditambahkan agar build rilis stabil.

### CI & Releases (`.github/workflows/build-apk.yml`)
- Berjalan otomatis pada `push` ke `main`, tag `v*`, atau `workflow_dispatch`.
- Membangun `assembleFdroidDebug` (dan `assembleFdroidRelease` bertanda tangan jika secret keystore tersedia: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`).
- Mempublikasikan APK sebagai **GitHub Release reguler** (`prerelease: false`, `make_latest: "true"`):
  - Push ke `main` → memperbarui rolling release tag `latest` (`Latest Build`).
  - Push tag `v*` → membuat release ber-versi dengan `generate_release_notes: true`.

---

## 2. Aturan Mutlak (Berlaku di Semua Fase)

1. **`FeatureFlags.ANIME_ENABLED = false` (konstan):** Semua yang berhubungan dengan anime disembunyikan & dimatikan (tab, menu, repo, ekstensi, player, torrent, worker, notifikasi, shortcut, deep link). Tidak boleh dihapus kodenya dan tidak boleh diberi toggle.
2. **Hanya Manga (termasuk Manhwa, Manhua, OEL) dan Novel.**
3. **Database Metadata:** Hanya **MangaBaka** (`https://api.mangabaka.org`, spec: `https://mangabaka.org/api.json`). Tidak ada tombol login AniList atau MyAnimeList di v1 (kecuali teks atribusi lisensi di **About → Credits & Licenses**).
4. **Tanpa repo atau ekstensi bawaan.** Pengguna menambahkan sendiri.
5. **Jangan pernah commit token, keystore, atau secret.**

---

## 3. Lisensi

| Komponen | Lisensi | Catatan |
|---|---|---|
| Dantotsu | Unabandon Public License (UPL) = GPLv3 + source publik | Repo wajib publik, notice asli dipertahankan |
| NuvioMobile | GPL-3.0 | **Tiru desainnya saja, jangan salin kodenya** |
| Data MangaBaka | CC BY-NC-SA 4.0 (data asli); pihak ketiga mengikuti syarat masing-masing | Non-komersial, wajib atribusi |

File wajib: [`LICENSE.md`](LICENSE.md), [`NOTICE.md`](NOTICE.md).

---

## 4. Arsitektur & Komponen Utama

```
app/src/main/java/ani/dantotsu/
├── FeatureFlags.kt                  # ANIME_ENABLED = false
├── ui/
│   ├── design/ZettaTokens.kt        # Token warna (#000000, #8E24AA, #D0BCFF, #6BF170) & radius
│   └── components/                  # ZettaBottomNavBar, ZettaFloatingCategoryBar, ZettaMediaGridScreen
├── home/
│   ├── HomeFragment.kt              # Parallelized progressive Home loading
│   ├── HomeScreen.kt                # Hero Carousel, Trending, Continue Reading, Top Rated
│   ├── ZettaHomeComponents.kt       # Hero card, ranked Trending digits, format rows
│   ├── MangaFragment.kt             # Library (4 format, custom categories, sort options)
│   └── LibraryCategoriesStore.kt    # Penyimpanan kategori Library kustom
├── media/
│   ├── SearchActivity.kt            # Search dengan pemisahan format ketat
│   ├── ZettaSearchScreen.kt         # UI Search Compose
│   ├── MediaDetailsActivity.kt      # Header & info English-first, poster 2:3
│   └── manga/mangareader/           # MangaReaderActivity & Swipy (overscroll next chapter)
├── widgets/zetta/                   # 2x3 liquid glass auto/manual scroll widget
├── connections/mangabaka/           # MangaBakaQueries (parallel + 12 min TTL cache)
└── settings/                        # SettingsActivity & SettingsAboutActivity (Zetta branding)
```

---

## 5. Token Desain Utama

| Token | Nilai |
|---|---|
| Background AMOLED | `#000000` |
| Surface | `#1C1B1F` |
| Aksen default (`VioletAccent`) | `#8E24AA` |
| Badge skor / lavender highlight | `#D0BCFF` |
| Status releasing & badge chapter baru (`StatusReleasing`) | `#6BF170` |
| Rasio poster cover | `2:3` |

---

## 6. Item Lanjutan / Perlu Diverifikasi

- [ ] Migrasi `applicationId` di `app/build.gradle.kts` dari `ani.dantotsu` ke `com.zetta.app` (jika siap untuk release terpisah).
- [ ] Uji end-to-end widget `2×3`, overscroll reader, dan transisi format pada perangkat fisik Android 8, 12, dan 14+.
- [ ] Pantau kestabilan rate limit & ketersediaan `bannerImage` MangaBaka pada judul populer.
- [ ] Pastikan `LICENSE.md`, `NOTICE.md`, dan atribusi MangaBaka tetap sinkron setiap kali ada pembaruan upstream.
- [ ] (Opsional) Unggah [`docs/assets/zetta-social-preview.png`](docs/assets/zetta-social-preview.png) (`1280×640`) ke **GitHub → Settings → General → Social preview**.
