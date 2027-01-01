#!/usr/bin/env bash
# Tes visual GaleriKu di emulator: seed media, buka tiap layar, screenshot.
set -u
cd "$(dirname "$0")/../.."
mkdir -p screenshots dumps seed
PKG=com.endhito.galeriku

dismiss_anr() {
  adb shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1 || true
  adb pull /sdcard/window_dump.xml /tmp/dump.xml >/dev/null 2>&1 || true
  if grep -q "isn't responding" /tmp/dump.xml 2>/dev/null; then
    echo "menutup dialog ANR"
    tap_el text "Wait" || tap_el text "Close app" || true
    sleep 2
  fi
}

shot() {
  sleep "${2:-1}"
  dismiss_anr
  adb exec-out screencap -p > "screenshots/$1.png" || true
  adb shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1 || true
  adb pull /sdcard/window_dump.xml "dumps/$1.xml" >/dev/null 2>&1 || true
  echo "shot $1 $(stat -c%s "screenshots/$1.png" 2>/dev/null || echo 0) byte"
}

# Ketuk elemen berdasarkan teks persis / awalan content-desc.
# $1=mode(text|desc) $2=isi $3=pilih(awal|akhir menurut posisi Y)
tap_el() {
  adb shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1 || true
  adb pull /sdcard/window_dump.xml /tmp/dump.xml >/dev/null 2>&1 || true
  local xy
  xy=$(python3 - "$1" "$2" "${3:-awal}" <<'PY'
import re, sys
mode, want, pick = sys.argv[1], sys.argv[2], sys.argv[3]
try:
    xml = open('/tmp/dump.xml', encoding='utf-8', errors='ignore').read()
except Exception:
    sys.exit(0)
hits = []
for node in re.findall(r'<node[^>]*>', xml):
    text = re.search(r'text="([^"]*)"', node)
    desc = re.search(r'content-desc="([^"]*)"', node)
    bounds = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node)
    if not bounds:
        continue
    val = (text.group(1) if mode == 'text' and text else
           desc.group(1) if mode == 'desc' and desc else '')
    ok = (val == want) if mode == 'text' else val.startswith(want)
    if ok:
        x1, y1, x2, y2 = map(int, bounds.groups())
        if x2 > x1 and y2 > y1:
            hits.append(((x1 + x2) // 2, (y1 + y2) // 2))
if hits:
    hits.sort(key=lambda p: p[1])
    x, y = hits[-1] if pick == 'akhir' else hits[0]
    print(x, y)
PY
)
  if [ -n "$xy" ]; then
    echo "tap $1 '$2' di $xy"
    adb shell input tap $xy
    sleep 1
    return 0
  fi
  echo "TIDAK KETEMU: $1 '$2'"
  return 1
}

back() { adb shell input keyevent 4; sleep 1; }
swipe_up() { adb shell input swipe 540 1800 540 700 350; sleep 1; }
swipe_down() { adb shell input swipe 540 700 540 1800 350; sleep 1; }
double_tap() {
  adb shell input tap "$1" "$2"; sleep 0.12; adb shell input tap "$1" "$2"; sleep 1
}

echo "=== seed media ==="
python3 - <<'PY'
import math, os, struct, zlib
os.makedirs('seed', exist_ok=True)
def png(path, w, h, fn):
    raw = bytearray()
    for y in range(h):
        raw.append(0)
        for x in range(w):
            raw += bytes(fn(x, y))
    def chunk(t, d):
        c = struct.pack('>I', len(d)) + t + d
        return c + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)
    data = (b'\x89PNG\r\n\x1a\n'
            + chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 2, 0, 0, 0))
            + chunk(b'IDAT', zlib.compress(bytes(raw), 6))
            + chunk(b'IEND', b''))
    open(path, 'wb').write(data)
palettes = [(37,99,235),(245,158,11),(16,185,129),(236,72,153),
            (139,92,246),(14,165,233),(249,115,22),(34,197,94),
            (239,68,68),(99,102,241),(20,184,166),(217,70,239)]
for i, (r, g, b) in enumerate(palettes, 1):
    def fn(x, y, r=r, g=g, b=b, i=i):
        t = (x + y) / 1400.0
        ring = 40 if abs(math.hypot(x-300, y-380) - 150) < 18 else 0
        return (min(255, int(r*(1-t)+30*t)+ring),
                min(255, int(g*(1-t)+40*t)+ring),
                min(255, int(b*(1-t)+60*t)+ring))
    png(f'seed/foto-{i:02d}.png', 600, 800, fn)
# duplikat persis
import shutil
shutil.copy('seed/foto-01.png', 'seed/foto-01-salin.png')
shutil.copy('seed/foto-02.png', 'seed/foto-02-salin.png')
print('seed foto selesai')
PY
if command -v ffmpeg >/dev/null; then
  ffmpeg -y -loglevel error -f lavfi -i testsrc2=size=720x1280:rate=30:duration=8 \
    -c:v libx264 -pix_fmt yuv420p seed/video-01.mp4
  ffmpeg -y -loglevel error -f lavfi -i smptebars=size=1280x720:rate=30:duration=6 \
    -c:v libx264 -pix_fmt yuv420p seed/video-02.mp4
  # foto besar >10MB untuk layar File besar
  ffmpeg -y -loglevel error -f lavfi -i "nullsrc=s=3000x3000,geq=random(1)*255:128:128" \
    -frames:v 1 seed/foto-besar.jpg || true
fi
ls -lh seed/

adb shell mkdir -p /sdcard/Pictures/GaleriKuUji /sdcard/DCIM/Camera /sdcard/Pictures/Screenshots
adb push seed/foto-01.png seed/foto-02.png seed/foto-03.png seed/foto-04.png \
  seed/foto-05.png seed/foto-06.png seed/foto-01-salin.png seed/foto-02-salin.png \
  /sdcard/Pictures/GaleriKuUji/ >/dev/null
adb push seed/foto-07.png seed/foto-08.png seed/foto-09.png seed/foto-10.png \
  /sdcard/DCIM/Camera/ >/dev/null
adb push seed/foto-11.png seed/foto-12.png /sdcard/Pictures/Screenshots/ >/dev/null
[ -f seed/foto-besar.jpg ] && adb push seed/foto-besar.jpg /sdcard/DCIM/Camera/ >/dev/null
[ -f seed/video-01.mp4 ] && adb push seed/video-01.mp4 /sdcard/DCIM/Camera/ >/dev/null
[ -f seed/video-02.mp4 ] && adb push seed/video-02.mp4 /sdcard/Pictures/GaleriKuUji/ >/dev/null
adb shell cmd content call --uri content://media --method scan_volume --arg external_primary || true
for i in $(seq 1 20); do
  sleep 3
  N=$(adb shell content query --uri content://media/external/images/media --projection _display_name 2>/dev/null | grep -c "foto-" || true)
  echo "foto seed terindeks: $N"
  [ "${N:-0}" -ge 12 ] && break
  adb shell cmd content call --uri content://media --method scan_volume --arg external_primary || true
done

echo "=== pasang aplikasi ==="
adb install -r build/GaleriKu-ci.apk
adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES || true
adb shell pm grant $PKG android.permission.READ_MEDIA_VIDEO || true
adb shell cmd uimode night no || true
adb shell am start -n $PKG/.MainActivity
sleep 4
shot 00-awal-terang 0
tap_el text "Mulai" || true
shot 01-galeri-terang 2
for i in $(seq 1 25); do
  adb shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1 || true
  adb pull /sdcard/window_dump.xml /tmp/dump.xml >/dev/null 2>&1 || true
  grep -q 'content-desc="Foto foto-' /tmp/dump.xml && break
  echo "menunggu media terindeks ($i)"
  tap_el text "Muat ulang" || true
  sleep 3
done
shot 01b-galeri-terisi 1

echo "=== viewer foto + double-tap zoom ==="
if tap_el desc "Foto "; then
  adb shell input tap 540 1100; sleep 1
  shot 02-viewer-foto 0
  double_tap 540 1100
  shot 03-viewer-foto-zoom2x 0
  double_tap 540 1100
  shot 04-viewer-foto-zoom-kembali 0
  tap_el desc "Lainnya" akhir || true
  shot 05a-overflow-foto 1
  tap_el text "Edit foto" || true
  shot 05-editor 2
  back
  back
fi

echo "=== viewer video ==="
tap_el text "Galeri" akhir || true
if tap_el desc "Video "; then
  shot 06-viewer-video 2
  back
fi

adb shell am start -n $PKG/.MainActivity >/dev/null 2>&1 || true
sleep 2
echo "=== tab lain (terang) ==="
tap_el text "Album" akhir || true;   shot 07-album-terang 1
tap_el text "Favorit" akhir || true; shot 08-favorit-terang 1
tap_el text "Lainnya" akhir || true; shot 09-lainnya-terang 1
swipe_up;                            shot 10-lainnya-bawah-terang 0

echo "=== duplikat / file besar / brankas ==="
if tap_el text "Duplikat"; then tap_el text "Pindai duplikat" || true; shot 11-duplikat 5; back; fi
swipe_up
if tap_el text "File besar"; then shot 12-file-besar 2; back; fi
swipe_down; swipe_down
swipe_up
if tap_el text "Brankas"; then shot 13-brankas-pin 2; back; fi
back

echo "=== mode gelap ==="
adb shell cmd uimode night yes || true
sleep 2
tap_el text "Galeri" akhir || true;  shot 14-galeri-gelap 1
tap_el desc "Foto " || true
adb shell input tap 540 1100; sleep 1; shot 15-viewer-gelap 0
tap_el desc "Hapus" akhir || true;  shot 15a-dialog-hapus-gelap 1
tap_el text "Batal" || back
double_tap 540 1100;                 shot 16-viewer-zoom-gelap 0
back
tap_el text "Album" akhir || true;   shot 17-album-gelap 1
tap_el text "Lainnya" akhir || true; shot 18-lainnya-gelap 1
swipe_up;                            shot 19-lainnya-bawah-gelap 0

echo "=== dialog sambutan gelap ==="
adb shell pm clear $PKG || true
adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES || true
adb shell pm grant $PKG android.permission.READ_MEDIA_VIDEO || true
adb shell am start -n $PKG/.MainActivity
sleep 4
shot 20-sambutan-gelap 0
tap_el text "Mulai" || true
shot 21-galeri-gelap-akhir 1

ls -lh screenshots/
echo "SELESAI"
