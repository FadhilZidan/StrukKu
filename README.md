# StruKu — aplikasi Android (MVP)

Pencatat keuangan otomatis: scan struk, baca notifikasi e-wallet, share screenshot, dan ketik bebas,
semuanya masuk ke satu kotak masuk untuk dikonfirmasi. Mengikuti PRD v0.1 dan desain prototipe v3
(glassmorphism + OLED gelap, biru #3B82F6, Plus Jakarta Sans).

## Cara membuka dan menjalankan

1. Buka **Android Studio** (versi terbaru), pilih **File > Open**, lalu pilih folder `StruKu` ini
   (folder yang berisi `settings.gradle.kts`).
2. Tunggu **Gradle Sync** selesai. Pertama kali akan mengunduh Gradle 8.13 dan library (butuh internet).
   Bila diminta memasang **Android SDK Platform 35**, klik tautan *Install* yang muncul.
   Bila Android Studio menawarkan *upgrade* Android Gradle Plugin, boleh diterima.
3. Pilih perangkat: HP Android (aktifkan *USB debugging*) atau emulator (Device Manager > buat
   perangkat dengan API 26 ke atas).
4. Klik **Run ▶** (konfigurasi `app`).

Tips mencoba di emulator tanpa kamera: di layar Scan tekan **"Coba struk contoh"**, dan di Beranda tekan
**"Muat data contoh"** untuk mengisi dashboard dengan data persona Rina.

Menjalankan uji unit parser: klik kanan folder `app/src/test` > **Run 'Tests in ...'**, atau
`gradlew test` dari terminal.

## Yang sudah berfungsi

| Fitur PRD | Status |
|---|---|
| F-01 Scan struk kamera | ML Kit Document Scanner (deteksi tepi otomatis) atau kamera CameraX, mode struk panjang 2–3 foto, OCR di perangkat, kolom ragu ditandai kuning |
| F-02 Baca notifikasi bank & e-wallet | `NotificationListenerService`, templat GoPay/OVO/DANA/ShopeePay/BCA/livin' yang bisa diganti lewat file JSON, OTP & promo diabaikan, pilihan aplikasi bisa diubah di Privasi |
| F-03 Share screenshot | StruKu muncul di menu Bagikan (satu atau banyak gambar) |
| F-04 Ketik bebas | "kopi 25k, parkir 5rb", "25.000", "1,5jt", "dua puluh lima ribu"; awali "+" untuk pemasukan |
| F-05 Kategori yang belajar | Koreksi kategori disimpan sebagai aturan merchant dan dipakai lagi |
| F-06 Deteksi duplikat | Nominal sama dalam 15 menit → kartu kuning Gabung / Pisah; struk yang cocok dengan notifikasi digabung |
| F-07 Kotak masuk | Geser kanan atau tombol centang untuk konfirmasi, ketuk untuk edit, chip keyakinan, konfirmasi otomatis >95% (opsional) |
| F-08 Dashboard & anggaran | Kartu struk ringkasan bulanan, 5 kategori teratas, anggaran per kategori, prediksi akhir bulan |
| F-09 Keamanan & data | Database terenkripsi SQLCipher (kunci di Android Keystore), kunci sidik jari/wajah/PIN, backup terenkripsi kata sandi (bisa disimpan ke Google Drive lewat jendela simpan) + pulihkan, ekspor CSV, hapus semua data |
| Tanya StruKu | Angka selalu dihitung dari database lokal (`domain/Ask.kt`). Mode cloud + Firebase: pertanyaan bebas diubah Gemini jadi kueri JSON (metric, periode, kategori, merchant), untuk semua pengguna. Offline: paham bahasa sehari-hari, singkatan, salah ketik, "kemarin", "minggu lalu", "7 hari terakhir", nama bulan, nama merchant dari riwayatmu. Bisa: total, paling boros, paling sering, berapa kali, termahal, rata-rata per hari, dibanding periode lalu, anggaran, langganan, pemasukan, sisa uang, saran hemat, daftar transaksi. Bila Gemini gagal (App Check, model, kuota, internet), jawaban tetap keluar dari pemahaman offline dengan keterangan sebabnya |
| Input suara (v1.1) | Tombol mikrofon di Catat cepat dan Tanya StruKu (pengenal suara Android, bahasa Indonesia) |
| Riwayat & pencarian | Semua transaksi per hari, cari merchant/catatan/nominal ("kopi 25rb"), filter kategori, sumber, jenis |
| Peringatan anggaran | Notifikasi lokal di 80% dan 100% (sekali per kategori per bulan), dicek WorkManager tiap 12 jam dan setelah transaksi berubah |
| Saran anggaran otomatis | Muncul setelah 14 hari data: rata-rata harian × 30, dibulatkan ke Rp50.000 |
| Langganan rutin | Deteksi otomatis (mingguan/bulanan/tahunan, nominal mirip) plus layanan yang dikenal (Netflix, Spotify, Paylater/cicilan seperti Kredivo, SPayLater, GoPayLater), dikelompokkan per jenis, tanggal tagihan berikutnya |
| Split bill per menu | Dari hasil scan ("Simpan & split bill per menu"), layar transaksi, atau pintasan Beranda: tambah teman, ketuk menu yang dipesan tiap orang (satu menu bisa dibagi), pajak & service dibagi proporsional, total per orang pas sampai rupiah, "Kirim ke WhatsApp" per orang atau ringkasan ke grup. Rincian menu tersimpan di transaksi (database v2, migrasi tanpa menghapus data) |
| Rekap bulanan "Wrapped" | Cerita 5 halaman: julukan, total, kategori, merchant favorit ("Kopi Senja 12×"), sisa uang; "Bagikan ke story" membuat gambar 1080×1920 bergaya Kawung |
| Widget + tile | Widget layar utama (total bulan ini, Scan, Catat cepat) dan tile Quick Settings "Scan struk" |
| Backup otomatis | Harian/mingguan ke satu file terenkripsi pilihanmu. Pilih folder Google Drive di jendela simpan, aplikasi Drive yang mengunggah (tanpa login Google di StruKu) |
| Premium | Google Play Billing (langganan `struku_premium`): scan & anggaran tanpa batas. Build debug punya "Mode uji Premium" |

## Mengaktifkan AI cloud, Remote Config, Crashlytics (opsional, ±5 menit)

Tanpa langkah ini aplikasi tetap bisa di-build dan berjalan offline penuh. Semua kode Firebase sudah ada
dan otomatis aktif begitu file konfigurasinya dipasang.

1. Buka https://console.firebase.google.com → **Add project** (Analytics boleh dimatikan).
2. **Add app → Android**, package name `id.struku.app`. Unduh `google-services.json`, taruh di folder `app/`.
3. Menu **AI Logic** (Build → AI Logic) → **Get started** → pilih **Gemini Developer API** (paket gratis cukup).
4. Menu **Crashlytics** → **Enable**. Menu **Remote Config** → tidak wajib diisi.
5. Di Android Studio: **Sync Project with Gradle Files**, lalu Run. Di aplikasi: Privasi → nyalakan **Pakai bantuan AI lewat internet**.

Kunci Remote Config yang dibaca StruKu (semuanya opsional):
- `gemini_model`: nama model, bawaan `gemini-3.5-flash-lite`. Bila model dihentikan Google ("no longer available"), aplikasi otomatis mencoba model yang disarankan pesan error, lalu `gemini-3.5-flash`, `gemini-flash-lite-latest`, `gemini-flash-latest`.
- `notification_templates`: JSON templat notifikasi (format sama dengan `NotificationTemplates.toJson`), disinkronkan harian.

Teks struk dan notifikasi selalu disamarkan (`domain/Redactor.kt`) sebelum dikirim, dan Gemini hanya dipanggil untuk
kolom yang ragu. API key tidak ada di dalam aplikasi; Firebase yang mengelolanya. Untuk rilis publik, aktifkan juga App Check.

### App Check di build debug

Build rilis selalu memakai Play Integrity. Untuk build debug ada tiga pilihan (semuanya di `local.properties`, tidak ikut git):

| Pilihan | Caranya | Cocok untuk |
|---|---|---|
| Token acak (bawaan) | Salin token di Privasi → Lanjutan, daftarkan di Firebase Console → App Check → Apps → ⋮ → Manage debug tokens | Satu HP, jarang pasang ulang |
| Token tetap | `struku.appCheckDebugToken=<uuid yang sudah didaftarkan>` lalu build ulang. Semua HP dan pasang ulang memakai token yang sama | Tim, sering pasang ulang |
| Tanpa App Check | `struku.appCheck=off` (atau sakelar di Privasi → Lanjutan, berlaku setelah app dibuka ulang), lalu di Firebase Console → App Check → APIs → Firebase AI Logic pilih **Unenforced** | Uji cepat tanpa token. Kembalikan ke Enforced sebelum rilis |

## Mengaktifkan Premium (saat rilis ke Play Store)

1. Unggah aplikasi ke jalur **Internal testing** di Play Console.
2. **Monetize → Subscriptions → Create**, Product ID `struku_premium`, tambahkan base plan bulanan.
3. Tambahkan akunmu sebagai **License tester**. Tombol langganan di layar Premium akan muncul dengan harganya.

Catatan keamanan:
- Kunci aplikasi muncul saat StruKu dibuka atau setelah lebih dari 30 detik di latar belakang.
- Kata sandi backup manual tidak disimpan di mana pun. Kata sandi backup otomatis disimpan terbungkus Android Keystore di HP ini. Lupa kata sandi = backup tidak bisa dibuka di HP lain.
- Mengganti database ke versi terenkripsi menghapus database lama tanpa enkripsi (`struku.db`) dari versi pertama.

## Desain

Bahasa desain "Kawung" (nila, gading, soga, pola batik kawung, huruf Fraunces) dijelaskan di [docs/DESIGN.md](docs/DESIGN.md). Token warna ada di `ui/theme/Theme.kt` (`Sk`), komponen dasar di `ui/components/Glass.kt`. Huruf Fraunces dan IBM Plex Mono berlisensi SIL OFL (lihat `licenses/`).

## Struktur

```
app/src/main/java/id/struku/app/
├── MainActivity.kt, StruKuApp.kt   # entry point, terima share sheet, wadah dependensi
├── data/       # Room (transaksi, anggaran, aturan merchant), DataStore, Repository
├── domain/     # parser struk, notifikasi, ketik bebas, kategori, asisten, format Rupiah
├── ai/         # OCR ML Kit + ekstraktor (lokal / Gemini)
├── cloud/      # Firebase opsional: Gemini, Remote Config, Crashlytics
├── billing/    # Google Play Billing untuk Premium
├── work/       # WorkManager: peringatan anggaran, sinkron templat, backup otomatis
├── widget/     # widget layar utama + tile Quick Settings
├── notif/      # pembaca notifikasi pembayaran + penyimpan templat
├── security/   # kunci Keystore untuk SQLCipher, kunci biometrik/PIN, enkripsi backup
└── ui/         # tema, komponen kaca, navigasi, 10 layar Compose
```

Stack: Kotlin 2.1, Jetpack Compose (BOM 2025.05), Material 3, Navigation Compose, Room 2.7 + KSP,
DataStore, CameraX 1.4, ML Kit Text Recognition. minSdk 26, targetSdk 35.

Font Plus Jakarta Sans memakai lisensi SIL Open Font License (`licenses/PlusJakartaSans-OFL.txt`).
