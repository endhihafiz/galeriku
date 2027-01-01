package com.endhito.galeriku;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * Keluarga ikon vektor GaleriKu: grid 24dp, stroke 1,9, ujung membulat,
 * gaya Material Symbols. Semua digambar sendiri sebagai path agar konsisten
 * di tema terang/gelap dan tidak bergantung emoji/glyph font.
 */
final class Icons {
    private Icons() {}

    static Drawable get(String name, int color, int sizePx) {
        return new IconDrawable(name, color, sizePx, false);
    }

    static Drawable filled(String name, int color, int sizePx) {
        return new IconDrawable(name, color, sizePx, true);
    }

    /** Logo aplikasi: ubin gradasi biru, gunung putih, matahari amber, segitiga play. */
    static Drawable logo(int sizePx) {
        return new Drawable() {
            @Override public void draw(Canvas c) {
                Rect b = getBounds();
                float w = b.width(), h = b.height();
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom,
                        new int[]{Color.parseColor("#1D4ED8"),
                                Color.parseColor("#2563EB"),
                                Color.parseColor("#0EA5E9")},
                        new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
                c.drawRoundRect(new RectF(b), w * 0.24f, h * 0.24f, p);
                p.setShader(null);
                // matahari
                p.setColor(Color.parseColor("#FBBF24"));
                c.drawCircle(b.left + w * 0.695f, b.top + h * 0.305f, w * 0.105f, p);
                // gunung belakang (lebih transparan)
                p.setColor(Color.argb(120, 255, 255, 255));
                Path back = new Path();
                back.moveTo(b.left + w * 0.16f, b.top + h * 0.78f);
                back.lineTo(b.left + w * 0.43f, b.top + h * 0.44f);
                back.lineTo(b.left + w * 0.60f, b.top + h * 0.62f);
                back.lineTo(b.left + w * 0.70f, b.top + h * 0.52f);
                back.lineTo(b.left + w * 0.86f, b.top + h * 0.78f);
                back.close();
                c.drawPath(back, p);
                // gunung depan
                p.setColor(Color.WHITE);
                Path front = new Path();
                front.moveTo(b.left + w * 0.13f, b.top + h * 0.80f);
                front.lineTo(b.left + w * 0.38f, b.top + h * 0.50f);
                front.lineTo(b.left + w * 0.52f, b.top + h * 0.65f);
                front.lineTo(b.left + w * 0.63f, b.top + h * 0.55f);
                front.lineTo(b.left + w * 0.88f, b.top + h * 0.80f);
                front.close();
                c.drawPath(front, p);
                // segitiga play di lembah gunung (warna biru, terbaca sebagai video)
                p.setColor(Color.parseColor("#1D4ED8"));
                Path play = new Path();
                float cx = b.left + w * 0.505f, cy = b.top + h * 0.705f, r = w * 0.075f;
                play.moveTo(cx - r * 0.62f, cy - r);
                play.lineTo(cx + r * 0.95f, cy);
                play.lineTo(cx - r * 0.62f, cy + r);
                play.close();
                c.drawPath(play, p);
            }
            @Override public void setAlpha(int a) {}
            @Override public void setColorFilter(ColorFilter f) {}
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
            @Override public int getIntrinsicWidth() { return sizePx; }
            @Override public int getIntrinsicHeight() { return sizePx; }
        };
    }

    private static class IconDrawable extends Drawable {
        private final String name;
        private final int color;
        private final int size;
        private final boolean filled;

        IconDrawable(String name, int color, int size, boolean filled) {
            this.name = name; this.color = color; this.size = size; this.filled = filled;
        }

        @Override public int getIntrinsicWidth() { return size; }
        @Override public int getIntrinsicHeight() { return size; }
        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(ColorFilter f) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            float s = Math.min(b.width(), b.height()) / 24f;
            float ox = b.centerX() - 12f * s, oy = b.centerY() - 12f * s;
            Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(1.9f * s);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            stroke.setColor(color);
            Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
            fill.setStyle(Paint.Style.FILL);
            fill.setColor(color);
            c.save();
            c.translate(ox, oy);
            c.scale(s, s);
            drawIcon(c, stroke, fill);
            c.restore();
        }

        private Path path(float... pts) {
            Path p = new Path();
            p.moveTo(pts[0], pts[1]);
            for (int i = 2; i < pts.length; i += 2) p.lineTo(pts[i], pts[i + 1]);
            return p;
        }

        private void roundRect(Canvas c, Paint p, float l, float t, float r, float b, float rad) {
            c.drawRoundRect(new RectF(l, t, r, b), rad, rad, p);
        }

        private void drawIcon(Canvas c, Paint st, Paint fl) {
            switch (name) {
                case "gallery": // bingkai foto + gunung + matahari
                    roundRect(c, st, 3, 4, 21, 20, 3);
                    c.drawCircle(8.6f, 9.2f, 1.7f, fl);
                    c.drawPath(path(4.5f, 18.5f, 10f, 12.5f, 13.5f, 15.5f,
                            16f, 13f, 19.5f, 18.5f), st);
                    break;
                case "albums": // tumpukan album
                    c.drawPath(path(7, 4, 19, 4, 21, 6, 21, 16), st);
                    roundRect(c, st, 3, 7, 17, 20, 3);
                    c.drawCircle(7.2f, 11.4f, 1.4f, fl);
                    c.drawPath(path(4.5f, 18.5f, 8.5f, 14.5f, 11f, 16.5f,
                            13f, 15f, 15.5f, 18.5f), st);
                    break;
                case "heart": {
                    Path p = new Path();
                    p.moveTo(12, 20.2f);
                    p.cubicTo(5, 15.8f, 3.2f, 12.2f, 3.2f, 8.9f);
                    p.cubicTo(3.2f, 6.1f, 5.3f, 4.2f, 7.9f, 4.2f);
                    p.cubicTo(9.7f, 4.2f, 11.2f, 5.2f, 12, 6.6f);
                    p.cubicTo(12.8f, 5.2f, 14.3f, 4.2f, 16.1f, 4.2f);
                    p.cubicTo(18.7f, 4.2f, 20.8f, 6.1f, 20.8f, 8.9f);
                    p.cubicTo(20.8f, 12.2f, 19, 15.8f, 12, 20.2f);
                    p.close();
                    c.drawPath(p, filled ? fl : st);
                    break;
                }
                case "more":
                    c.drawCircle(5, 12, 1.7f, fl);
                    c.drawCircle(12, 12, 1.7f, fl);
                    c.drawCircle(19, 12, 1.7f, fl);
                    break;
                case "more_vert":
                    c.drawCircle(12, 5, 1.7f, fl);
                    c.drawCircle(12, 12, 1.7f, fl);
                    c.drawCircle(12, 19, 1.7f, fl);
                    break;
                case "search":
                    c.drawCircle(10.8f, 10.8f, 6.3f, st);
                    c.drawLine(15.6f, 15.6f, 20.5f, 20.5f, st);
                    break;
                case "share": // bagikan gaya Android: simpul + garis
                    c.drawCircle(6, 12, 2.6f, st);
                    c.drawCircle(17.5f, 5.5f, 2.6f, st);
                    c.drawCircle(17.5f, 18.5f, 2.6f, st);
                    c.drawLine(8.3f, 10.7f, 15.2f, 6.8f, st);
                    c.drawLine(8.3f, 13.3f, 15.2f, 17.2f, st);
                    break;
                case "trash":
                    c.drawPath(path(4.5f, 6.5f, 19.5f, 6.5f), st);
                    c.drawPath(path(9.5f, 6.5f, 9.5f, 4.5f, 14.5f, 4.5f, 14.5f, 6.5f), st);
                    c.drawPath(path(6, 6.5f, 6.8f, 19.2f, 8, 20.5f, 16, 20.5f,
                            17.2f, 19.2f, 18, 6.5f), st);
                    c.drawLine(10, 10.5f, 10.3f, 16.5f, st);
                    c.drawLine(14, 10.5f, 13.7f, 16.5f, st);
                    break;
                case "info":
                    c.drawCircle(12, 12, 8.6f, st);
                    c.drawCircle(12, 8, 1.35f, fl);
                    c.drawLine(12, 11.2f, 12, 16.2f, st);
                    break;
                case "play": {
                    Path p = path(8, 5.2f, 19, 12, 8, 18.8f);
                    p.close();
                    c.drawPath(p, fl);
                    break;
                }
                case "pause":
                    roundRect(c, fl, 6.4f, 5, 10, 19, 1.2f);
                    roundRect(c, fl, 14, 5, 17.6f, 19, 1.2f);
                    break;
                case "prev":
                    roundRect(c, fl, 5, 5.5f, 7.4f, 18.5f, 1f);
                    Path pp = path(19, 5.8f, 10.2f, 12, 19, 18.2f);
                    pp.close(); c.drawPath(pp, fl);
                    break;
                case "next":
                    roundRect(c, fl, 16.6f, 5.5f, 19, 18.5f, 1f);
                    Path np = path(5, 5.8f, 13.8f, 12, 5, 18.2f);
                    np.close(); c.drawPath(np, fl);
                    break;
                case "rewind": // panah melingkar mundur
                    c.drawArc(new RectF(4.5f, 5, 19.5f, 20), -40, 290, false, st);
                    c.drawPath(path(4.6f, 4.6f, 4.8f, 9.6f, 9.6f, 8.2f), st);
                    break;
                case "forward":
                    c.drawArc(new RectF(4.5f, 5, 19.5f, 20), 220, -290, false, st);
                    c.drawPath(path(19.4f, 4.6f, 19.2f, 9.6f, 14.4f, 8.2f), st);
                    break;
                case "fullscreen":
                    c.drawPath(path(4, 9, 4, 4, 9, 4), st);
                    c.drawPath(path(15, 4, 20, 4, 20, 9), st);
                    c.drawPath(path(20, 15, 20, 20, 15, 20), st);
                    c.drawPath(path(9, 20, 4, 20, 4, 15), st);
                    break;
                case "pip":
                    roundRect(c, st, 3, 5, 21, 19, 2.5f);
                    roundRect(c, fl, 12.5f, 12.5f, 18.5f, 16.8f, 1.2f);
                    break;
                case "speed": // jarum kecepatan
                    c.drawArc(new RectF(4, 5.5f, 20, 19.5f), 180, 180, false, st);
                    c.drawLine(12, 14.5f, 16.2f, 9.8f, st);
                    c.drawCircle(12, 14.5f, 1.5f, fl);
                    c.drawLine(4.5f, 19.5f, 19.5f, 19.5f, st);
                    break;
                case "back":
                    c.drawPath(path(14.5f, 5, 7.5f, 12, 14.5f, 19), st);
                    c.drawLine(8, 12, 20, 12, st);
                    break;
                case "chevron":
                    c.drawPath(path(9.5f, 5.5f, 16, 12, 9.5f, 18.5f), st);
                    break;
                case "close":
                    c.drawLine(6, 6, 18, 18, st);
                    c.drawLine(18, 6, 6, 18, st);
                    break;
                case "check":
                    c.drawPath(path(4.5f, 12.5f, 9.5f, 17.5f, 19.5f, 6.5f), st);
                    break;
                case "lock":
                    roundRect(c, st, 5, 10.5f, 19, 20.5f, 2.5f);
                    c.drawArc(new RectF(8, 3.5f, 16, 13.5f), 180, 180, false, st);
                    c.drawCircle(12, 15.2f, 1.6f, fl);
                    break;
                case "eye":
                    Path eye = new Path();
                    eye.moveTo(2.8f, 12);
                    eye.cubicTo(6, 6.8f, 9, 5, 12, 5);
                    eye.cubicTo(15, 5, 18, 6.8f, 21.2f, 12);
                    eye.cubicTo(18, 17.2f, 15, 19, 12, 19);
                    eye.cubicTo(9, 19, 6, 17.2f, 2.8f, 12);
                    eye.close();
                    c.drawPath(eye, st);
                    c.drawCircle(12, 12, 3.1f, st);
                    break;
                case "eye_off": {
                    Path eye2 = new Path();
                    eye2.moveTo(2.8f, 12);
                    eye2.cubicTo(6, 6.8f, 9, 5, 12, 5);
                    eye2.cubicTo(15, 5, 18, 6.8f, 21.2f, 12);
                    eye2.cubicTo(18, 17.2f, 15, 19, 12, 19);
                    eye2.cubicTo(9, 19, 6, 17.2f, 2.8f, 12);
                    eye2.close();
                    c.drawPath(eye2, st);
                    c.drawCircle(12, 12, 3.1f, st);
                    c.drawLine(4, 4, 20, 20, st);
                    break;
                }
                case "duplicate": // dua lembar bertumpuk
                    roundRect(c, st, 8.5f, 8.5f, 20.5f, 20.5f, 2.5f);
                    c.drawPath(path(15.5f, 8.5f, 15.5f, 6, 13, 3.5f, 6, 3.5f,
                            3.5f, 6, 3.5f, 15.5f, 6, 15.5f, 8.5f, 15.5f), st);
                    break;
                case "storage": // database / file besar
                    c.drawOval(new RectF(4, 3.8f, 20, 9.2f), st);
                    c.drawPath(path(4, 6.5f, 4, 17.5f), st);
                    c.drawPath(path(20, 6.5f, 20, 17.5f), st);
                    c.drawArc(new RectF(4, 9.3f, 20, 14.7f), 0, 180, false, st);
                    c.drawArc(new RectF(4, 14.8f, 20, 20.2f), 0, 180, false, st);
                    break;
                case "sparkles": // kenangan
                    Path sp = new Path();
                    sp.moveTo(11, 3.5f);
                    sp.cubicTo(11.8f, 7.5f, 13.5f, 9.2f, 17.5f, 10);
                    sp.cubicTo(13.5f, 10.8f, 11.8f, 12.5f, 11, 16.5f);
                    sp.cubicTo(10.2f, 12.5f, 8.5f, 10.8f, 4.5f, 10);
                    sp.cubicTo(8.5f, 9.2f, 10.2f, 7.5f, 11, 3.5f);
                    sp.close();
                    c.drawPath(sp, fl);
                    Path sp2 = new Path();
                    sp2.moveTo(18.5f, 14.5f);
                    sp2.cubicTo(18.9f, 16.6f, 19.9f, 17.6f, 21.5f, 18);
                    sp2.cubicTo(19.9f, 18.4f, 18.9f, 19.4f, 18.5f, 21);
                    sp2.cubicTo(18.1f, 19.4f, 17.1f, 18.4f, 15.5f, 18);
                    sp2.cubicTo(17.1f, 17.6f, 18.1f, 16.6f, 18.5f, 14.5f);
                    sp2.close();
                    c.drawPath(sp2, fl);
                    break;
                case "slideshow": // layar + play
                    roundRect(c, st, 3, 4.5f, 21, 17.5f, 2.5f);
                    Path sl = path(10.2f, 8.2f, 15.8f, 11, 10.2f, 13.8f);
                    sl.close(); c.drawPath(sl, fl);
                    c.drawLine(8.5f, 20.5f, 15.5f, 20.5f, st);
                    break;
                case "settings": { // roda gigi
                    for (int i = 0; i < 8; i++) {
                        double a = Math.toRadians(i * 45);
                        float x1 = 12 + (float) Math.cos(a) * 6.4f;
                        float y1 = 12 + (float) Math.sin(a) * 6.4f;
                        float x2 = 12 + (float) Math.cos(a) * 8.8f;
                        float y2 = 12 + (float) Math.sin(a) * 8.8f;
                        Paint thick = new Paint(st);
                        thick.setStrokeWidth(3.1f);
                        c.drawLine(x1, y1, x2, y2, thick);
                    }
                    c.drawCircle(12, 12, 6.2f, st);
                    c.drawCircle(12, 12, 2.6f, st);
                    break;
                }
                case "sort": // batang menurun gaya Material
                    c.drawLine(4, 6, 20, 6, st);
                    c.drawLine(4, 12, 15, 12, st);
                    c.drawLine(4, 18, 10, 18, st);
                    break;
                case "filter":
                    c.drawPath(path(4, 5, 20, 5, 13.8f, 12.8f, 13.8f, 19,
                            10.2f, 17.2f, 10.2f, 12.8f, 4, 5), st);
                    break;
                case "restore": // panah kembali melingkar
                    c.drawArc(new RectF(4.5f, 5, 19.5f, 20), -40, 290, false, st);
                    c.drawPath(path(4.6f, 4.6f, 4.8f, 9.6f, 9.6f, 8.2f), st);
                    break;
                case "edit": // pensil
                    c.drawPath(path(15.8f, 4.2f, 19.8f, 8.2f, 9.5f, 18.5f,
                            4.8f, 19.7f, 6, 15), st);
                    c.drawLine(13.8f, 6.2f, 17.8f, 10.2f, st);
                    break;
                case "rotate":
                    c.drawArc(new RectF(4.5f, 5, 19.5f, 20), -30, 300, false, st);
                    c.drawPath(path(19.4f, 4.6f, 19.2f, 9.6f, 14.4f, 8.2f), st);
                    break;
                case "flip_h":
                    c.drawLine(12, 4, 12, 20, st);
                    Path fh = path(8.5f, 7, 3.8f, 12, 8.5f, 17);
                    fh.close(); c.drawPath(fh, fl);
                    Path fh2 = path(15.5f, 7, 20.2f, 12, 15.5f, 17);
                    fh2.close(); c.drawPath(fh2, fl);
                    break;
                case "flip_v":
                    c.drawLine(4, 12, 20, 12, st);
                    Path fv = path(7, 8.5f, 12, 3.8f, 17, 8.5f);
                    fv.close(); c.drawPath(fv, fl);
                    Path fv2 = path(7, 15.5f, 12, 20.2f, 17, 15.5f);
                    fv2.close(); c.drawPath(fv2, fl);
                    break;
                case "undo":
                    c.drawPath(path(8.5f, 6, 4.5f, 10, 8.5f, 14), st);
                    c.drawPath(path(4.8f, 10, 14, 10, 18, 12.2f, 18, 16.5f,
                            16.2f, 19.5f, 13, 19.5f, 8, 19.5f), st);
                    break;
                case "reset":
                    c.drawArc(new RectF(4.5f, 5, 19.5f, 20), -30, 300, false, st);
                    c.drawPath(path(19.4f, 4.6f, 19.2f, 9.6f, 14.4f, 8.2f), st);
                    c.drawCircle(12, 12.5f, 1.5f, fl);
                    break;
                case "shuffle":
                    c.drawPath(path(3.5f, 7, 8, 7, 16, 17, 20.5f, 17), st);
                    c.drawPath(path(17.8f, 14.2f, 20.6f, 17, 17.8f, 19.8f), st);
                    c.drawPath(path(3.5f, 17, 8, 17, 11.5f, 12.8f), st);
                    c.drawPath(path(14.5f, 9.2f, 16, 7, 20.5f, 7), st);
                    c.drawPath(path(17.8f, 4.2f, 20.6f, 7, 17.8f, 9.8f), st);
                    break;
                case "star": {
                    Path s = new Path();
                    for (int i = 0; i < 10; i++) {
                        double a = Math.toRadians(-90 + i * 36);
                        float r = i % 2 == 0 ? 8.6f : 3.8f;
                        float x = 12 + (float) Math.cos(a) * r;
                        float y = 12 + (float) Math.sin(a) * r;
                        if (i == 0) s.moveTo(x, y); else s.lineTo(x, y);
                    }
                    s.close();
                    c.drawPath(s, fl);
                    break;
                }
                case "folder":
                    c.drawPath(path(3.5f, 7, 3.5f, 18.5f, 5, 20, 19, 20,
                            20.5f, 18.5f, 20.5f, 9, 19, 7.5f, 11, 7.5f,
                            9.2f, 5, 5, 5, 3.5f, 7), st);
                    break;
                case "video":
                    roundRect(c, st, 3, 6, 15.5f, 18, 2.5f);
                    c.drawPath(path(15.5f, 10.5f, 21, 7.5f, 21, 16.5f, 15.5f, 13.5f), st);
                    break;
                case "image":
                    roundRect(c, st, 3, 4, 21, 20, 3);
                    c.drawCircle(8.6f, 9.2f, 1.7f, fl);
                    c.drawPath(path(4.5f, 18.5f, 10f, 12.5f, 13.5f, 15.5f,
                            16f, 13f, 19.5f, 18.5f), st);
                    break;
                case "sun":
                    c.drawCircle(12, 12, 4.2f, st);
                    for (int i = 0; i < 8; i++) {
                        double a = Math.toRadians(i * 45);
                        c.drawLine(12 + (float) Math.cos(a) * 6.6f,
                                12 + (float) Math.sin(a) * 6.6f,
                                12 + (float) Math.cos(a) * 8.8f,
                                12 + (float) Math.sin(a) * 8.8f, st);
                    }
                    break;
                case "moon": {
                    Path m = new Path();
                    m.moveTo(19.5f, 14.5f);
                    m.cubicTo(16.5f, 16.8f, 12.8f, 16.6f, 10, 14.2f);
                    m.cubicTo(7.2f, 11.8f, 6.4f, 8.2f, 7.8f, 4.8f);
                    m.cubicTo(5.2f, 6.4f, 3.8f, 9.2f, 4.2f, 12.2f);
                    m.cubicTo(4.7f, 16.4f, 8.2f, 19.8f, 12.4f, 20.2f);
                    m.cubicTo(15.4f, 20.5f, 18.2f, 18.4f, 19.5f, 14.5f);
                    m.close();
                    c.drawPath(m, st);
                    break;
                }
                case "phone":
                    roundRect(c, st, 7, 3, 17, 21, 2.5f);
                    c.drawLine(10.5f, 18.2f, 13.5f, 18.2f, st);
                    break;
                case "plus":
                    c.drawLine(12, 5, 12, 19, st);
                    c.drawLine(5, 12, 19, 12, st);
                    break;
                case "minus":
                    c.drawLine(5, 12, 19, 12, st);
                    break;
                default:
                    c.drawCircle(12, 12, 7, st);
                    break;
            }
        }
    }
}
