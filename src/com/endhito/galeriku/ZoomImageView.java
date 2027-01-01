package com.endhito.galeriku;

import android.content.Context;
import android.graphics.Matrix;
import android.graphics.PointF;
import android.graphics.drawable.Drawable;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.widget.ImageView;

/** ImageView dengan pinch zoom, double-tap zoom, dan geser saat zoom. */
public class ZoomImageView extends ImageView {
    private final Matrix matrix = new Matrix();
    private float scale = 1f;
    private float baseScale = 1f;
    private final PointF last = new PointF();
    private boolean dragging;
    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector gestureDetector;
    public Runnable onSingleTap;
    public SwipeListener onSwipe;

    public interface SwipeListener { void onSwipe(int direction); }

    public ZoomImageView(Context ctx) {
        super(ctx);
        setScaleType(ScaleType.MATRIX);
        scaleDetector = new ScaleGestureDetector(ctx, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector d) {
                float factor = d.getScaleFactor();
                float newScale = clamp(scale * factor, 1f, 6f);
                factor = newScale / scale;
                scale = newScale;
                matrix.postScale(factor, factor, d.getFocusX(), d.getFocusY());
                clampPan();
                setImageMatrix(matrix);
                return true;
            }
        });
        gestureDetector = new GestureDetector(ctx, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDoubleTap(MotionEvent e) {
                if (scale > 1.05f) resetZoom();
                else {
                    float target = 2.5f;
                    matrix.postScale(target / scale, target / scale, e.getX(), e.getY());
                    scale = target;
                    clampPan();
                    setImageMatrix(matrix);
                }
                return true;
            }
            @Override public boolean onSingleTapConfirmed(MotionEvent e) {
                if (onSingleTap != null) onSingleTap.run();
                return true;
            }
            @Override public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                if (scale <= 1.05f && onSwipe != null && Math.abs(vx) > 700
                        && Math.abs(vx) > Math.abs(vy) * 1.6f) {
                    onSwipe.onSwipe(vx < 0 ? 1 : -1);
                    return true;
                }
                return false;
            }
        });
    }

    private float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        if (changed) fitImage();
    }

    public void fitImage() {
        Drawable d = getDrawable();
        if (d == null || getWidth() == 0) return;
        float vw = getWidth(), vh = getHeight();
        float iw = d.getIntrinsicWidth(), ih = d.getIntrinsicHeight();
        if (iw <= 0 || ih <= 0) return;
        baseScale = Math.min(vw / iw, vh / ih);
        scale = 1f;
        matrix.reset();
        matrix.postScale(baseScale, baseScale);
        matrix.postTranslate((vw - iw * baseScale) / 2f, (vh - ih * baseScale) / 2f);
        setImageMatrix(matrix);
    }

    public void resetZoom() { fitImage(); }
    public boolean isZoomed() { return scale > 1.05f; }

    private void clampPan() {
        Drawable d = getDrawable();
        if (d == null) return;
        float[] v = new float[9];
        matrix.getValues(v);
        float drawnW = d.getIntrinsicWidth() * v[Matrix.MSCALE_X];
        float drawnH = d.getIntrinsicHeight() * v[Matrix.MSCALE_Y];
        float tx = v[Matrix.MTRANS_X], ty = v[Matrix.MTRANS_Y];
        float fixX = 0, fixY = 0;
        if (drawnW <= getWidth()) fixX = (getWidth() - drawnW) / 2f - tx;
        else if (tx > 0) fixX = -tx;
        else if (tx + drawnW < getWidth()) fixX = getWidth() - (tx + drawnW);
        if (drawnH <= getHeight()) fixY = (getHeight() - drawnH) / 2f - ty;
        else if (ty > 0) fixY = -ty;
        else if (ty + drawnH < getHeight()) fixY = getHeight() - (ty + drawnH);
        if (fixX != 0 || fixY != 0) matrix.postTranslate(fixX, fixY);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        scaleDetector.onTouchEvent(e);
        gestureDetector.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                last.set(e.getX(), e.getY());
                dragging = true;
                break;
            case MotionEvent.ACTION_MOVE:
                if (dragging && scale > 1.05f && e.getPointerCount() == 1) {
                    matrix.postTranslate(e.getX() - last.x, e.getY() - last.y);
                    clampPan();
                    setImageMatrix(matrix);
                }
                last.set(e.getX(), e.getY());
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                break;
        }
        return true;
    }
}
