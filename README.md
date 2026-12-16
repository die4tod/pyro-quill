# Pyro Quill

Aplikasi Android cetak struk thermal Bluetooth **58mm** untuk **UMKM, konter pulsa, agen transfer bank/e-wallet, dan loket pembayaran PPOB**.

Pindai screenshot bukti transaksi langsung dari galeri atau **Share dari WhatsApp / m-Banking**, rapikan otomatis memakai AI dengan **API Key milik Anda sendiri** (estimasi ~Rp 14/struk menggunakan `deepseek-flash`), lalu cetak ke printer thermal Bluetooth tanpa langganan bulanan, tanpa sistem kuota pihak ketiga, dan tanpa watermark.

---

## Tampilan Aplikasi

| Beranda | Riwayat | Printer | Pengaturan |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/home.jpg" width="200" alt="Beranda Pyro Quill" /> | <img src="docs/screenshots/history.jpg" width="200" alt="Riwayat Transaksi" /> | <img src="docs/screenshots/printer.jpg" width="200" alt="Koneksi Printer" /> | <img src="docs/screenshots/settings.jpg" width="200" alt="Pengaturan API Key" /> |

---

## Fitur Utama untuk UMKM

- **Scan Bukti Transfer Bank & E-Wallet:** Mengekstrak bank tujuan, rekening penerima, nama, nominal, tanggal, kode referensi, dan data pengirim.
- **Scan Token Listrik PLN Prabayar:** Membaca IDPEL, nomor meter, nama pelanggan, tarif/daya, kWh, serta mencetak **20 digit token** berukuran besar agar mudah dibaca pelanggan.
- **Scan Tagihan & PPOB (23 Kategori):** Mendukung PLN Pascabayar, PDAM, BPJS Kesehatan/TK, Telkom/IndiHome, Pulsa/Data, Top-up E-Wallet, Multifinance/Cicilan, PBB, Samsat, Pajak, Voucher Game, dan lainnya.
- **Share Langsung dari WhatsApp / m-Banking:** Klik *Bagikan (Share)* pada gambar bukti transfer menuju **Pyro Quill** — jenis struk terdeteksi otomatis dengan dialog konfirmasi.
- **5 Template Struk per Jenis + Tap-to-Edit:** Ketuk teks apa saja pada layar preview untuk edit cepat, atau buka form edit lengkap sebelum mencetak.
- **Biaya Admin Tetap & Bertingkat:** Atur biaya admin flat atau otomatis berdasarkan rentang nominal transaksi.
- **Profil Toko, Logo & Pengirim:** Cetak nama toko (normal/besar), alamat, footer, logo monochrome pada struk, serta daftar profil pengirim tersimpan.
- **Cetak Bluetooth ESC/POS & Bagikan Gambar:** Mendukung printer thermal Bluetooth Classic SPP 58mm (32 karakter) serta ekspor gambar struk untuk dikirim lewat WhatsApp.
- **Mode Terang & Mode Gelap:** Mengikuti sistem HP atau dapat diganti langsung dari layar utama dan pengaturan.

---

## Mulai Cepat (Pengguna UMKM)

1. Unduh file APK rilis dari halaman [**Releases**](../../releases).
2. Pasang APK di HP Android (jika muncul peringatan Play Protect karena pemasangan langsung di luar Play Store, pilih *Detail selengkapnya → Tetap instal*).
3. Buka tab **Pengaturan → AI & API Key (DeepSeek)**:
   - Masukkan **DeepSeek API Key** pribadi Anda (`sk-...`) dari [platform.deepseek.com](https://platform.deepseek.com).
   - Isi **Model AI** ke `deepseek-flash` (cepat dan hemat) atau `deepseek-chat`.
   - Ketuk **Test Koneksi API**, lalu tekan **Simpan Pengaturan**.
4. Pairing printer thermal 58mm melalui **Pengaturan Bluetooth HP**, lalu buka tab **Printer** di Pyro Quill untuk menghubungkannya dan coba **Test Print**.
5. Mulai pindai screenshot transaksi atau bagikan gambar langsung ke Pyro Quill, cek preview, lalu ketuk **Cetak**.

---

## Build dari Source (Developer)

### Prasyarat
- JDK 17 atau JDK 21
- Android SDK (`compileSdk 36`, `minSdk 24`, `targetSdk 35`)

### Langkah Build

1. Clone repositori dan buat `local.properties` di root proyek:
   ```properties
   sdk.dir=/path/to/Android/Sdk
   ```
2. Build APK Debug dan jalankan unit test:
   ```bash
   ./gradlew testDebugUnitTest assembleDebug
   ```
3. *(Opsional)* Untuk build **Release** yang ditandatangani, buat `keystore.properties` di root proyek (file ini otomatis diabaikan Git):
   ```properties
   storeFile=keystore/release.jks
   storePassword=PASSWORD_KEYSTORE_ANDA
   keyAlias=pyroquill
   keyPassword=PASSWORD_KEY_ANDA
   ```
   Lalu jalankan:
   ```bash
   ./gradlew assembleRelease
   ```

---

## Privasi & Keamanan

- **OCR Lokal di Perangkat:** Pembacaan teks dari gambar berjalan secara offline di HP melalui Google ML Kit Text Recognition (`on-device`).
- **Hanya Teks ke API AI Pilihan Anda:** Aplikasi hanya mengirim teks hasil OCR ke endpoint API AI yang Anda konfigurasi menggunakan API Key Anda sendiri — tanpa server perantara.
- **Penyimpanan Lokal:** Pengaturan toko, API Key, dan hingga 100 riwayat struk terakhir tersimpan lokal di penyimpanan internal aplikasi (`filesDir`).
