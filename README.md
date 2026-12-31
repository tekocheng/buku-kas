# Buku Kas

Aplikasi Android pencatatan kas offline untuk usaha kecil tanpa komputer kasir (carwash, laundry, bengkel, barbershop, warung, toko ATK, dan lainnya).

<p align="center">
  <img src="assets/buku-kas-promo.jpg" alt="Pratinjau aplikasi Buku Kas pada layar Kasir dan Rekap" width="420" />
</p>

## Unduh

Ambil `BukuKas-v1.0.2.apk` (R8 release-signed) dan `SHA256SUMS.txt` dari [Releases](https://github.com/tekocheng/buku-kas/releases/latest).

## Fitur

- **Kasir cepat:** pilih preset atau isi item manual, atur metode bayar (Tunai, QRIS, Transfer), lalu simpan dari panel bawah tanpa menggulir halaman.
- **Pencatatan biaya:** pisahkan pemasukan dan pengeluaran untuk melihat laba bersih harian.
- **20 template usaha (117 item):** Umum / Jasa, Cuci Kendaraan, Laundry, Bengkel, Barbershop, Kedai, Toko ATK & Fotokopi, Warung / Sembako, Konter HP, Kuliner PO, Warteg, Cuci Sepatu & Tas, Jastip, Jahit / Permak, Salon, Depot Air & Gas LPG, Toko Bangunan Kecil, Pet Shop, Rental, dan Gerobak. Dilengkapi kotak pencarian template.
- **Preset fleksibel:** tambah, ubah, sembunyikan sementara, atau hapus permanen. Kategori memakai teks bebas, dan riwayat transaksi lama tetap aman karena menyimpan salinan nama item.
- **Riwayat & rekap:** cari transaksi berdasarkan kode/plat/meja, item, atau pelanggan; filter per tanggal, tipe, dan metode bayar. Lihat ringkasan harian, mingguan, bulanan, atau rentang kustom beserta grafik batang dan porsi persentase metode bayar.
- **Nota WhatsApp & printer thermal:** bagikan nota lewat WhatsApp (`wa.me` atau share sheet) atau cetak ke printer Bluetooth ESC/POS 58mm dan 80mm (opsi potong kertas otomatis untuk printer auto-cutter).
- **Backup lokal & Google Drive:** ekspor/impor JSON (termasuk profil usaha, pratinjau jumlah data, pilihan gabung/ganti) dan ekspor CSV ramah Excel. Opsional sync otomatis ke Google Drive (`appDataFolder`, menyimpan 7 snapshot harian terbaru).
- **Ringan di HP lama:** geser antar tab lewat `HorizontalPager`, Material You (Monet) otomatis di Android 12+ dengan fallback palet teal/charcoal di Android 8–11, ABI `arm64-v8a` & `armeabi-v7a`, dan profil baseline bawaan library AndroidX Compose.

## Spesifikasi teknis

- Package ID: `id.kas.buku` (`id.kas.buku.debug` untuk build debug)
- Android: `minSdk 26` (Android 8.0+), `targetSdk 35`, `compileSdk 37`
- Stack: Kotlin, Jetpack Compose (Material 3), Room `2.8.5` + KSP `2.3.16`, Kotlinx Serialization, WorkManager `2.12.0`, Google Identity `AuthorizationClient` (`play-services-auth:22.0.0`) + `HttpURLConnection` REST (tanpa SDK Drive besar)

## Setup sync otomatis Google Drive

Tombol sync Google Drive memerlukan keystore rilis tetap dan OAuth Client ID Android di Google Cloud Console:

1. Buat keystore rilis di komputer lokal dan simpan salinan offline (jangan commit `.jks` ke repo):
   ```bash
   keytool -genkeypair -v -keystore release.jks -alias bukukas -keyalg RSA -keysize 2048 -validity 10000
   keytool -list -v -keystore release.jks -alias bukukas | grep SHA1
   ```
2. Isi 4 GitHub Secrets di `Settings → Secrets and variables → Actions`:
   - `ANDROID_KEYSTORE_BASE64` (hasil `base64 -w0 release.jks`)
   - `ANDROID_KEYSTORE_PASSWORD`
   - `KEY_ALIAS`
   - `KEY_PASSWORD`
3. Di [Google Cloud Console](https://console.cloud.google.com/):
   - Aktifkan Google Drive API.
   - Atur OAuth consent screen (External, scope `https://www.googleapis.com/auth/drive.appdata`, dan masukkan akun Gmail Anda ke Test users selama mode Testing).
   - Buat OAuth client ID bertipe Android dengan package `id.kas.buku` dan SHA-1 dari langkah 1.
4. Jalankan workflow manual `build-android.yml` dengan `build_mode = release-signed`.

## Skema versi

- Rilis stabil memakai `1.0.2` (override lewat env `APP_VERSION_NAME` dan `APP_VERSION_CODE`).
- Build CI/commit (`release-signed`, `version_name` kosong) menerbitkan prerelease `v1.0.2-ci.<commit_sejak_tag_stabil>.<short_sha>` (reset ke `1` setiap naik tag stabil `v*` baru, dengan `versionCode = <total_commit>` yang tetap naik) dan bisa dipilih di `Pengaturan → Pembaruan aplikasi` (`Stabil` / `CI`).

## Build & test

```bash
gradle --no-daemon --console=plain testDebugUnitTest assembleRelease -PallowDebugSigning=true
```

## Lisensi

[MIT License](LICENSE)
