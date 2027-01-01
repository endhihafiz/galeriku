# GaleriKu 1.5

Galeri foto+video offline untuk Endhito. Package `com.endhito.galeriku`,
min Android 10 (API 29), target API 34. Tanpa izin internet.

- Terang = mockup A Putih Lapang (putih #F8FAFC, aksen biru #2563EB),
  gelap = mockup B Gelap Sinematik (gelap #0F141B, aksen kuning #FBBF24),
  mengikuti sistem + override manual Sistem/Terang/Gelap.
- Splash circular reveal, animasi transform/opacity, hormati animator scale 0.
- Grid per tanggal, badge durasi, thumbnail cache LRU + pool latar, pinch kolom 2–5.
- Video internal MediaPlayer+SurfaceView: seek, double-tap ±10 dtk,
  kecepatan 0,25–2×, layar penuh (rotasi), PiP, swipe berikutnya.
- Foto pinch/double-tap zoom + swipe. Album per folder, favorit (SharedPreferences),
  cari/filter Semua-Foto-Video-Favorit, urut, pilih banyak (bagikan/hapus/favorit),
  detail, sampah MediaStore 30 hari (API 30+).
- Build manual tanpa Gradle (toolchain UangKu): `./build.sh`
  -> `~/workspace/your_files/galeri-hp/GaleriKu-v1.1.apk`.
  Java programmatic, tanpa library eksternal (bukan Compose/Media3 — lihat laporan).

- v1.1: brankas sidik jari/PIN (ruang privat + VaultProvider untuk berbagi),
  folder tersembunyi, duplikat (hash sampel), file besar, editor foto
  (putar/balik/potong rasio, simpan salinan), kenangan + slideshow,
  sampah in-app (QUERY_ARG_MATCH_TRASHED, pulihkan/hapus permanen).
  Changelog: `~/workspace/your_files/galeri-hp/CHANGELOG-v1.1.md`.

- v1.2: animasi halus (transisi, indikator nav meluncur, stagger grid).
- v1.3: geser antar media mengikuti jari 1:1 + zoom focal-anchored.
- v1.5: ikon profesional — adaptive icon (gunung + matahari + play,
  monochrome themed icon) dan satu keluarga ikon vektor grid 24dp
  gaya Material Symbols di semua layar, tanpa emoji/glyph.
  Pratinjau: `pratinjau-ikon-v1.5.png`. Changelog: `CHANGELOG-v1.5.md`.
