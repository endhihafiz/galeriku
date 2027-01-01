# GaleriKu v1.3 — Geser antar media mulus + zoom tidak bergeser sendiri

Fokus rilis ini dua keluhan viewer: geser kanan/kiri antar foto/video
yang patah-patah, dan zoom yang tiba-tiba bergeser sendiri.

## Yang baru

- **Geser halaman mengikuti jari 1:1.** Foto/video sebelumnya dan
  berikutnya tampil berdampingan selama digeser, bukan lagi lompat
  setelah fling. Lepas jari: halaman meluncur halus ke tujuan atau
  kembali, diputuskan dari jarak geser + kecepatan jari. Di ujung
  daftar ada efek rubber-band (melar lalu balik), tidak ada lagi
  toast "sudah paling akhir" saat menggeser.
- **Tidak ada kedip kosong saat pindah.** Halaman tetangga dimuat
  duluan (foto layar-penuh di latar, cache 6 terakhir; video tampil
  posternya), jadi saat halaman tujuan menetap gambarnya sudah siap.
- **Video ikut mulus.** Pemutar pindah dari SurfaceView ke
  TextureView supaya bisa digeser dengan transform GPU; rasio video
  tetap pas layar (tidak melar), poster tampil sampai frame pertama
  siap, video berhenti bersih saat pindah halaman. Double-tap
  ±10 detik, tap kontrol, PiP, dan layar penuh tetap seperti semula.
- **Zoom diperbaiki total.** Pinch menempel di titik jari: titik foto
  di bawah jari tetap di bawah jari, termasuk saat dua jari ikut
  bergerak. Tidak ada lompatan saat gesture mulai/selesai atau saat
  satu jari diangkat. Pan ter-clamp di tepi gambar dengan overscroll
  kecil yang settle halus. Pinch kembali mendekati 1x akan menetap
  tepat 1x di tengah tanpa bergeser.
- **Double-tap zoom ke titik yang diketuk** dengan animasi halus,
  double-tap lagi kembali pas layar.
- Geser halaman hanya aktif di skala tepat 1x; saat zoom, geser
  menggerakkan foto. Kontrol atas/bawah memudar selama menggeser
  halaman dan kembali setelah menetap; status kontrol
  tampil/sembunyi dipertahankan antar halaman.

## Teknis

- Versi 1.3 (versionCode 4), paket dan tanda tangan sama dengan
  v1.2, pasang langsung menimpa, favorit/pengaturan/brankas tetap.
- Ukuran APK ±117 KB, tetap tanpa izin internet. Animasi hanya
  transform + alpha, decode gambar di thread latar dengan
  downsample ke ukuran layar.
- Matematika gesture (anchor titik jari, kontinuitas clamp, ambang
  paging, rubber-band) diuji dengan simulasi numerik dan lolos.
- Belum teruji di HP asli (tidak ada emulator di VM): rasa mulus
  60fps dan zoom perlu verdict setelah dipasang.
