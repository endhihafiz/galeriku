# GaleriKu v1.2 — Animasi halus

Fokus rilis ini gerak: kaya tapi ringan. Semua animasi hanya memakai
transform + alpha (diolah GPU), tanpa animasi layout, dan otomatis mati
bila skala durasi animator sistem diatur 0.

## Yang baru

- Transisi antar tab dan masuk album/sub-layar: geser searah urutan tab
  + fade, header menyusul halus; isi album/pengaturan muncul berjenjang.
- Indikator pill di navigasi bawah meluncur ke tab aktif, ikon tab aktif
  memantul kecil, warna label bertransisi.
- Grid: baris pertama muncul berjenjang (fade + naik + membesar sedikit),
  hanya saat layar dibuka, tidak berulang saat scroll. Ubin, kartu album,
  chip, tombol, dan baris menu punya ripple + menyusut halus saat ditekan.
- Pencarian membesar halus saat masuk layar dan saat difokuskan; ganti
  filter membuat grid crossfade.
- Viewer: foto/video terbuka membesar seperti dari ubin yang diketuk,
  tertutup menyusut memudar; geser antar media bertransisi searah;
  kontrol atas/bawah meluncur saat disembunyikan/dimunculkan.
- Double-tap seek: petunjuk ±10 detik memantul masuk lalu memudar.
- Favorit: tombol memantul, hati besar meledak di tengah lalu melayang hilang.
- Dialog (urut, hapus, detail, PIN, brankas, dll) naik halus dari bawah
  dengan scrim memudar; bar pilih-banyak meluncur turun; tombol hapus
  terpilih naik dari bawah.
- Slideshow dan editor foto terbuka/tertutup dengan fade + geser halus;
  splash circular reveal diperhalus timing dan easing-nya.

## Teknis

- Versi 1.2 (versionCode 3), paket dan tanda tangan sama dengan v1.1,
  jadi pasang langsung menimpa, favorit/pengaturan/brankas tetap.
- Ukuran APK ±113 KB, tetap tanpa izin internet.
- Belum teruji di HP asli (tidak ada emulator di VM): kelancaran 60fps
  dan rasa animasinya perlu verdict setelah dipasang.
