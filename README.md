# GaleriKu 2.0

Galeri foto+video offline untuk Endhito. **Kotlin + Jetpack Compose
Material3 + Gradle**, video Media3 ExoPlayer, gambar Coil, tes visual
Paparazzi. Package `com.endhito.galeriku`, min Android 10 (API 29),
target API 34. Tanpa izin internet.

- Terang = A Putih Lapang (putih #F8FAFC, aksen biru #2563EB),
  gelap = B Gelap Sinematik (gelap #0F141B, aksen kuning #FBBF24),
  mengikuti sistem + override Sistem/Terang/Gelap.
- Grid tanggal, album, favorit, cari/filter/urut, cubit kolom 2-5,
  pilih banyak, viewer geser + zoom cubit/ketuk dua kali, video
  seek/kecepatan/PiP/layar penuh, brankas sidik jari/PIN, folder
  tersembunyi, duplikat, file besar, editor foto, kenangan, slideshow,
  sampah + hapus permanen, statistik.
- Data v1.x dipertahankan (SharedPreferences + berkas brankas sama).
- Build: `./gradlew assembleRelease` (keystore di luar repo via
  env `GALERIKU_KEYSTORE`). Tes visual: `./gradlew recordPaparazziDebug`.
- Workflow emulator GitHub manual saja (workflow_dispatch).
