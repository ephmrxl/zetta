# Project Rules: Zetta (Android Manga & Novel Reader)

## Konteks Proyek
- Target repo: `https://github.com/ephmrxl/zetta`
- Package: `com.zetta.app` | Android only, `minSdk 26`
- Base: Fork dari `Dantotsu` (itsmechinmoy). Jangan buat dari nol.
- Referensi UI: `docs/referensi/` (Gaya Navbar/Library/Search/Settings dari NuvioMobile; Scroll Home/Detail/isi Settings dari Dantotsu).
- Sumber kebenaran penuh: `handoff.md`.

## Aturan Mutlak (HARD CONSTRAINTS)
1. **ANIME = OFF (`false`):** Semua kode/UI/worker/ekstensi/repo/notifikasi/manifest anime disembunyikan & dimatikan lewat `FeatureFlags.ANIME_ENABLED = false` (konstan, tidak boleh dihapus kodenya, tidak boleh ada toggle).
2. **Hanya Manga (termasuk manhwa, manhua, OEL) dan Novel.**
3. **Database Metadata:** Hanya **MangaBaka** (`https://api.mangabaka.org`, spec: `https://mangabaka.org/api.json`). Tidak ada login AniList/MAL di v1 (kecuali atribusi lisensi di About).
4. **Lisensi:** Dantotsu = UPL (GPLv3 + source publik). NuvioMobile = GPL-3.0 (**TIRU desainnya saja, JANGAN salin kodenya**).
5. **Tanpa repo/ekstensi bawaan** & **jangan pernah commit token/secret**.

## Aturan Kerja untuk Agent
- Bekerja **satu fase per tugas/PR**. Jangan lompat ke fase berikutnya sebelum saya setujui.
- **Kenyataan > Dokumen:** Jika kode upstream Dantotsu atau `api.json` MangaBaka berbeda dari `handoff.md`, catat perbedaannya. JANGAN mengarang endpoint atau field JSON.
- Gunakan **Kotlin + Jetpack Compose** untuk UI baru. Layar XML lama yang rumit (seperti reader) dibungkus/dipertahankan dulu.
- Sebelum menulis kode, selalu tampilkan **rencana singkat (maks. 5-7 poin)** dan tunggu konfirmasi jika ada perubahan besar.
- Gunakan `edit` / `bash` secara bertahap dan jalankan verifikasi (build/test) sebelum menyatakan selesai.