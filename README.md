# GaleriKu

Galeri foto dan video offline untuk Android, clean look dan modern.
Video diputar langsung di dalam galeri, tidak perlu pindah aplikasi.

Unduh APK terbaru dari halaman **Releases**.

## Fitur

- Grid foto + video per tanggal, badge durasi video, pinch untuk ubah kolom
- Pemutar video internal: double-tap maju/mundur 10 detik, kecepatan
  0,25×–2×, layar penuh, PiP
- Foto: pinch zoom, double-tap zoom, swipe antar media
- Album per folder, favorit, pencarian, filter foto/video, urut, pilih banyak
- Mode terang/gelap mengikuti sistem, bisa diatur manual
- Brankas sidik jari/PIN, folder tersembunyi
- Cari duplikat dan file besar, editor foto (putar/balik/potong)
- Kenangan, slideshow, sampah 30 hari di dalam aplikasi
- Animasi halus di semua layar (transisi, ripple, viewer membesar),
  ringan karena hanya transform + alpha

## Cara pasang

1. Unduh `GaleriKu-v1.2.apk` dari Releases ke HP (Android 10 ke atas).
2. Buka file-nya, izinkan pemasangan dari sumber tersebut bila diminta,
   ketuk **Instal**.
3. Buka GaleriKu, izinkan akses foto dan video.

Jadikan pembuka default: buka foto/video dari aplikasi File, pilih
GaleriKu, lalu **Selalu**.

## Izin dan privasi

Sepenuhnya offline: tanpa akun dan tanpa izin internet. Izinnya hanya
membaca foto dan video, plus sidik jari untuk membuka brankas.

Catatan brankas: file tersimpan di ruang privat aplikasi, tidak tampil di
galeri mana pun. Isinya ikut terhapus bila aplikasi dicopot, dan PIN yang
lupa tidak bisa dipulihkan.

## Build

Java programmatic tanpa library eksternal, build manual tanpa Gradle:

```bash
./build.sh
```

Membutuhkan JDK 17 dan Android SDK 34. Keystore penandatangan tidak
disertakan di repo; APK Release ditandatangani secara lokal.
