# GaleriKu v2.1 — Audit paritas v1–v1.6 + perbaikan + fitur baru

Audit menyeluruh semua fitur v1.0–v1.6 melawan kode v2.0. Package, tanda
tangan, dan data lama (favorit, brankas + PIN, folder tersembunyi, tema,
kolom grid) tetap sama — pasang menimpa versi sebelumnya. Tetap tanpa
izin internet.

## Bug dari HP asli (v2.0) — diperbaiki

- Chip filter "Favorit" tidak lagi membungkus vertikal huruf-per-huruf:
  baris chip sekarang bisa digeser menyamping dan label satu baris.
  Teruji Paparazzi di layar 360dp dengan font 1,3x.
- Grid foto bisa digeser lagi. Penyebabnya pendeteksi cubit kolom
  menelan semua geseran satu jari; sekarang hanya dua jari yang
  ditangkap, satu jari murni untuk scroll. Cubit kolom 2–5 tetap bisa.
- Ikon navigasi bawah outlined ringan (sudah sejak v2.0).

## Celah paritas v1.6 yang ditutup

- Tarik ke bawah di grid untuk memuat ulang (sebelumnya tidak terhubung).
- Banner "Akses terbatas" + tombol Kelola untuk izin foto pilihan
  Android 14.
- Masuk brankas ada pilihan **Salin saja / Pindah** (asli ke sampah),
  dari bar pilih-banyak maupun viewer. Brankas terkunci lagi saat
  aplikasi ditinggal.
- Pilih semua / Batalkan semua di Duplikat, File besar, dan Sampah.
- Kecepatan video 0,25x kembali (siklus 0,25–0,5–1–1,5–2x), seek
  menampilkan waktu tujuan saat digeser, spinner buffering, video
  gagal menawarkan Coba lagi, chrome viewer memudar saat video jalan.
- Keadaan kosong spesifik: pencarian tidak ketemu, favorit kosong.
- Haptik halus saat memilih, tahan untuk pilih, dan pindah tab.
- Posisi gulir grid dipertahankan saat pindah tab.
- Tahan item di brankas membuka opsi Pulihkan / Hapus permanen.
- Dialog hapus item brankas kini berkata jujur "permanen dari brankas".

## Fitur baru

- **Buka foto/video dari aplikasi File**: GaleriKu muncul di pilihan
  "Buka dengan" dan bisa dijadikan pembuka bawaan (pilih GaleriKu →
  Selalu, untuk foto dan video masing-masing sekali).
- Viewer: menu **Lainnya** di bar bawah seperti v1.6, **Jadikan
  wallpaper**, **Buka dengan aplikasi lain**, geser foto ke bawah
  untuk menutup, hati favorit berdenyut, salin nama + resolusi MP di
  Detail.
- Video: tombol bisukan, rasio PiP mengikuti video, layar penuh
  bolak-balik potret/lanskap, pengaturan **Putar video otomatis** dan
  **Ulangi video** di Lainnya.
- Pencarian juga cocok dengan nama bulan/tahun dan label tanggal
  (mis. "januari 2027", "kemarin").
- Duplikat: pilihan **Simpan terbaru / Simpan terlama**.
- File besar: ambang ≥10 / ≥50 / ≥100 MB.
- Kenangan: tombol **Acak lagi**.
- Statistik: ruang bebas HP + bilah pemakaian, dan ringkasan per tahun.
- Editor foto: kecerahan, kontras, saturasi (pratinjau langsung,
  diterapkan saat simpan salinan) dan putar kiri.
- PIN brankas salah 5 kali → terkunci 30 detik.
- Album dan folder tersembunyi menampilkan total ukuran; bar
  pilih-banyak menampilkan total ukuran terpilih.
- Splash screen berlogo di Android 12+, bagian Tentang di Lainnya.
- Performa: indeks grid tidak lagi O(n²), thumbnail menyesuaikan
  jumlah kolom, daftar terlihat dihitung sekali per perubahan.

## Checklist audit paritas (v1.0–v1.6 → v2.1)

- [x] Grid tanggal, album, favorit, cari/filter/urut 4 mode
- [x] Cubit kolom 2–5 + stepper proporsional, pilih banyak + bar melayang
- [x] Viewer geser mengikuti jari, cubit zoom titik jari, ketuk dua
      kali zoom 2,5x, geser bawah tutup
- [x] Video seek, ketuk dua kali sisi ±10 dtk, kecepatan, PiP, layar
      penuh, kontrol memudar, buffering/error
- [x] Brankas sidik jari/PIN 4–6 digit (format sama v1.6), salin/pindah,
      pulihkan, ganti PIN, terkunci saat ditinggal
- [x] Folder tersembunyi di semua layar + Urungkan
- [x] Duplikat hash sampel sama persis + tombol hapus melayang
- [x] File besar, kenangan hari-ini-tahun-lalu + acak 12, slideshow
      crossfade/Ken Burns/interval/acak
- [x] Sampah pulihkan/permanen melayang, hapus ke sampah + Urungkan,
      hapus permanen + pengaturan bawaan
- [x] Editor putar/balik/crop rasio + slider/undo/atur ulang, simpan
      salinan maks 4096px, asli tidak diubah
- [x] Tema A Putih Lapang / B Gelap Sinematik, Sistem/Terang/Gelap
- [x] Dialog Material modern mengikuti tema, sambutan sekali, izin
      terbatas, keadaan kosong/memuat, snackbar Urungkan
- [x] Ikon adaptif + monochrome, ikon dalam aplikasi satu keluarga
- [x] Tanpa izin internet; data lama terbaca apa adanya

Belum teruji di HP asli: rasa scroll/zoom, video, PiP, biometrik,
wallpaper, dan buka-dari-File perlu verdict setelah pasang.
