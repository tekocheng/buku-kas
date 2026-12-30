# Buku Kas

Aplikasi Android offline-first untuk pencatatan pemasukan, pengeluaran, preset layanan bebas edit & hapus, rekap laporan, riwayat referensi/plat, nota (WhatsApp / printer thermal Bluetooth ESC/POS 58mm & 80mm), dan backup cloud (Google Drive, OneDrive, Telegram, dll lewat Share Sheet + SAF) untuk berbagai usaha kecil (UMKM).

- **Package ID:** `id.kas.buku` (debug: `id.kas.buku.debug`)
- **Stack:** Kotlin, Jetpack Compose (Material 3), Room `2.8.5` + KSP `2.3.16`, Kotlinx Serialization
- **Min/Target/Compile SDK:** `26` / `35` / `37`

## Fitur utama v1.1.0

- **Multi-usaha:** kategori preset bebas (plus template opsional: Umum, Cuci Kendaraan, Laundry, Bengkel, Barbershop, Kedai) dan kolom referensi fleksibel (plat nomor, nomor nota, nomor meja).
- **Preset fleksibel:** tambah, ubah, nonaktifkan sementara (`Switch`), atau hapus permanen (aman untuk histori transaksi karena `serviceId` dibersihkan atomik sambil menyimpan snapshot nama).
- **Backup & Cloud (tanpa OAuth/internet):** simpan lokal via SAF (`JSON` / `CSV`) atau kirim langsung ke Google Drive, OneDrive, Dropbox, Telegram, WhatsApp via `FileProvider` Share Sheet. Dilengkapi indikator waktu backup terakhir. Kompatibel dengan backup JSON v1.0 dari aplikasi sebelumnya.
- **Kasir cepat:** panel simpan cepat menempel di bawah saat item/nominal terisi (tanpa perlu scroll panjang).

## Build & test

Build dijalankan via GitHub Actions workflow manual [`.github/workflows/build-android.yml`](.github/workflows/build-android.yml) (`workflow_dispatch`):

```bash
gradle --no-daemon --console=plain testDebugUnitTest assembleDebug
```

Setelah build CI pertama selesai, commit artifact `room-schemas` ke `app/schemas/` agar migrasi Room berikutnya dapat diverifikasi.
