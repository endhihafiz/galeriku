package com.endhito.galeriku;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.drawable.Drawable;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;

/**
 * ImageView viewer: pinch zoom menempel di titik jari (focal-anchored),
 * pan ter-clamp tepi, double-tap zoom ke titik ketuk, dan geser halaman
 * (paging) mengikuti jari saat skala tepat 1x.
 *
 * State tunggal: scale relatif (1 = pas layar) + tx/ty (posisi sudut
 * kiri-atas gambar tergambar). Matrix selalu dibangun dari state ini,
 * jadi tidak ada akumulasi error / lompatan antar-gesture.
 */
public class ZoomImageView extends ImageView {
    private final Matrix matrix = new Matrix();
    private float scale = 1f;       // relatif terhadap fit
    private float baseScale = 1f;   // skala fit (gambar -> layar)
    private float tx = 0f, ty = 0f; // translasi sudut kiri-atas gambar
    private boolean fitted = false;

    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector gestureDetector;
    private final int touchSlop;
    private final float overscrollPx;

    // gesture state
    private int activePointerId = MotionEvent.INVALID_POINTER_ID;
    private float lastX, lastY;         // posisi jari aktif terakhir (pan)
    private float downX, downY;         // awal sentuh (paging)
    private boolean paging = false;
    private boolean pinching = false;
    private boolean doubleTapZooming = false;
    private float prevFocusX, prevFocusY;
    private android.view.VelocityTracker velocityTracker;
    private ValueAnimator settleAnim;

    public Runnable onSingleTap;
    public PageListener onPage;

    public interface PageListener {
        void onDrag(float dxFromStart);
        void onEnd(float velocityX);
    }

    public ZoomImageView(Context ctx) {
        super(ctx);
        setScaleType(ScaleType.MATRIX);
        touchSlop = ViewConfiguration.get(ctx).getScaledTouchSlop();
        overscrollPx = 56f * ctx.getResources().getDisplayMetrics().density;

        scaleDetector = new ScaleGestureDetector(ctx,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override public boolean onScaleBegin(ScaleGestureDetector d) {
                        pinching = true;
                        cancelSettle();
                        if (paging) { paging = false; if (onPage != null) onPage.onEnd(0f); }
                        prevFocusX = d.getFocusX();
                        prevFocusY = d.getFocusY();
                        return true;
                    }

                    @Override public boolean onScale(ScaleGestureDetector d) {
                        float focusX = d.getFocusX(), focusY = d.getFocusY();
                        // 1) ikuti gerakan titik tengah jari (pan dua jari)
                        tx += focusX - prevFocusX;
                        ty += focusY - prevFocusY;
                        prevFocusX = focusX;
                        prevFocusY = focusY;
                        // 2) zoom menempel di titik jari: titik gambar di bawah
                        //    jari tetap di bawah jari setelah skala berubah.
                        float newScale = clamp(scale * d.getScaleFactor(), 1f, 6f);
                        if (newScale != scale && baseScale > 0f) {
                            float imgX = (focusX - tx) / (baseScale * scale);
                            float imgY = (focusY - ty) / (baseScale * scale);
                            scale = newScale;
                            tx = focusX - imgX * baseScale * scale;
                            ty = focusY - imgY * baseScale * scale;
                        }
                        clampPan(true);
                        applyMatrix();
                        return true;
                    }

                    @Override public void onScaleEnd(ScaleGestureDetector d) {
                        pinching = false;
                        // dekat 1x -> kembali tepat 1x di tengah, tanpa lompat
                        if (scale < 1.12f) animateTo(1f, centerTx(1f), centerTy(1f), 220);
                        else settleToClamp();
                    }
                });

        gestureDetector = new GestureDetector(ctx,
                new GestureDetector.SimpleOnGestureListener() {
                    @Override public boolean onDoubleTap(MotionEvent e) {
                        if (paging || pinching) return true;
                        doubleTapZooming = true;
                        cancelSettle();
                        if (scale > 1.05f) {
                            animateTo(1f, centerTx(1f), centerTy(1f), 280);
                        } else {
                            float target = 2.5f;
                            float imgX = (e.getX() - tx) / (baseScale * scale);
                            float imgY = (e.getY() - ty) / (baseScale * scale);
                            float ntx = e.getX() - imgX * baseScale * target;
                            float nty = e.getY() - imgY * baseScale * target;
                            float[] c = clamped(target, ntx, nty);
                            animateTo(target, c[0], c[1], 300);
                        }
                        return true;
                    }
                    @Override public boolean onSingleTapConfirmed(MotionEvent e) {
                        if (!paging && onSingleTap != null) onSingleTap.run();
                        return true;
                    }
                });
    }

    private float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    // ------------------------------------------------------------ geometri
    private float drawnW(float s) {
        Drawable d = getDrawable();
        return d == null ? 0f : d.getIntrinsicWidth() * baseScale * s;
    }
    private float drawnH(float s) {
        Drawable d = getDrawable();
        return d == null ? 0f : d.getIntrinsicHeight() * baseScale * s;
    }
    private float centerTx(float s) { return (getWidth() - drawnW(s)) / 2f; }
    private float centerTy(float s) { return (getHeight() - drawnH(s)) / 2f; }

    /** Posisi tx/ty yang sah untuk skala s (gambar menutup / di tengah). */
    private float[] clamped(float s, float x, float y) {
        float dw = drawnW(s), dh = drawnH(s);
        float cx = dw <= getWidth() ? (getWidth() - dw) / 2f
                : clamp(x, getWidth() - dw, 0f);
        float cy = dh <= getHeight() ? (getHeight() - dh) / 2f
                : clamp(y, getHeight() - dh, 0f);
        return new float[]{cx, cy};
    }

    private void clampPan(boolean allowOverscroll) {
        float[] c = clamped(scale, tx, ty);
        if (allowOverscroll) {
            tx = clamp(tx, c[0] - overscrollPx, c[0] + overscrollPx);
            ty = clamp(ty, c[1] - overscrollPx, c[1] + overscrollPx);
        } else {
            tx = c[0]; ty = c[1];
        }
    }

    private void applyMatrix() {
        float total = baseScale * scale;
        matrix.reset();
        matrix.postScale(total, total);
        matrix.postTranslate(tx, ty);
        setImageMatrix(matrix);
    }

    // ------------------------------------------------------------ fit / bitmap
    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        if (!changed || getDrawable() == null || getWidth() == 0) return;
        if (!fitted) { fitImage(); return; }
        // ukuran layar berubah (rotasi): pertahankan titik tengah gambar
        float imgCx = (getWidth() / 2f - tx) / (baseScale * scale);
        float imgCy = (getHeight() / 2f - ty) / (baseScale * scale);
        computeBase();
        tx = getWidth() / 2f - imgCx * baseScale * scale;
        ty = getHeight() / 2f - imgCy * baseScale * scale;
        clampPan(false);
        applyMatrix();
    }

    private void computeBase() {
        Drawable d = getDrawable();
        if (d == null || getWidth() == 0 || d.getIntrinsicWidth() <= 0) return;
        baseScale = Math.min((float) getWidth() / d.getIntrinsicWidth(),
                (float) getHeight() / d.getIntrinsicHeight());
    }

    public void fitImage() {
        if (getDrawable() == null || getWidth() == 0) return;
        computeBase();
        scale = 1f;
        tx = centerTx(1f);
        ty = centerTy(1f);
        fitted = true;
        applyMatrix();
    }

    /** Ganti bitmap (thumbnail -> resolusi penuh) tanpa mengubah zoom/posisi. */
    public void setBitmapPreserve(Bitmap bmp) {
        if (bmp == null) return;
        Drawable old = getDrawable();
        if (old == null || !fitted || getWidth() == 0) {
            setImageBitmap(bmp);
            fitImage();
            return;
        }
        float fracX = (getWidth() / 2f - tx) / Math.max(1f, drawnW(scale));
        float fracY = (getHeight() / 2f - ty) / Math.max(1f, drawnH(scale));
        setImageBitmap(bmp);
        computeBase();
        tx = getWidth() / 2f - fracX * drawnW(scale);
        ty = getHeight() / 2f - fracY * drawnH(scale);
        clampPan(false);
        applyMatrix();
    }

    public void resetZoom() { fitImage(); }
    public boolean isZoomed() { return scale > 1.001f; }
    public float getZoomScale() { return scale; }

    // ------------------------------------------------------------ animasi settle
    private void cancelSettle() {
        if (settleAnim != null) { settleAnim.cancel(); settleAnim = null; }
    }

    private void animateTo(final float targetScale, final float targetTx,
                           final float targetTy, long duration) {
        cancelSettle();
        final float fromScale = scale, fromTx = tx, fromTy = ty;
        if (Math.abs(fromScale - targetScale) < 0.001f
                && Math.abs(fromTx - targetTx) < 0.5f
                && Math.abs(fromTy - targetTy) < 0.5f) {
            scale = targetScale; tx = targetTx; ty = targetTy;
            applyMatrix();
            return;
        }
        settleAnim = ValueAnimator.ofFloat(0f, 1f);
        settleAnim.setDuration(duration);
        settleAnim.setInterpolator(new DecelerateInterpolator(1.8f));
        settleAnim.addUpdateListener(a -> {
            float f = (Float) a.getAnimatedValue();
            scale = fromScale + (targetScale - fromScale) * f;
            tx = fromTx + (targetTx - fromTx) * f;
            ty = fromTy + (targetTy - fromTy) * f;
            applyMatrix();
        });
        settleAnim.start();
    }

    private void settleToClamp() {
        float[] c = clamped(scale, tx, ty);
        animateTo(scale, c[0], c[1], 220);
    }

    // ------------------------------------------------------------ sentuh
    @Override public boolean onTouchEvent(MotionEvent e) {
        // Batalkan animasi SEBELUM detector: onDoubleTap berjalan pada
        // ACTION_DOWN ketukan kedua dan memulai animasi zoom; membatalkan
        // sesudahnya (di switch) langsung membunuh animasi itu.
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) cancelSettle();
        scaleDetector.onTouchEvent(e);
        gestureDetector.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                activePointerId = e.getPointerId(0);
                // Koordinat MENTAH layar: view ini ikut bergeser bersama
                // halaman, jadi getX() relatif berubah saat halaman bergerak
                // dan membuat foto bergetar (feedback). Raw = stabil.
                lastX = downX = e.getRawX();
                lastY = downY = e.getRawY();
                paging = false;
                if (velocityTracker != null) velocityTracker.recycle();
                velocityTracker = android.view.VelocityTracker.obtain();
                velocityTracker.addMovement(e);
                break;
            }
            case MotionEvent.ACTION_POINTER_DOWN: {
                if (velocityTracker != null) velocityTracker.addMovement(e);
                if (paging) {
                    paging = false;
                    if (onPage != null) onPage.onEnd(0f);
                }
                break;
            }
            case MotionEvent.ACTION_MOVE: {
                if (velocityTracker != null) velocityTracker.addMovement(e);
                int idx = e.findPointerIndex(activePointerId);
                if (idx < 0) break;
                // posisi jari di layar (mentah), bukan relatif view bergerak
                float x = e.getRawX(), y = e.getRawY();
                if (idx != 0) {
                    // pointer aktif bukan yang pertama: koreksi selisihnya
                    x += e.getX(idx) - e.getX(0);
                    y += e.getY(idx) - e.getY(0);
                }
                if (!pinching && e.getPointerCount() == 1) {
                    if (scale <= 1.001f) {
                        // tepat 1x: geser halaman mengikuti jari
                        float dx = x - downX, dy = y - downY;
                        if (!paging && Math.abs(dx) > touchSlop
                                && Math.abs(dx) > Math.abs(dy) * 1.35f) {
                            paging = true;
                        }
                        if (paging && onPage != null) {
                            onPage.onDrag(dx - Math.signum(dx) * touchSlop);
                        }
                    } else if (scale > 1.001f) {
                        // zoom: pan gambar, clamp tepi + overscroll kecil
                        tx += x - lastX;
                        ty += y - lastY;
                        clampPan(true);
                        applyMatrix();
                    }
                }
                lastX = x;
                lastY = y;
                break;
            }
            case MotionEvent.ACTION_POINTER_UP: {
                if (velocityTracker != null) velocityTracker.addMovement(e);
                int upIdx = e.getActionIndex();
                if (e.getPointerId(upIdx) == activePointerId) {
                    // jari aktif diangkat: pindah ke jari lain tanpa lompat
                    int newIdx = upIdx == 0 ? 1 : 0;
                    if (newIdx < e.getPointerCount()) {
                        activePointerId = e.getPointerId(newIdx);
                        lastX = e.getRawX() + e.getX(newIdx) - e.getX(0);
                        lastY = e.getRawY() + e.getY(newIdx) - e.getY(0);
                        downX = lastX;
                        downY = lastY;
                    }
                }
                break;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                if (paging && onPage != null) {
                    float vx = 0f;
                    if (velocityTracker != null
                            && e.getActionMasked() == MotionEvent.ACTION_UP) {
                        velocityTracker.addMovement(e);
                        velocityTracker.computeCurrentVelocity(1000);
                        vx = velocityTracker.getXVelocity(activePointerId);
                    }
                    onPage.onEnd(vx);
                } else if (scale > 1.001f && !doubleTapZooming) {
                    settleToClamp();
                }
                if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                    doubleTapZooming = false;
                }
                paging = false;
                activePointerId = MotionEvent.INVALID_POINTER_ID;
                if (velocityTracker != null) {
                    velocityTracker.recycle();
                    velocityTracker = null;
                }
                break;
            }
        }
        return true;
    }

    @Override protected void onDetachedFromWindow() {
        cancelSettle();
        if (velocityTracker != null) {
            velocityTracker.recycle();
            velocityTracker = null;
        }
        super.onDetachedFromWindow();
    }
}
