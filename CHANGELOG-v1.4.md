# GaleriKu v1.4 — Ikon profesional seperti aplikasi resmi

Fokus rilis ini ikonografi dan perbaikan foto bergetar saat digeser.

## Yang baru

- **Ikon aplikasi baru.** Adaptive icon (foreground + background)
  dengan tanda gunung putih, matahari amber, dan segitiga play di
  atas gradasi biru — melambangkan foto sekaligus video. Ada versi
  bulat, PNG semua densitas untuk launcher lama, dan ikon
  monochrome untuk themed icon Android 13+. Logo yang sama dipakai
  di splash, layar izin, dan bagian Tentang.
- **Satu keluarga ikon vektor dalam aplikasi.** Semua ikon digambar
  sendiri sebagai path di grid 24dp, stroke 1,9, ujung membulat,
  gaya Material Symbols: Galeri, Album, Favorit, Lainnya, cari,
  bagikan, hapus, info, play/pause, sebelumnya/berikutnya,
  mundur/maju 10 detik, layar penuh, PiP, kecepatan, kembali,
  tutup, centang, gembok brankas, tampil/sembunyi, duplikat,
  file besar, editor, slideshow, sampah, pengaturan
  (Sistem/Terang/Gelap), urut, filter foto/video, putar, balik,
  urungkan, acak, dan lainnya.
- Ikon konsisten ukuran dan posisinya: tombol ikon 44dp dengan
  ikon 24dp tepat di tengah, ikon menu di ubin 48dp, badge video
  dan hati favorit di grid memakai ikon vektor. Warna mengikuti
  tema terang (biru) dan gelap (kuning), kontras terbaca di
  kedua tema dan di atas foto/video.

- **Foto tidak bergetar lagi saat digeser.** Penyebabnya koordinat
  sentuh dihitung relatif terhadap halaman yang ikut bergerak,
  sehingga posisi halaman berosilasi mengikuti dirinya sendiri.
  Sekarang drag memakai koordinat mentah layar dari titik awal
  sentuh, translation float tanpa pembulatan/layout, hardware
  layer selama drag, dan ganti bitmap ditunda sampai geseran
  selesai. Berlaku untuk foto dan video.

## Teknis

- Versi 1.4 (versionCode 5), paket dan tanda tangan sama dengan
  v1.3, pasang langsung menimpa, favorit/pengaturan/brankas tetap.
- Ukuran APK ±146 KB, tetap tanpa izin internet.
- Ikon digambar programmatic (`Icons.java`), tanpa library
  eksternal dan tanpa aset emoji.
- Belum teruji di HP asli (tidak ada emulator di VM): tampilan
  ikon di launcher dan di dalam aplikasi perlu verdict setelah
  dipasang.
