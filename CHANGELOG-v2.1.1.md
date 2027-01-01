# GaleriKu v2.1.1

- Perbaikan: foto di viewer bisa digeser next/previous lagi. Detektor zoom lama (`detectTransformGestures`) menelan geseran satu jari sehingga HorizontalPager tidak menerima swipe. Sekarang satu detektor khusus: 1 jari dominan horizontal saat skala 1 diteruskan ke pager, pan hanya saat zoom, geser ke bawah untuk tutup hanya saat dominan vertikal, cubit dua jari tetap zoom focal-anchored.
