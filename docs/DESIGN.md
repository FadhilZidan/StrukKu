# Bahasa desain "Kawung"

Arah ini dipilih dari tiga mockup (Warung Pop, Karcis, Kawung). StruKu dibuat hangat dan khas Indonesia.
Bentuk dan warnanya diambil dari batik kawung dan pewarna soga, bukan dari gaya "aplikasi AI" yang umum
seperti kaca buram, gradien ungu-biru, cahaya, dan ikon kilau.

## Palet (`ui/theme/Theme.kt`, objek `Sk`)

| Token | Hex | Dipakai untuk |
|---|---|---|
| Paper | #F6EFE0 | latar semua layar (gading) |
| Surface | #FFFAF0 | kartu, lembar, kolom isian |
| Fill | #ECDFC6 | trek meter, hari mendatang di grafik, tombol nonaktif |
| Ink | #1D2A5C | nila: teks utama, tombol utama, kepala Beranda, gelembung chat pengguna |
| Ink2 / Ink3 | #5A5C70 / #6F7082 | teks sekunder / placeholder (Ink3 hanya di atas Surface) |
| Rule / RuleStrong | #E6D9BF / #C9B892 | garis rambut kartu / garis input |
| Pen | #9A4F24 | soga: tombol Scan, tab aktif, tautan, puncak grafik |
| Paid | #2F6B47 | hijau daun: terkonfirmasi, pemasukan, aman |
| Stabilo | #F3CD5A | kunyit: sorotan kolom yang perlu dicek, angka di atas nila |
| Amber / Red | #8A5A00 / #A8322A | peringatan 80% / lewat anggaran, hapus |
| Motif | #34437A | garis pola kawung di atas nila |
| Camera | #141D44 | layar kamera |

Semua pasangan teks lolos kontras 4,5:1. Warna tidak pernah jadi satu-satunya penanda: kolom yang ragu
diberi sorotan dan label "cek", dan anggaran ditandai persen serta kata "lewat".

## Huruf

- **Fraunces** (serif, OFL) untuk judul layar dan nominal besar.
- **Plus Jakarta Sans** (Tokotype, Jakarta) untuk teks antarmuka. Angkanya memakai digit sejajar (tnum).
- **IBM Plex Mono** hanya untuk isi struk hasil OCR di layar Hasil scan.

## Komponen (`ui/components/Glass.kt`)

- **InkHeader**: kepala nila dengan pola kawung samar. Di Beranda, kartu ringkasan naik menimpa kepala ini.
  Bilah status ikut nila di Beranda dan Scan.
- **KawungPattern / KawungMark**: pola kawung yang digambar dari empat elips dan satu titik. Mark kecil soga
  dipakai di judul bagian, pemisah kartu ringkasan, dan sudut bingkai kamera.
- **ReceiptCard**: kartu ringkasan krem sudut 20dp, dibagi garis tipis dengan satu motif kawung.
- **Panel**: kartu krem sudut 18dp dengan garis rambut, tanpa bayangan.
- **Chip, Pill**: berbentuk pil. Tombol utama nila, tombol sekunder krem bergaris.
- **CategoryMark**: lingkaran warna kategori dengan ikon krem.
- **Navigasi bawah**: lembar krem dengan tombol Scan bulat soga yang menonjol di tengah. Tab aktif soga
  di atas pil lembut.

## Gerak

Hanya gerak yang memberi informasi:
- perpindahan layar pudar 160ms;
- meter dan angka mengisi sekali;
- garis kunyit saat OCR berjalan;
- struk tercetak saat memuat.

Tidak ada animasi berulang yang dekoratif, dan semuanya diam bila animasi sistem dimatikan.
