package com.endhito.galeriku;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.util.Size;
import android.widget.ImageView;

import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Cache thumbnail memori + pemuatan latar belakang. Tanpa library eksternal. */
public class ThumbLoader {
    private final ContentResolver resolver;
    private final LruCache<String, Bitmap> cache;
    private final ExecutorService pool = Executors.newFixedThreadPool(4);
    private final Handler main = new Handler(Looper.getMainLooper());

    public ThumbLoader(ContentResolver resolver) {
        this.resolver = resolver;
        int kb = (int) (Runtime.getRuntime().maxMemory() / 1024);
        cache = new LruCache<String, Bitmap>(Math.max(8 * 1024, kb / 6)) {
            @Override protected int sizeOf(String key, Bitmap b) {
                return b.getByteCount() / 1024;
            }
        };
    }

    public void load(final MediaItem item, final ImageView target, final int px) {
        final String key = item.key() + "@" + px;
        target.setTag(key);
        Bitmap hit = cache.get(key);
        if (hit != null) { target.setImageBitmap(hit); return; }
        target.setImageBitmap(null);
        pool.execute(new Runnable() {
            @Override public void run() {
                Bitmap bmp = decode(item, px);
                if (bmp != null) cache.put(key, bmp);
                final Bitmap result = bmp;
                main.post(new Runnable() {
                    @Override public void run() {
                        if (key.equals(target.getTag()) && result != null) {
                            target.setImageBitmap(result);
                        }
                    }
                });
            }
        });
    }

    private Bitmap decode(MediaItem item, int px) {
        if ("file".equals(item.uri.getScheme())) {
            try {
                String path = item.uri.getPath();
                if (item.isVideo) {
                    MediaMetadataRetriever r = new MediaMetadataRetriever();
                    r.setDataSource(path);
                    Bitmap frame = r.getFrameAtTime(0);
                    r.release();
                    return frame == null ? null : scale(frame, px);
                }
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(path, bounds);
                int sample = 1;
                while (bounds.outWidth / (sample * 2) >= px
                        && bounds.outHeight / (sample * 2) >= px) sample *= 2;
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = sample;
                Bitmap bmp = BitmapFactory.decodeFile(path, opts);
                return bmp == null ? null : scale(bmp, px);
            } catch (Exception e) { return null; }
        }
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                return resolver.loadThumbnail(item.uri, new Size(px, px), null);
            }
        } catch (Exception ignored) { }
        try {
            if (item.isVideo) {
                MediaMetadataRetriever r = new MediaMetadataRetriever();
                r.setDataSource(resolver.openFileDescriptor(item.uri, "r").getFileDescriptor());
                Bitmap frame = r.getFrameAtTime(0);
                r.release();
                if (frame == null) return null;
                return scale(frame, px);
            }
            InputStream in = resolver.openInputStream(item.uri);
            if (in == null) return null;
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(in, null, bounds);
            in.close();
            int sample = 1;
            while (bounds.outWidth / (sample * 2) >= px && bounds.outHeight / (sample * 2) >= px) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            in = resolver.openInputStream(item.uri);
            Bitmap bmp = BitmapFactory.decodeStream(in, null, opts);
            if (in != null) in.close();
            return bmp == null ? null : scale(bmp, px);
        } catch (Exception e) {
            return null;
        }
    }

    private Bitmap scale(Bitmap bmp, int px) {
        int w = bmp.getWidth(), h = bmp.getHeight();
        if (w <= px && h <= px) return bmp;
        float ratio = Math.min((float) px / w, (float) px / h);
        return Bitmap.createScaledBitmap(bmp, Math.max(1, (int) (w * ratio)),
                Math.max(1, (int) (h * ratio)), true);
    }
}
