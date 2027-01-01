# GaleriKu v1.5 — Audit UX menyeluruh seperti aplikasi resmi

Fokus rilis ini pengalaman pakai di semua layar, termasuk perbaikan
proporsi dari screenshot perangkat asli.

## Tombol melayang (permintaan utama)

- **Duplikat & File besar:** tombol hapus sekarang melayang (FAB pill)
  di atas navigasi bawah, selalu terlihat saat menggulir, dengan
  jumlah terpilih dan total hemat, misalnya "Hapus 12 · hemat 48 MB".
  Bukan lagi bar statis di paling bawah daftar.
- **Sampah:** Pulihkan dan Hapus permanen juga melayang berpasangan.
  Hapus permanen kini minta konfirmasi dengan kata yang jelas.
- **Mode pilih banyak:** aksi Bagikan/Favorit/Brankas/Hapus pindah ke
  bar melayang selebar layar di jangkauan jempol; header tinggal
  jumlah terpilih dan Pilih semua/Batalkan semua.
- Ada Pilih semua/Batalkan semua di Duplikat, File besar, dan Sampah.
  Ruang aman di akhir daftar agar FAB tidak menutupi item terakhir.

## Proporsi diperbaiki (dari screenshot asli)

- Chip filter Semua/Foto/Video/Favorit sama tinggi persis 40dp,
  ikon+label sejajar tengah, tidak ada lagi chip Favorit melar
  vertikal. Total lebar chip muat di layar 360dp.
- Grid lebih rapat seperti galeri resmi: tepi 6dp, jarak antar ubin
  3dp, radius 12dp (≤3 kolom) / 8dp (4–5 kolom). Ubin 5 kolom kini
  hampir memenuhi lebar layar.
- Badge durasi video kecil satu baris di kanan bawah ubin
  (ikon play 11dp + durasi 11sp), tidak lagi membungkus "0: / 18".
- Header: judul 28sp satu baris, avatar 40dp, pencarian tepat 52dp
  dengan tombol × untuk menghapus kata kunci, ikon urut digambar
  ulang gaya Material.
- Segmented Sistem/Terang/Gelap: tiga bagian sama lebar 44dp,
  ikon+label tepat di tengah, tidak tumpang tindih.
- Kartu fitur lebih ramping (ubin ikon 44dp, padding 14/11dp),
  jarak antar seksi dan tombol stepper grid diperkecil.
- Navigasi bawah ±64dp: ikon 23dp, label 11,5sp, indikator 48dp.
- Semua tombol ikon+label dibangun sebagai baris ikon-teks sejajar,
  bukan compound drawable yang bisa melar/menumpuk di font besar.
- Skala tetap: judul 28sp, seksi 14sp, isi 14sp, chip 40dp,
  pencarian 52dp, kartu padding 16dp, target sentuh ≥48dp.

## Alur seperti aplikasi resmi

- Snackbar dengan aksi **Urungkan** setelah memindah ke sampah dan
  menyembunyikan/menampilkan folder.
- Keadaan kosong di semua layar: ikon + judul + penjelasan + aksi
  (cari tidak ketemu, favorit kosong, album, duplikat, file besar,
  sampah, brankas, kenangan).
- Keadaan memuat: galeri pertama kali, sampah, editor, dan spinner
  buffering video; video gagal diputar menawarkan Coba lagi.
- Kontrol viewer hilang otomatis setelah 3,5 detik saat video jalan,
  muncul lagi saat diketuk; seek menampilkan waktu tujuan.
- Tarik ke bawah di grid untuk memuat ulang; posisi gulir grid
  dipertahankan; tombol Kembali bertahap (hapus pencarian, batalkan
  pilihan, baru keluar layar).
- Haptik halus saat memilih, menghapus, dan berpindah tab.
- Aksesibilitas: deskripsi konten pada ubin, tombol ikon, tab,
  chip, baris daftar, dan kartu album; target sentuh ≥48dp.
- Izin foto terbatas (Android 14) menampilkan banner "Akses
  terbatas" dengan tombol Kelola. Layar sambutan sekali di awal.
- Tema mengikuti perubahan mode terang/gelap sistem secara langsung;
  PiP menyembunyikan kontrol dan memulihkannya saat kembali.
- Editor: spinner saat memuat, konfirmasi buang perubahan, alat
  edit ikon-di-atas-label sama lebar. Slideshow: kontrol memudar.
- Pindai duplikat menampilkan bilah progres persen.

Izin tidak berubah, tetap tanpa internet. Versi 1.5 (versionCode 6),
tanda tangan sama, pasang langsung menimpa versi sebelumnya.
