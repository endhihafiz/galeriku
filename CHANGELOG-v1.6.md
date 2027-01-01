# GaleriKu v1.6

- **Double-tap zoom foto diperbaiki**: sebelumnya animasi zoom langsung
  dibatalkan event sentuh berikutnya, jadi klik 2x terasa tidak bekerja.
  Sekarang klik 2x memperbesar 2,5x ke titik yang diketuk, klik 2x lagi
  kembali pas layar. Video tetap double-tap kiri/kanan = -10/+10 detik.
- **Viewer didesain ulang seperti galeri resmi**: bilah atas gradasi dengan
  tanggal + album (bukan nama berkas) dan menu titik tiga; bawah satu baris
  aksi Favorit, Bagikan, Hapus, Lainnya. Brankas, Slideshow, Detail, Edit,
  kecepatan, layar penuh, dan PiP pindah ke menu Lainnya. Video: tombol
  -10, putar/jeda besar di tengah, +10, dan seek bar ringkas di atas baris
  aksi. Kontrol tidak lagi menumpuk empat baris menutupi video.
- **Stepper kolom grid proporsional**: tombol minus/plus lingkaran 40dp
  sama besar, ikon tepat di tengah, angka tabular di tengah, tombol redup
  saat di batas minimum/maksimum.
- **Tes visual otomatis (GitHub Actions)**: setiap push menjalankan emulator
  Android sungguhan, membuka semua layar terang/gelap, dan menyimpan
  screenshot sebagai artefak untuk diperiksa sebelum rilis.
- **Semua dialog Material**: sudut membulat 28dp, warna permukaan
  mengikuti tema terang/gelap, tipografi rapi, tombol aksen, dialog
  sambutan berlogo. Tidak ada lagi kotak putih polos di mode gelap.
- **Pilihan hapus permanen**: dialog hapus menawarkan "Ke sampah" atau
  "Hapus permanen" (dengan konfirmasi peringatan tidak bisa diurungkan),
  juga di menu Lainnya viewer. Ada pengaturan "Hapus langsung permanen"
  di Lainnya bila ingin permanen jadi bawaan.
