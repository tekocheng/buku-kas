# Buku Kas

Aplikasi Android offline-first untuk pencatatan pemasukan, pengeluaran, preset layanan bebas edit & hapus, rekap laporan, riwayat referensi/plat, nota (WhatsApp / printer thermal Bluetooth ESC/POS 58mm & 80mm), dan **sync otomatis Google Drive (`appDataFolder`)** untuk berbagai usaha kecil (UMKM).

- **Package ID:** `id.kas.buku` (debug: `id.kas.buku.debug`)
- **Stack:** Kotlin, Jetpack Compose (`HorizontalPager` + Material 3), Room `2.8.5` + KSP `2.3.16`, Kotlinx Serialization, WorkManager `2.12.0`, Google Identity `AuthorizationClient` (`play-services-auth:22.0.0`) + REST `HttpURLConnection` murni (tanpa SDK Drive besar).
- **Min/Target/Compile SDK:** `26` / `35` / `37`

## Setup Sync Otomatis Google Drive (OAuth)

1. Buat release keystore permanen di komputer lokal (simpan backup offline, **jangan** commit `.jks` ke git):
   ```bash
   keytool -genkeypair -v -keystore release.jks -alias bukukas -keyalg RSA -keysize 2048 -validity 10000
   keytool -list -v -keystore release.jks -alias bukukas | grep SHA1
   ```
2. Isi 4 GitHub Secrets di repo (`Settings → Secrets and variables → Actions`):
   - `ANDROID_KEYSTORE_BASE64` (`base64 -w0 release.jks`)
   - `ANDROID_KEYSTORE_PASSWORD`
   - `KEY_ALIAS` (`bukukas`)
   - `KEY_PASSWORD`
3. Di [Google Cloud Console](https://console.cloud.google.com/):
   - Aktifkan **Google Drive API**.
   - Konfigurasi **OAuth consent screen** (External, nama `Buku Kas`, support email, scope `https://www.googleapis.com/auth/drive.appdata`).
   - Buat **OAuth Client ID** bertipe **Android**: package `id.kas.buku` + `SHA-1` dari langkah 1. (Saat nanti di Play Store, tambahkan juga SHA-1 *App signing key* dari Play Console.)
4. Jalankan workflow manual `build-android.yml` dengan `build_mode = release-signed`.

## Versi

- Basis stabil: `1.0.0` (bisa dioverride via env `APP_VERSION_NAME` & `APP_VERSION_CODE`).
- Build CI/commit otomatis: `1.0.0-ci.<nomor_commit>.<short_sha>` dengan `versionCode = <nomor_commit>` (`fetch-depth: 0` di workflow CI).

## Build & test

```bash
gradle --no-daemon --console=plain testDebugUnitTest assembleRelease -PallowDebugSigning=true
```
