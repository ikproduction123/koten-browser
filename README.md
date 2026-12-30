# Koten Browser

**Koten Browser** adalah aplikasi web browser Android yang dibangun menggunakan **Kotlin & XML Views** dengan tampilan dan pengalaman terinspirasi dari **Mozilla Firefox for Android (Fenix)**, lengkap dengan otomasi **GitHub Actions CI/CD**.

## Fitur Utama

- **Toolbar Khas Firefox**: Bilah alamat berbentuk pil dengan indikator keamanan (Shield/Lock/Warning), tombol Home, penghitung tab kotak membulat (`1`, `2`, ..., `∞`), dan menu tiga titik — posisi toolbar dapat dipindahkan antara **Bottom (default)** atau **Top**.
- **Halaman Beranda (New Tab)**: Grid **Shortcuts / Top Sites** yang bisa ditambah/dihapus, kartu **Jump Back In** untuk melanjutkan tab terakhir, dan daftar **Bookmarks** terbaru.
- **Mode Penjelajahan Pribadi (Private Browsing)**: Berubah otomatis ke tema ungu tua khas Firefox, tidak menyimpan riwayat/cookies/DOM storage, dan dilengkapi tab terpisah.
- **Multi-Tab Tray**: Pengelola tab grid 2 kolom dengan pemisah tab Normal & Private, pratinjau halaman, tombol `+` untuk tab baru, serta *Undo* saat menutup tab.
- **Enhanced Tracking Protection**: Memblokir domain iklan dan pelacak umum serta menampilkan jumlah pelacak yang diblokir per halaman.
- **Pencarian & Bilah Alamat Pintar**: Overlay input dengan saran otomatis dari Bookmarks dan History, serta pilihan mesin pencari (**Google, DuckDuckGo, Bing, Brave Search, Wikipedia**).
- **Fitur Browser Lengkap**: *Find in Page*, *Desktop Site toggle*, *Pull-to-Refresh*, *Downloads* (via `DownloadManager`), *Share URL*, *Fullscreen HTML5 video*, dan tema *Light / Dark / Follow System*.
- **Penyimpanan Lokal (Room Database)**: Bookmarks, History, Shortcuts, dan riwayat Downloads tersimpan aman secara lokal menggunakan Room + KSP.

## Stack Teknologi

- **Bahasa**: Kotlin
- **UI**: Android XML Layouts, ViewBinding, Material Components 3 (`DayNight`), ConstraintLayout, RecyclerView, SwipeRefreshLayout
- **Browser Engine**: Android `WebView` + `androidx.webkit`
- **Database**: Room (`runtime`, `ktx`, `ksp`)
- **Testing**: JUnit 4, Robolectric
- **CI/CD**: GitHub Actions

## Automated CI/CD (GitHub Actions)

Repositori ini dilengkapi 3 workflow otomatis di `.github/workflows/`:

1. **`android-ci.yml`** — Berjalan otomatis setiap `push` / `pull_request` ke `main` atau `master`:
   - Setup JDK 17 & Gradle Cache
   - Menjalankan unit test (`./gradlew :app:testDebugUnitTest`)
   - Build Debug APK (`./gradlew :app:assembleDebug`)
   - Mengunggah artefak **KotenBrowser-debug-apk** & laporan unit test
2. **`code-quality.yml`** — Menjalankan **Android Lint** (`./gradlew :app:lintDebug`) dan mengunggah laporan HTML.
3. **`android-release.yml`** — Berjalan otomatis saat push tag versi (misalnya `v1.0.0`) atau trigger manual (`workflow_dispatch`):
   - Jika GitHub Secrets penandatanganan tersedia, otomatis membangun **Signed Release APK & AAB** lalu membuat **GitHub Release**.
   - Jika secrets belum diatur, tetap membangun APK debug fallback agar pipeline tidak gagal.

### Konfigurasi GitHub Secrets untuk Signed Release

Tambahkan secret berikut di **Settings → Secrets and variables → Actions** pada repositori GitHub Anda:

| Secret | Keterangan |
| --- | --- |
| `KEYSTORE_BASE64` | Isi file `.jks` upload keystore yang di-encode Base64 (`base64 -w 0 my-upload-key.jks`) |
| `STORE_PASSWORD` | Password keystore |
| `KEY_PASSWORD` | Password alias key (`upload`) |

## Build Lokal

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```
