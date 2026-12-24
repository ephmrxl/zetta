# Handoff: Aplikasi Android Pembaca Manga & Novel

> Dokumen ini ditujukan untuk developer atau AI coding agent yang akan mengerjakan proyek.
> Fakta tentang repo dan API dicek pada **23 Desember 2026**. Cek ulang sebelum mulai.

- **Repo target:** `<URL_REPO_GITHUB_KAMU>` ← isi dulu
- **Nama aplikasi / package:** `<NAMA_APP>` / `<com.namakamu.app>` ← isi dulu
- **Platform:** Android saja, minSdk 26 (Android 8.0)
- **Gambar referensi:** `docs/referensi/`

---

## 1. Produk

Aplikasi pembaca **manga, manhwa, manhua, dan novel** dengan:

| Bagian | Sumber acuan |
|---|---|
| Engine (ekstensi, reader, download, progres) | [Dantotsu (itsmechinmoy)](https://github.com/itsmechinmoy/Dantotsu) |
| Database metadata | [MangaBaka](https://mangabaka.org/) |
| Navbar, Library, Search, gaya Settings | [NuvioMobile](https://github.com/NuvioMedia/NuvioMobile) |
| Scroll Home, halaman detail, isi Settings, rasa animasi | Dantotsu |
| Tema | Liquid glass yang tidak berlebihan |

## 2. Aturan mutlak (berlaku di semua fase)

1. **Semua yang berhubungan dengan anime disembunyikan dan bernilai `false`:** tidak boleh terlihat, bisa dibuka, atau berjalan di latar (tab, tombol, menu, teks, ikon, repo, slot ekstensi, player, notifikasi, shortcut). Kodenya boleh tetap ada.
2. **Hanya manga (termasuk manhwa, manhua, OEL) dan novel.**
3. **MangaBaka adalah satu-satunya database metadata.** Tidak ada tombol login AniList atau MyAnimeList di v1.
4. Aplikasi **tidak membawa repo atau ekstensi bawaan**. Pengguna menambahkan sendiri.
5. Jangan commit token, keystore, atau secret.

Satu pengecualian untuk aturan 3: halaman **About → Lisensi** boleh menyebut nama penyedia data (termasuk AniList dan MyAnimeList) sebagai teks atribusi, karena diwajibkan lisensi data.

## 3. Lisensi (selesaikan sebelum menulis kode)

| Komponen | Lisensi | Akibat |
|---|---|---|
| Dantotsu | Unabandon Public License (UPL) = GPLv3 + source wajib publik | Repo harus publik, lisensi turunan sama, notice asli dipertahankan |
| NuvioMobile | GPL-3.0 | **Tiru desainnya, jangan salin kodenya** (lihat bawah) |
| Data MangaBaka | CC BY-NC-SA 4.0 (data asli MangaBaka); data pihak ketiga ikut syarat masing-masing | Non-komersial: tanpa iklan, tanpa fitur berbayar, wajib atribusi |

Syarat tambahan UPL bisa berbenturan dengan GPL-3.0 murni jika kodenya dicampur. Karena itu UI ala Nuvio **ditulis ulang dari nol** berdasarkan screenshot. Ini bukan nasihat hukum; kalau mau menyalin kode Nuvio, tanyakan dulu ke orang yang paham lisensi.

File wajib: `LICENSE.md` (UPL), `NOTICE.md` (kredit Dantotsu, Saikou, MangaBaka, penyedia data).

## 4. Keputusan arsitektur

**Fork Dantotsu, jangan mulai dari nol.** Upstream sudah punya ekstensi manga bergaya Mihon, novel (termasuk plugin LNReader), reader, downloader, dan integrasi MangaBaka sebagai tracker (PR #168, merge 27 Nov 2026). Yang baru dikerjakan: menyembunyikan anime, menjadikan MangaBaka sumber metadata utama, dan mengganti UI.

- Bahasa: Kotlin.
- UI baru: **Jetpack Compose**. Layar lama (XML) yang rumit, terutama reader, dipertahankan dulu lalu dibungkus, bukan ditulis ulang.
- Dantotsu tampak sedang berpindah dari XML ke Compose. **Audit dulu** kondisi branch terbaru, lalu pakai ulang komponen Compose yang sudah ada.
- Catat commit upstream yang difork di `UPSTREAM.md` agar bisa sinkron.

Lapisan:

```
ui/           Compose: home, search, library, settings, detail, seeall
ui/design/    token warna, tipografi, komponen glass, motion
domain/       model Series, Chapter, Progress; use case
data/baka/    klien MangaBaka, cache, rate limiter
data/local/   Room
source/       engine ekstensi manga + novel (dari Dantotsu)
reader/       reader manga + novel (dari Dantotsu)
```

## 5. Menyembunyikan anime (flag `false`)

Kode anime **tidak dihapus**, tetapi dimatikan dari satu tempat. Lakukan paling awal.

```kotlin
object FeatureFlags {
    const val ANIME_ENABLED = false
}
```

- Nilainya konstan: **tidak ada** toggle, menu rahasia, remote config, atau restore backup yang bisa mengubahnya.
- Setiap titik masuk anime wajib memeriksa flag ini. Menyembunyikan tampilan saja tidak cukup; proses latarnya juga harus mati.

| Area | Saat `false` |
|---|---|
| Navigasi, Home, Search, Library, kalender | Tab, baris, chip, dan hasil anime tidak dibuat |
| Settings | Menu anime, player, dan subtitle tidak muncul |
| Ekstensi dan repo | Anime tidak dimuat, tidak terdaftar, tidak dicek update; repo anime ditolak |
| Loader APK | Hanya `tachiyomi.extension`; `tachiyomi.animeextension` diabaikan |
| Player, torrent, Discord RPC menonton | Tidak diinisialisasi |
| Worker dan notifikasi episode | Tidak dijadwalkan; jadwal lama dibatalkan |
| Manifest | Activity, service, receiver, shortcut, deep link anime diberi `android:enabled="false"` |
| Download dan backup | Data anime dilewati, tidak ditampilkan |
| Akun | Tombol AniList dan MyAnimeList disembunyikan |
| MangaBaka | `has_anime` dan `anime` diabaikan; tag dan berita anime disaring |

**Penjaga otomatis:**

- Unit test memastikan `ANIME_ENABLED == false`.
- UI test membuka semua layar dan memastikan tidak ada teks "anime" atau "episode" (kecuali atribusi lisensi).
- Test memastikan tidak ada worker, notifikasi, atau loader anime yang aktif.

Catatan: karena kodenya masih ada, ukuran APK dan sebagian permission ikut terbawa. Cek manifest hasil build dan cabut permission yang hanya dipakai anime.

## 6. Integrasi MangaBaka

- Base URL: `https://api.mangabaka.org` (host lama `.dev` sudah tidak dipakai)
- Spesifikasi: `https://mangabaka.org/api.json` (OpenAPI 3.1). **Generate atau tulis model dari file ini, jangan menebak.**
- v1 = stabil, v2 = beta. Pakai v1 untuk fitur inti.
- Endpoint publik tanpa login; endpoint `/my` butuh token.

### Auth
- Utama: OAuth Authorization Code + PKCE (daftarkan app sebagai *public client* di mangabaka.org).
- Cadangan: Personal Access Token `mb-…` lewat header `x-api-key`.
- Simpan token terenkripsi (Android Keystore).

### Batas request
- Dokumentasi/klien komunitas menyebut 30 pencarian/menit dan 180 request lain/menit per IP (burst 5). Cek halaman resmi.
- Satu rate limiter bersama untuk semua request, hormati `Retry-After` saat 429.
- Debounce pencarian 500 ms, cache disk (pencarian ±2 jam, detail ±24 jam), kirim User-Agent nama app.

### Pemetaan data

| UI | Field MangaBaka |
|---|---|
| Judul | `titles` (pilih bahasa pengguna → en → romanized → native) |
| Cover | `cover.url_template` (`{width}`: 120–960, `{format}`: avif/jpg/png) |
| Placeholder | `cover.raw.thumbhash` / `blurhash` |
| Tipe | `type`: manga, manhwa, manhua, novel, oel, other |
| Status | `status` (titik hijau = `releasing`) |
| Skor | `rating` (0–100, tampilkan dibagi 10) |
| Genre/tag | `tags_v2` (`is_genre`; sembunyikan `is_spoiler`) |
| Total chapter | `total_chapters` (string, bisa null) |
| Rating konten | `content_rating` (default hanya safe + suggestive) |
| Relasi | `relationships_v2` |
| ID berubah | jika `state = merged`, pindahkan data ke `merged_with` |

Jangan pakai field bertanda *deprecated* (`title`, `genres`, `tags`, `relationships`, dll).

### Gambar banner (landscape)
Urutan fallback:
1. `source.kitsu.response.bannerImage` (ada di respons detail lengkap, skema `V1_Series_Full`)
2. Cover alternatif yang landscape (cek endpoint covers di `api.json`)
3. Cover alternatif lain
4. Cover utama

Semua di-blur ringan + gradient gelap agar teks terbaca. Cache hasil pilihannya per series.

### Trending
Situs MangaBaka punya chart Trending 7 hari, tetapi **endpoint API-nya belum diverifikasi**. Cek `api.json`. Jika tidak ada: ambil daftar populer per tipe, hitung `popularity.type.history["1w"] - popularity.type.current` (positif = naik), urutkan, cache 6–12 jam.

## 7. Menghubungkan metadata ke chapter

MangaBaka hanya memberi metadata. **Chapter datang dari ekstensi.**

1. Pengguna membuka series → pilih sumber.
2. Cari di sumber memakai semua judul dari `titles`.
3. Skor kecocokan: judul, tipe, penulis, tahun. Kecocokan lemah tidak dipilih otomatis.
4. Selalu sediakan tombol **"Judul salah? Pilih manual"**.
5. Simpan pemetaan `seriesId ↔ sourceId ↔ url`.

Tanpa ekstensi terpasang, detail tetap tampil dan tab Baca menampilkan ajakan menambah ekstensi.

### Tabel lokal (Room)
- `series_cache(id, json, bannerUrl, fetchedAt)`
- `library_entry(seriesId, status, score, updatedAt, pendingSync)`
- `progress(seriesId, chapterKey, chapterNumber, page, position, updatedAt)`
- `source_mapping(seriesId, sourceId, url, manual)`
- `download(seriesId, chapterKey, state, path)`

Offline-first: tulis lokal dulu, sinkron ke MangaBaka kemudian. Cek nilai enum status library di `api.json`.

## 8. Navigasi dan layar

### 8.1 Navbar (`06-nuvio-navbar.png`)
Pill mengambang ala Nuvio, 4 item berurutan: **Home · Search · Library · Settings**. Item aktif punya kapsul berwarna aksen; ikon + label. Posisi ke-4 adalah **Settings** (ikon gear), bukan Profile. Bisa menyusut jadi ikon saja saat di-scroll.

### 8.2 Home

```
┌───────────────────────────────┐
│ Lanjut Baca          See all  │
│ ░ banner blur ░               │
│ [cover] Judul                 │
│         Ch 179/201 · Manhwa   │
│         ★8.4 · genre          │
├───────────────────────────────┤
│ Trending             See all  │
│  1[▮]   2[▮]   3[▮]  →        │
├───────────────────────────────┤
│ Trending Manga       See all  │
│ Trending Manhwa      See all  │
│ Trending Manhua      See all  │
│ Trending Novel       See all  │
│ Populer / Baru       See all  │
└───────────────────────────────┘
```

**Setiap section wajib punya "See all".**

**A. Carousel Lanjut Baca** (`05-dantotsu-banner.jpg`)
- Cover, judul (logo jika ada), progres, tipe, skor, status, genre, sinopsis maks 3 baris.
- Background banner blur sesuai urutan di bagian 6.
- Geser manual; auto-scroll 6 detik, berhenti saat disentuh atau animasi sistem dimatikan.
- Ketuk cover → detail. Tombol "Lanjutkan" → langsung ke halaman terakhir.
- Riwayat kosong → tampilkan sorotan trending dengan label jelas, bukan ruang kosong.

**B. Carousel Trending berangka** (`07-trending-angka.jpg`)
- Angka outline besar 1, 2, 3, … di belakang cover, maks 10.
- **Ambil hanya gaya angkanya.** Badge TV, CC, dan mic pada gambar itu jangan dipakai. Ganti dengan badge tipe dan jumlah chapter.

**C. Baris seperti Dantotsu** (`01-dantotsu-tab-manga.jpg`)
- Baris horizontal, badge skor di kanan bawah, titik hijau untuk releasing, judul 2 baris, `dibaca | total` (`~` jika belum dibaca).

### 8.3 See all (tata letak Library Nuvio)
Tombol kembali, judul besar, chip filter (Tipe, Genre, Urutan), grid 3 kolom, paging tak terbatas, posisi scroll dipertahankan. Buat **satu** komponen `MediaGridScreen` yang dipakai See all, Library, dan Search.

### 8.4 Search (`04-nuvio-search.jpg`)
Judul besar, kolom cari, bagian Discover dengan chip `Tipe · Urutan · Genre`, label sumber "MangaBaka", grid 3 kolom. Sertakan riwayat pencarian, state kosong, dan error.

### 8.5 Library (`03-nuvio-library.jpg`)
- Judul besar; ikon ganti tampilan (grid/list) dan download di kanan.
- Chip **Saved** (lokal) dan **Cloud** (library MangaBaka).
- Dropdown: tipe (Semua/Manga/Manhwa/Manhua/Novel), status baca, urutan (Recently added, Last read, Judul, Skor).
- Grid 3 kolom: cover, judul 2 baris, tahun.

### 8.6 Detail (seperti Dantotsu)
Dibuka dari cover mana pun.
- Header: banner, cover, judul, status, tombol tambah ke library.
- Tab **Info**: skor, tipe, chapter/volume, tanggal terbit, penulis, artis, penerbit, sinopsis, genre, tag, judul alternatif, relasi, rekomendasi (`/v2/series/{id}/similar`, `/readers-also-like`).
- Tab **Baca**: pilih sumber, cocokkan manual, daftar chapter, filter scanlator/bahasa, urutan, download.

### 8.7 Settings (`02-nuvio-appearance.jpg`)
**Tampilan Nuvio** (judul besar, header seksi kecil, kartu grup membulat), **isi dan perilaku Dantotsu**.

| Menu | Isi |
|---|---|
| Akun | MangaBaka |
| Appearance | Tema (Custom, White, Crimson, Ocean, Violet, Emerald, Amber, Rose), AMOLED Black, efek glass, ikon app, bahasa |
| Umum | Rating konten, bahasa judul, halaman awal, kecepatan animasi |
| Reader Manga | Mode, arah, tap zone, filter warna, halaman ganda |
| Reader Novel | Font, ukuran, spasi, margin, tema |
| Ekstensi | **Hanya Manga dan Novel** + repo masing-masing |
| Download, Notifikasi, Backup | Sesuai Dantotsu, tanpa opsi anime |
| About | Versi, lisensi, atribusi |

Sebelum memangkas, buat inventaris semua opsi Settings Dantotsu dan tandai *tampilkan / sembunyikan (anime)*, supaya tidak ada fitur hilang.

### 8.8 Reader
Pakai reader Dantotsu: paged LTR/RTL, vertikal/webtoon (default untuk manhwa dan manhua), novel. Halaman baca **tanpa efek glass**; hanya bar kontrol yang boleh.

## 9. Desain liquid glass

**Prinsip: kaca hanya untuk lapisan yang mengambang. Konten tetap solid.**

| Pakai glass | Jangan |
|---|---|
| Navbar, top bar saat scroll, bottom sheet, dropdown, bar kontrol reader | Cover, kartu grid, latar layar, teks panjang, halaman baca |

- Maksimal 2 permukaan blur aktif sekaligus, tanpa glass bertumpuk.
- Isian 60–75% opacity, blur sekitar 20dp, garis tepi 1dp putih 10–15%.
- Android 12+: blur asli. Di bawahnya: permukaan semi-solid tanpa blur.
- Refraksi berbasis shader (Android 13+) opsional, hanya di navbar.
- Sediakan toggle "Kurangi transparansi".
- Library kandidat: Haze. Cek juga yang dipakai Nuvio sebagai referensi.

**Token awal** (perkiraan dari screenshot, sesuaikan):

| Token | Nilai |
|---|---|
| Background AMOLED | `#000000` |
| Surface | `#1C1B1F` |
| Aksen default (Violet) | `#8E24AA` |
| Badge skor | `#D0BCFF`, teks `#381E72` |
| Status releasing | `#6BF170` |
| Font | Poppins |
| Radius | cover 16dp, kartu 24dp, navbar penuh |

## 10. Gerakan (halus seperti Dantotsu)

Pelajari dulu animasi di source Dantotsu dan tiru durasi serta kurvanya.

- Shared element: cover → header detail.
- Banner: pan/zoom pelan (efek Ken Burns).
- Carousel: paging dengan snap dan parallax ringan.
- Navbar: kapsul aktif bergeser dengan spring.
- Transisi layar 250–350 ms; respons tekan ≤100 ms; mendukung predictive back.
- Hormati skala animasi sistem.
- Target 60/120 fps: `key` stabil pada lazy list, ukuran gambar sesuai tampilan, baseline profile, blur tidak dihitung ulang tanpa perlu.

## 11. Fase pengerjaan

Kerjakan berurutan. Satu fase = satu PR. Jangan lanjut sebelum syarat selesai terpenuhi.

| Fase | Pekerjaan | Selesai jika |
|---|---|---|
| 0. Audit | Fork, build APK asli, petakan modul, cek lisensi, baca `api.json` | APK jalan; `AUDIT.md` berisi peta modul dan hal yang belum pasti |
| 1. Sembunyikan anime | Bagian 5 + test penjaga | Build hijau; baca manga dan novel tetap jalan; test flag lulus |
| 2. Data | Klien MangaBaka, cache, limiter, Room, pemetaan sumber | Unit test lulus termasuk 429, null, merged |
| 3. Desain & navigasi | Token, komponen glass, navbar 4 item, `MediaGridScreen` | 4 tab bisa dibuka; fallback Android 8–11 jalan |
| 4. Home & See all | Bagian 8.2–8.3 | Semua section punya See all; offline tidak crash |
| 5. Detail & Search | 8.4 dan 8.6 | Cari → detail → pilih sumber → baca |
| 6. Library | 8.5 + OAuth + sinkron | Progres lokal dan cloud konsisten setelah offline |
| 7. Settings & Reader | 8.7–8.8 | Semua item inventaris terpenuhi, tanpa anime |
| 8. Poles & rilis | Animasi, performa, ikon, NOTICE, APK bertanda tangan via GitHub Actions | Tidak ada jank mencolok di perangkat kelas menengah |

## 12. Aturan kerja untuk agent

- Baca dokumen ini dan screenshot sebelum menulis kode.
- Buat rencana singkat per fase dan minta persetujuan pemilik repo.
- Jika API atau kode berbeda dari dokumen ini, **kenyataan yang menang**: catat perbedaannya, jangan mengarang endpoint.
- Commit kecil; build dan test sebelum PR.
- PR yang mengubah UI wajib menyertakan screenshot.

## 13. Uji penerimaan akhir

- [ ] `ANIME_ENABLED = false`; tidak ada anime yang terlihat atau berjalan di latar
- [ ] Navbar: Home, Search, Library, Settings
- [ ] Manga, manhwa, manhua, novel bisa dicari, disimpan, dan dibaca
- [ ] Lanjut Baca kembali ke halaman yang tepat
- [ ] Trending berangka tampil
- [ ] Atribusi MangaBaka terlihat
- [ ] Aplikasi tetap berguna saat offline
- [ ] Diuji di Android 8, 12, dan 14+

## 14. Belum pasti / perlu diputuskan pemilik

- [ ] URL repo, nama app, package
- [ ] Endpoint trending, covers, dan library MangaBaka (cek `api.json`)
- [ ] Ketersediaan `bannerImage` untuk banyak judul (uji 50 judul populer)
- [ ] Kondisi migrasi Compose di Dantotsu
- [ ] Bahasa default UI (saran: Indonesia + Inggris)
- [ ] Impor library dari Dantotsu lama: perlu atau tidak
