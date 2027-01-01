package com.endhito.galeriku;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.app.PictureInPictureParams;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.CancellationSignal;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.Rational;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewAnimationUtils;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.view.Window;
import android.view.WindowManager;
import android.widget.AbsListView;
import android.widget.ArrayAdapter;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.MediaController;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ProgressBar;
import android.view.HapticFeedbackConstants;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.view.Surface;
import android.view.TextureView;
import android.view.VelocityTracker;
import android.view.ViewConfiguration;
import android.graphics.SurfaceTexture;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * GaleriKu — galeri foto+video offline.
 * Terang = Putih Lapang (putih/biru), gelap = Gelap Sinematik (gelap/kuning hangat),
 * mengikuti mode sistem, bisa dioverride manual. Tanpa izin internet.
 */
public class MainActivity extends Activity {
    // ---------- tema ----------
    static class Palette {
        int bg, surface, surface2, text, muted, accent, onAccent, border, chipBg, danger;
        boolean dark;
    }
    private Palette pal;
    private SharedPreferences prefs;
    private ThumbLoader thumbs;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    // ---------- data ----------
    private final List<MediaItem> all = new ArrayList<>();
    private List<MediaItem> shown = new ArrayList<>();
    private Set<String> favourites = new HashSet<>();
    private String filter = "Semua";       // Semua/Foto/Video/Favorit
    private String query = "";
    private String albumFilter = null;     // nama bucket bila di dalam album
    private int sortMode = 0;              // 0 terbaru 1 terlama 2 nama 3 terbesar
    private int columns = 3;
    private String tab = "Galeri";         // Galeri/Album/Favorit/Lainnya
    private final Set<String> selection = new HashSet<>();
    private boolean selecting = false;

    // ---------- view utama ----------
    private FrameLayout root;
    private LinearLayout mainCol;
    private LinearLayout headerBox;
    private LinearLayout contentBox;
    private FrameLayout bottomNav;
    private LinearLayout navRow;
    private View navIndicator;
    private int lastNavIndex = -1;
    private String lastScreenKey = null;
    private int lastScreenOrder = 0;
    private boolean gridStaggerPending = false;
    private final Set<Integer> animatedGridRows = new HashSet<>();
    private boolean viewerClosing = false;
    // pager viewer: halaman prev/current/next berdampingan, geser ikut jari
    private FrameLayout pageStrip, prevPage, curPage, nextPage;
    private View chromeView;
    private float pageOffset = 0f;
    private ValueAnimator pageAnim;
    private boolean pageDragging = false;
    private final List<Runnable> deferredBitmapSwaps = new ArrayList<>();
    private final java.util.LinkedHashMap<String, Bitmap> viewerCache =
            new java.util.LinkedHashMap<String, Bitmap>(8, 0.75f, true) {
                @Override protected boolean removeEldestEntry(
                        java.util.Map.Entry<String, Bitmap> e) { return size() > 6; }
            };
    private final ExecutorService viewerIo = Executors.newFixedThreadPool(3);
    private boolean wasSelecting = false;
    private String lastToggledKey = null;
    private ListView gridList;
    private GridAdapter gridAdapter;
    private TextView titleView;
    private TextView gridEmpty;
    private EditText searchBox;

    // ---------- viewer ----------
    private FrameLayout viewerBox;
    private int viewerIndex = -1;
    private List<MediaItem> viewerList = new ArrayList<>();
    private MediaPlayer player;
    private boolean pipRequested = false;
    private LinearLayout videoControls;
    private SeekBar seekBar;
    private TextView timeLabel, playBtn, speedBtn, viewerTitle, seekHint;
    private boolean controlsVisible = true;
    private float speed = 1f;
    private boolean videoReady = false;
    private final Runnable seekTicker = new Runnable() {
        @Override public void run() {
            if (player != null && videoReady) {
                int pos = player.getCurrentPosition();
                int dur = Math.max(1, player.getDuration());
                seekBar.setMax(dur);
                if (!seekDragging) seekBar.setProgress(pos);
                timeLabel.setText(fmtDuration(pos));
                if (playBtn != null) {
            setPlayState(playBtn, player.isPlaying());
            pop(playBtn, 0.8f);
        }
            }
            main.postDelayed(this, 400);
        }
    };
    private boolean seekDragging = false;

    private static final int REQ_PERM = 42;
    private static final int REQ_TRASH = 43;
    private static final int REQ_TRASH_RESTORE = 44;
    private static final int REQ_TRASH_DELETE = 45;

    // ---------- v1.1 ----------
    private Set<String> hiddenBuckets = new HashSet<>();
    private String subScreen = null; // brankas/sembunyi/duplikat/besar/sampah/kenangan
    private boolean vaultUnlocked = false;
    private List<MediaItem> vaultItems = new ArrayList<>();
    private List<MediaItem> trashItems = new ArrayList<>();
    private List<List<MediaItem>> dupGroups = new ArrayList<>();
    private List<MediaItem> largeItems = new ArrayList<>();
    private final Set<String> listSelection = new HashSet<>();
    private boolean scanCancelled = false;
    private ScrollView currentScroll;
    private int savedScrollY = 0;
    private String savedScrollScreen = null;
    private FrameLayout editorBox;
    private FrameLayout slideBox;
    private Bitmap editorOriginal, editorCurrent, editorPreCrop;
    private final List<Bitmap> editorUndo = new ArrayList<>();
    private MediaItem editorItem;
    private float editorRatio = 0f;
    private int editorOffX = 0, editorOffY = 0;
    private ImageView editorPreview;
    private List<MediaItem> slideList = new ArrayList<>();
    private int slideIndex = 0, slideIntervalSec = 4;
    private boolean slidePlaying = false, slideShuffle = false;
    private ImageView slideImgA, slideImgB;
    private boolean slideUseA = true;
    private TextView slidePlayBtn, slideCounter;
    // ---------- v1.5 UX ----------
    private LinearLayout fabBox;          // aksi melayang di atas nav bawah
    private LinearLayout snackBox;        // snackbar + aksi (mis. Urungkan)
    private final Runnable snackHide = () -> hideSnackbar();
    private List<Uri> pendingTrashUris = new ArrayList<>();
    private int pendingTrashCount = 0;
    private boolean mediaLoadedOnce = false;
    private int gridFirstPos = 0, gridFirstOffset = 0;
    private LinearLayout gridEmptyBox;
    private ProgressBar videoSpinner;
    private final Runnable controlsAutoHide = () -> {
        if (controlsVisible && viewerBox != null
                && viewerBox.getVisibility() == View.VISIBLE
                && (player == null || !videoReady || player.isPlaying())) {
            toggleControls();
        }
    };

    // ============================================================ lifecycle
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("galeriku", MODE_PRIVATE);
        favourites = new HashSet<>(prefs.getStringSet("favourites", new HashSet<String>()));
        columns = prefs.getInt("columns", 3);
        hiddenBuckets = new HashSet<>(prefs.getStringSet("hiddenBuckets", new HashSet<String>()));
        sortMode = prefs.getInt("sort", 0);
        thumbs = new ThumbLoader(getContentResolver());
        pal = buildPalette();
        applyWindowColors();
        buildUi();
        showSplash();
        if (hasPermission()) loadMedia();
        else showPermissionScreen();
    }

    @Override protected void onResume() {
        super.onResume();
        if (hasPermission() && all.isEmpty()) loadMedia();
    }

    @Override protected void onPause() {
        super.onPause();
        if (player != null && videoReady && player.isPlaying()
                && !pipRequested && !isInPictureInPictureMode()) {
            player.pause();
        }
    }

    @Override protected void onStop() {
        super.onStop();
        if (!isInPictureInPictureMode()) vaultUnlocked = false;
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        Palette fresh = buildPalette();
        if (fresh.dark != pal.dark) {
            pal = fresh;
            applyWindowColors();
            buildUi();
            refreshContent();
        }
    }

    @Override public void onPictureInPictureModeChanged(boolean inPip) {
        super.onPictureInPictureModeChanged(inPip);
        if (chromeView != null) {
            chromeView.setVisibility(inPip ? View.GONE
                    : controlsVisible ? View.VISIBLE : View.GONE);
        }
        if (!inPip && player != null && videoReady) scheduleControlsHide();
    }

    @Override public void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (player != null && videoReady && player.isPlaying()) enterPip();
    }

    @Override public void onBackPressed() {
        if (editorBox != null && editorBox.getVisibility() == View.VISIBLE) { confirmCloseEditor(); return; }
        if (slideBox != null && slideBox.getVisibility() == View.VISIBLE) { closeSlideshow(); return; }
        if (viewerBox != null && viewerBox.getVisibility() == View.VISIBLE) { closeViewer(); return; }
        if (selecting) { exitSelection(); return; }
        if (!listSelection.isEmpty()) {
            listSelection.clear(); refreshContent(); return;
        }
        if (!query.isEmpty()) {
            query = "";
            if (searchBox != null) searchBox.setText("");
            applyFilter(); return;
        }
        if (subScreen != null) { leaveSubScreen(); return; }
        if (albumFilter != null) { albumFilter = null; refreshContent(); return; }
        if (!"Galeri".equals(tab)) { tab = "Galeri"; refreshContent(); return; }
        super.onBackPressed();
    }

    // ============================================================ tema
    private boolean isDark() {
        String mode = prefs.getString("theme", "sistem");
        if ("gelap".equals(mode)) return true;
        if ("terang".equals(mode)) return false;
        int night = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return night == Configuration.UI_MODE_NIGHT_YES;
    }

    private Palette buildPalette() {
        Palette p = new Palette();
        p.dark = isDark();
        if (p.dark) {           // B · Gelap Sinematik
            p.bg = Color.parseColor("#0F141B");
            p.surface = Color.parseColor("#182130");
            p.surface2 = Color.parseColor("#212E42");
            p.text = Color.parseColor("#F8FAFC");
            p.muted = Color.parseColor("#9AA7B8");
            p.accent = Color.parseColor("#FBBF24");
            p.onAccent = Color.parseColor("#1A1405");
            p.border = Color.parseColor("#26334A");
            p.chipBg = Color.parseColor("#212E42");
        } else {                // A · Putih Lapang
            p.bg = Color.parseColor("#F8FAFC");
            p.surface = Color.WHITE;
            p.surface2 = Color.parseColor("#EEF3F9");
            p.text = Color.parseColor("#111827");
            p.muted = Color.parseColor("#5B6472");
            p.accent = Color.parseColor("#2563EB");
            p.onAccent = Color.WHITE;
            p.border = Color.parseColor("#E2E8F0");
            p.chipBg = Color.parseColor("#EEF3F9");
        }
        p.danger = Color.parseColor("#E11D48");
        return p;
    }

    private void applyWindowColors() {
        Window w = getWindow();
        w.setStatusBarColor(pal.bg);
        w.setNavigationBarColor(pal.surface);
        int flags = w.getDecorView().getSystemUiVisibility();
        if (!pal.dark) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        else flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        w.getDecorView().setSystemUiVisibility(flags);
    }

    private boolean animationsOff() {
        try {
            return Settings.Global.getFloat(getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f;
        } catch (Exception e) { return false; }
    }


    // ============================================================ gerak / animasi
    // Semua animasi hanya transform + alpha (GPU), tanpa animasi layout.
    private static final PathInterpolator EASE_OUT = new PathInterpolator(0.2f, 0f, 0f, 1f);
    private static final DecelerateInterpolator EASE_DECEL = new DecelerateInterpolator(1.6f);
    private static final OvershootInterpolator EASE_POP = new OvershootInterpolator(1.7f);

    private boolean motion() { return !animationsOff(); }

    /** Umpan balik tekan: menyusut halus saat disentuh, kembali saat lepas. */
    private void pressable(final View v, final float scale) {
        v.setOnTouchListener((view, e) -> {
            if (!motion()) return false;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    view.animate().cancel();
                    view.animate().scaleX(scale).scaleY(scale)
                            .setDuration(110).setInterpolator(EASE_DECEL).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    view.animate().cancel();
                    view.animate().scaleX(1f).scaleY(1f)
                            .setDuration(220).setInterpolator(EASE_POP).start();
                    break;
            }
            return false;
        });
    }

    private Drawable rippleBg(int color, float radiusDp) {
        int ripple = Color.argb(pal.dark ? 80 : 55,
                Color.red(pal.accent), Color.green(pal.accent), Color.blue(pal.accent));
        return new RippleDrawable(ColorStateList.valueOf(ripple),
                rounded(color, radiusDp), rounded(Color.WHITE, radiusDp));
    }

    private Drawable rippleStrokeBg(int color, int strokeColor, float radiusDp) {
        int ripple = Color.argb(pal.dark ? 80 : 55,
                Color.red(pal.accent), Color.green(pal.accent), Color.blue(pal.accent));
        return new RippleDrawable(ColorStateList.valueOf(ripple),
                roundedStroke(color, strokeColor, radiusDp), rounded(Color.WHITE, radiusDp));
    }

    private Drawable rippleFg(float radiusDp) {
        return new RippleDrawable(
                ColorStateList.valueOf(Color.argb(70, 255, 255, 255)),
                null, rounded(Color.WHITE, radiusDp));
    }

    /** Muncul halus: fade + naik + membesar sedikit. */
    private void animateIn(View v, long delayMs, float dyDp, float scaleFrom) {
        if (v == null || !motion()) return;
        v.animate().cancel();
        v.setAlpha(0f);
        v.setTranslationY(dp(dyDp));
        v.setScaleX(scaleFrom);
        v.setScaleY(scaleFrom);
        v.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                .setStartDelay(delayMs).setDuration(360)
                .setInterpolator(scaleFrom < 0.9f ? EASE_POP : EASE_OUT).start();
    }

    private void stagger(ViewGroup parent, int max) {
        if (parent == null || !motion()) return;
        int n = Math.min(parent.getChildCount(), max);
        for (int i = 0; i < n; i++) {
            animateIn(parent.getChildAt(i), i * 42L, 16f, 0.975f);
        }
    }

    private void pop(View v, float peak) {
        if (v == null || !motion()) return;
        v.animate().cancel();
        v.setScaleX(peak);
        v.setScaleY(peak);
        v.animate().scaleX(1f).scaleY(1f).setDuration(300)
                .setInterpolator(EASE_POP).start();
    }

    private void animateTextColor(final TextView tv, int from, int to) {
        if (!motion()) { tv.setTextColor(to); return; }
        ValueAnimator anim = ValueAnimator.ofObject(new ArgbEvaluator(), from, to);
        anim.setDuration(260);
        anim.setInterpolator(EASE_OUT);
        anim.addUpdateListener(a -> tv.setTextColor((Integer) a.getAnimatedValue()));
        anim.start();
    }

    private void collectTextViews(View v, java.util.List<TextView> out) {
        if (v instanceof TextView) out.add((TextView) v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectTextViews(g.getChildAt(i), out);
            }
        }
    }

    /** Dialog Material: sudut 28dp, permukaan mengikuti tema terang/gelap,
     *  tipografi dan tombol aksen konsisten, naik halus dari bawah. */
    private class AnimBuilder extends AlertDialog.Builder {
        private CharSequence dialogTitle;
        AnimBuilder() { super(MainActivity.this); }
        @Override public AlertDialog.Builder setTitle(CharSequence title) {
            dialogTitle = title;
            return super.setTitle(title);
        }

        private ArrayAdapter<String> themedAdapter(CharSequence[] items,
                                                   int layout) {
            return new ArrayAdapter<String>(MainActivity.this, layout,
                    android.R.id.text1,
                    java.util.Arrays.stream(items)
                            .map(CharSequence::toString)
                            .toArray(String[]::new)) {
                @Override public View getView(int pos, View convert,
                                              ViewGroup parent) {
                    View v = super.getView(pos, convert, parent);
                    TextView t = v.findViewById(android.R.id.text1);
                    if (t != null) {
                        t.setTextColor(pal.text);
                        t.setTextSize(15.5f);
                        t.setMinHeight(dp(52));
                        t.setGravity(Gravity.CENTER_VERTICAL);
                        t.setPadding(dp(24), dp(10), dp(24), dp(10));
                        if (t instanceof android.widget.CheckedTextView) {
                            ((android.widget.CheckedTextView) t)
                                    .setCheckMarkTintList(
                                            ColorStateList.valueOf(pal.accent));
                        }
                    }
                    return v;
                }
            };
        }

        @Override public AlertDialog.Builder setItems(CharSequence[] items,
                DialogInterface.OnClickListener listener) {
            return setAdapter(themedAdapter(items,
                    android.R.layout.simple_list_item_1), listener);
        }

        @Override public AlertDialog.Builder setSingleChoiceItems(
                CharSequence[] items, int checked,
                DialogInterface.OnClickListener listener) {
            return setSingleChoiceItems(themedAdapter(items,
                    android.R.layout.simple_list_item_single_choice),
                    checked, listener);
        }

        @Override public AlertDialog show() {
            AlertDialog d = create();
            if (d.getWindow() != null) {
                if (motion()) {
                    int styleId = getResources().getIdentifier(
                            "DialogAnim", "style", getPackageName());
                    if (styleId != 0) {
                        d.getWindow().getAttributes().windowAnimations = styleId;
                    }
                }
                d.getWindow().setBackgroundDrawable(rounded(pal.surface, 28));
                d.getWindow().setDimAmount(0.55f);
            }
            d.show();
            // lebar nyaman: 88% layar, maksimum 420dp
            if (d.getWindow() != null) {
                int screenW = getResources().getDisplayMetrics().widthPixels;
                d.getWindow().setLayout(
                        Math.min((int) (screenW * 0.88f), dp(420)),
                        ViewGroup.LayoutParams.WRAP_CONTENT);
            }
            // id judul AlertDialog platform bukan android.R.id.title;
            // cari TextView yang teksnya sama dengan judul yang dipasang
            if (dialogTitle != null && d.getWindow() != null) {
                java.util.List<TextView> texts = new java.util.ArrayList<>();
                collectTextViews(d.getWindow().getDecorView(), texts);
                for (TextView t : texts) {
                    if (dialogTitle.toString().contentEquals(t.getText())
                            && !(t instanceof android.widget.Button)) {
                        t.setTextColor(pal.text);
                        t.setTextSize(19);
                        t.setTypeface(Typeface.DEFAULT_BOLD);
                        break;
                    }
                }
            }
            TextView message = d.findViewById(android.R.id.message);
            if (message != null) {
                message.setTextColor(pal.muted);
                message.setTextSize(15);
                message.setLineSpacing(dp(3), 1f);
            }
            styleDialogButton(d, DialogInterface.BUTTON_POSITIVE);
            styleDialogButton(d, DialogInterface.BUTTON_NEGATIVE);
            styleDialogButton(d, DialogInterface.BUTTON_NEUTRAL);
            return d;
        }

        private void styleDialogButton(AlertDialog d, int which) {
            android.widget.Button b = d.getButton(which);
            if (b == null) return;
            String label = String.valueOf(b.getText());
            boolean danger = label.toLowerCase().contains("permanen");
            b.setTextColor(danger ? pal.danger
                    : which == DialogInterface.BUTTON_NEGATIVE
                            ? pal.muted : pal.accent);
            b.setTextSize(15);
            b.setTypeface(Typeface.DEFAULT_BOLD);
            b.setAllCaps(false);
            b.setMinHeight(dp(48));
        }
    }

    // ============================================================ util view
    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }

    private TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setIncludeFontPadding(false);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    // ---------- ikon vektor profesional (lihat Icons.java) ----------
    private ImageView iconView(String name, int color, float sizeDp) {
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(Icons.get(name, color, dp(sizeDp)));
        iv.setScaleType(ImageView.ScaleType.CENTER);
        return iv;
    }

    private ImageView iconViewFilled(String name, int color, float sizeDp) {
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(Icons.filled(name, color, dp(sizeDp)));
        iv.setScaleType(ImageView.ScaleType.CENTER);
        return iv;
    }

    /** Pasang ikon vektor di kiri teks tombol. */
    private void setBtnIcon(TextView t, String name, int color, float sizeDp) {
        t.setCompoundDrawablesWithIntrinsicBounds(
                Icons.get(name, color, dp(sizeDp)), null, null, null);
        t.setCompoundDrawablePadding(dp(7));
    }

    private void setBtnIconFilled(TextView t, String name, int color, float sizeDp) {
        t.setCompoundDrawablesWithIntrinsicBounds(
                Icons.filled(name, color, dp(sizeDp)), null, null, null);
        t.setCompoundDrawablePadding(dp(7));
    }

    /** Tombol ikon-saja 48dp (target sentuh resmi), ikon 24dp tepat di tengah. */
    private ImageView iconButton(String name, int color, View.OnClickListener click) {
        ImageView iv = iconView(name, color, 24);
        iv.setPadding(dp(12), dp(12), dp(12), dp(12));
        iv.setBackground(rippleBg(Color.TRANSPARENT, 999));
        pressable(iv, 0.88f);
        iv.setContentDescription(iconLabel(name));
        if (click != null) iv.setOnClickListener(v -> { haptic(v); click.onClick(v); });
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        return iv;
    }

    private String iconLabel(String name) {
        switch (name) {
            case "back": return "Kembali";
            case "close": return "Tutup";
            case "search": return "Cari";
            case "share": return "Bagikan";
            case "trash": return "Hapus";
            case "heart": return "Favorit";
            case "lock": return "Brankas";
            case "info": return "Detail";
            case "more_vert": return "Lainnya";
            case "sort": return "Urutkan";
            case "check": return "Terpilih";
            case "play": return "Putar";
            case "pause": return "Jeda";
            case "eye": return "Tampilkan";
            case "eye_off": return "Sembunyikan";
            default: return name;
        }
    }

    /** Petakan glyph lama di awal label ke ikon vektor, kembalikan label bersih. */
    private String applyGlyphIcon(TextView t, String label, int color, float sizeDp) {
        String[][] map = {
            {"🔒", "lock"}, {"🗑", "trash"}, {"🙈", "eye_off"}, {"👁", "eye"},
            {"⧉", "duplicate"}, {"🗄", "storage"}, {"✨", "sparkles"},
            {"🔀", "shuffle"}, {"⛶", "fullscreen"}, {"▣", "pip"},
            {"⤴", "share"}, {"↩", "restore"}, {"✎", "edit"},
            {"⟳", "rotate"}, {"↔", "flip_h"}, {"↕", "flip_v"},
            {"⇅", "sort"}, {"▶", "play"}, {"♥", "heart"}, {"♡", "heart"},
        };
        for (String[] m : map) {
            if (label.startsWith(m[0])) {
                String clean = label.substring(m[0].length()).trim();
                if ("♥".equals(m[0])) setBtnIconFilled(t, m[1], color, sizeDp);
                else setBtnIcon(t, m[1], color, sizeDp);
                return clean;
            }
        }
        return label;
    }

    private void setPlayState(TextView btn, boolean playing) {
        if (btn == null) return;
        btn.setText("");
        btn.setCompoundDrawablesWithIntrinsicBounds(
                Icons.filled(playing ? "pause" : "play", Color.WHITE, dp(30)),
                null, null, null);
        btn.setCompoundDrawablePadding(0);
    }

    private GradientDrawable rounded(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private GradientDrawable roundedStroke(int color, int strokeColor, float radiusDp) {
        GradientDrawable g = rounded(color, radiusDp);
        g.setStroke(dp(1), strokeColor);
        return g;
    }

    private LinearLayout col() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private View spacer(int wDp, int hDp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(wDp), dp(hDp)));
        return v;
    }

    private String fmtDuration(long ms) {
        long s = ms / 1000;
        long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        if (h > 0) return String.format(Locale.US, "%d:%02d:%02d", h, m, sec);
        return String.format(Locale.US, "%d:%02d", m, sec);
    }

    private String fmtSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.US, "%.0f KB", bytes / 1024f);
        if (bytes < 1024L * 1024 * 1024) return String.format(Locale.US, "%.1f MB", bytes / 1048576f);
        return String.format(Locale.US, "%.2f GB", bytes / 1073741824f);
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private void haptic(View v) {
        if (v != null) v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
    }

    private void hapticLong(View v) {
        if (v != null) v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
    }

    /** Snackbar resmi: pesan + aksi opsional (Urungkan), melayang di atas nav. */
    private void snackbar(String msg, String actionLabel, View.OnClickListener action) {
        if (snackBox == null) return;
        main.removeCallbacks(snackHide);
        snackBox.removeAllViews();
        LinearLayout bar = row();
        bar.setBackground(rounded(pal.dark ? pal.surface2 : Color.parseColor("#1F2937"), 16));
        bar.setElevation(dp(8));
        bar.setPadding(dp(18), dp(8), dp(10), dp(8));
        TextView t = text(msg, 14, Color.WHITE, false);
        bar.addView(t, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (actionLabel != null && action != null) {
            TextView a = text(actionLabel, 14,
                    pal.dark ? pal.accent : Color.parseColor("#93C5FD"), true);
            a.setGravity(Gravity.CENTER);
            a.setMinHeight(dp(48));
            a.setPadding(dp(14), dp(10), dp(14), dp(10));
            a.setBackground(rippleBg(Color.TRANSPARENT, 999));
            a.setOnClickListener(v -> { hideSnackbar(); action.onClick(v); });
            bar.addView(a);
        }
        snackBox.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        snackBox.setVisibility(View.VISIBLE);
        snackBox.animate().cancel();
        if (motion()) {
            snackBox.setAlpha(0f);
            snackBox.setTranslationY(dp(24));
            snackBox.animate().alpha(1f).translationY(0f)
                    .setDuration(300).setInterpolator(EASE_OUT).start();
        } else { snackBox.setAlpha(1f); snackBox.setTranslationY(0f); }
        main.postDelayed(snackHide, 5200);
    }

    private void hideSnackbar() {
        if (snackBox == null || snackBox.getVisibility() != View.VISIBLE) return;
        main.removeCallbacks(snackHide);
        if (motion()) {
            snackBox.animate().cancel();
            snackBox.animate().alpha(0f).translationY(dp(18))
                    .setDuration(220).setInterpolator(EASE_DECEL)
                    .withEndAction(() -> snackBox.setVisibility(View.GONE)).start();
        } else snackBox.setVisibility(View.GONE);
    }

    /** Tombol aksi melayang (FAB pill) — selalu di atas nav bawah, area aman. */
    /** Tombol ikon+label sejajar tengah persis (LinearLayout, bukan compound). */
    private LinearLayout iconLabelBtn(String icon, String label, int bg, int fg,
                                      int heightDp, float textSp,
                                      View.OnClickListener click) {
        LinearLayout b = row();
        b.setGravity(Gravity.CENTER);
        b.setBackground(rippleBg(bg, 999));
        b.setPadding(dp(16), 0, dp(16), 0);
        b.setMinimumHeight(dp(heightDp));
        if (icon != null) {
            ImageView ic = iconView(icon, fg, 19);
            b.addView(ic, new LinearLayout.LayoutParams(dp(19), dp(19)));
            TextView gap = text("", 1, fg, false);
            b.addView(gap, new LinearLayout.LayoutParams(dp(7), 1));
        }
        TextView t = text(label, textSp, fg, true);
        t.setSingleLine(true);
        b.addView(t);
        pressable(b, 0.95f);
        b.setContentDescription(label);
        if (click != null) b.setOnClickListener(v -> { haptic(v); click.onClick(v); });
        return b;
    }

    private View fabPill(String icon, String label, int bg, int fg,
                         View.OnClickListener click) {
        LinearLayout b = iconLabelBtn(icon, label, bg, fg, 52, 14.5f, click);
        b.setElevation(dp(9));
        return b;
    }

    private void showFloating(View... pills) {
        if (fabBox == null) return;
        boolean wasVisible = fabBox.getVisibility() == View.VISIBLE;
        fabBox.removeAllViews();
        if (pills.length == 0) { fabBox.setVisibility(View.GONE); return; }
        LinearLayout rowBox = row();
        rowBox.setGravity(Gravity.CENTER);
        for (int i = 0; i < pills.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.leftMargin = dp(10);
            rowBox.addView(pills[i], lp);
        }
        fabBox.addView(rowBox);
        fabBox.setVisibility(View.VISIBLE);
        if (motion() && !wasVisible) {
            fabBox.setAlpha(0f);
            fabBox.setTranslationY(dp(30));
            fabBox.setScaleX(0.92f); fabBox.setScaleY(0.92f);
            fabBox.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                    .setDuration(340).setInterpolator(EASE_POP).start();
        } else if (motion()) {
            fabBox.animate().cancel();
            fabBox.setAlpha(1f); fabBox.setTranslationY(0f);
            fabBox.setScaleX(1f); fabBox.setScaleY(1f);
            pop(rowBox, 0.96f);
        }
    }

    private long selectionBytes(List<MediaItem> pool) {
        long total = 0;
        for (MediaItem it : pool) if (listSelection.contains(it.key())) total += it.size;
        return total;
    }

    /** Aksi melayang kontekstual per layar (duplikat/besar/sampah/pilih). */
    private void updateFloatingActions() {
        if (fabBox == null) return;
        if (viewerBox != null && viewerBox.getVisibility() == View.VISIBLE) {
            showFloating(); return;
        }
        if (selecting) {
            LinearLayout bar = row();
            bar.setBackground(rounded(pal.surface, 24));
            bar.setElevation(dp(9));
            bar.setPadding(dp(6), dp(6), dp(6), dp(6));
            String[][] acts = {{"share", "Bagikan"}, {"heart", "Favorit"},
                    {"lock", "Brankas"}, {"trash", "Hapus"}};
            for (String[] a : acts) {
                final String key = a[0];
                boolean danger = "trash".equals(key);
                LinearLayout cell = col();
                cell.setGravity(Gravity.CENTER);
                cell.setMinimumHeight(dp(52));
                cell.setPadding(0, dp(6), 0, dp(6));
                cell.setBackground(rippleBg(Color.TRANSPARENT, 18));
                ImageView ic = iconView(key, danger ? pal.danger : pal.text, 22);
                cell.addView(ic, new LinearLayout.LayoutParams(dp(22), dp(22)));
                TextView lab = text(a[1], 11.5f, danger ? pal.danger : pal.text, true);
                lab.setPadding(0, dp(3), 0, 0);
                cell.addView(lab);
                cell.setContentDescription(a[1]);
                pressable(cell, 0.92f);
                cell.setOnClickListener(v -> {
                    haptic(v);
                    if ("share".equals(key)) shareSelection();
                    else if ("heart".equals(key)) favouriteSelection();
                    else if ("lock".equals(key)) vaultSelectionDialog();
                    else deleteSelection();
                });
                bar.addView(cell, new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            int w = getResources().getDisplayMetrics().widthPixels - dp(32);
            bar.setLayoutParams(new LinearLayout.LayoutParams(w,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            showFloating(bar);
            return;
        }
        if (("duplikat".equals(subScreen) || "besar".equals(subScreen))
                && !listSelection.isEmpty()) {
            final int count = listSelection.size();
            final long bytes = selectionBytes(all);
            showFloating(fabPill("trash",
                    "Hapus " + count + " · hemat " + fmtSize(bytes),
                    pal.danger, Color.WHITE, v -> {
                        List<MediaItem> items = new ArrayList<>();
                        for (MediaItem it : all) {
                            if (listSelection.contains(it.key())) items.add(it);
                        }
                        listSelection.clear();
                        dupGroups = new ArrayList<>();
                        showFloating();
                        deleteItems(items);
                    }));
            return;
        }
        if ("sampah".equals(subScreen) && !listSelection.isEmpty()) {
            showFloating(
                fabPill("restore", "Pulihkan " + listSelection.size(),
                        pal.accent, pal.onAccent, v -> trashAction(false)),
                fabPill("trash", "Hapus permanen", pal.danger, Color.WHITE,
                        v -> confirmPermanentTrash()));
            return;
        }
        showFloating();
    }

    private void confirmPermanentTrash() {
        new AnimBuilder()
                .setTitle("Hapus permanen " + listSelection.size() + " item?")
                .setMessage("Item akan hilang selamanya dari HP ini dan "
                        + "tidak bisa dipulihkan.")
                .setPositiveButton("Hapus permanen", (d, w) -> trashAction(true))
                .setNegativeButton("Batal", null)
                .show();
    }

    /** Keadaan kosong resmi: ikon + judul + penjelasan + aksi opsional. */
    private View emptyState(String icon, String title, String desc,
                            String actionLabel, View.OnClickListener action) {
        LinearLayout box = col();
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(36), dp(36), dp(36), dp(32));
        FrameLayout icBox = new FrameLayout(this);
        icBox.setBackground(rounded(pal.chipBg, 999));
        ImageView ic = iconView(icon, pal.accent, 34);
        FrameLayout.LayoutParams icp = new FrameLayout.LayoutParams(dp(34), dp(34));
        icp.gravity = Gravity.CENTER;
        icBox.addView(ic, icp);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(dp(68), dp(68));
        bp.gravity = Gravity.CENTER_HORIZONTAL;
        box.addView(icBox, bp);
        TextView t = text(title, 16, pal.text, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(18), 0, 0);
        box.addView(t);
        if (desc != null) {
            TextView d = text(desc, 14, pal.muted, false);
            d.setGravity(Gravity.CENTER);
            d.setPadding(0, dp(7), 0, 0);
            box.addView(d);
        }
        if (actionLabel != null && action != null) {
            View btn = primaryButton(actionLabel, action);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.gravity = Gravity.CENTER_HORIZONTAL;
            lp.topMargin = dp(20);
            box.addView(btn, lp);
        }
        return box;
    }

    private View loadingState(String label) {
        LinearLayout box = col();
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(36), dp(48), dp(36), dp(36));
        ProgressBar spinner = new ProgressBar(this);
        spinner.setIndeterminate(true);
        try {
            spinner.getIndeterminateDrawable().setColorFilter(pal.accent,
                    android.graphics.PorterDuff.Mode.SRC_IN);
        } catch (Exception ignored) { }
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(dp(44), dp(44));
        sp.gravity = Gravity.CENTER_HORIZONTAL;
        box.addView(spinner, sp);
        TextView t = text(label, 14, pal.muted, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(16), 0, 0);
        box.addView(t);
        return box;
    }

    private void scheduleControlsHide() {
        main.removeCallbacks(controlsAutoHide);
        main.postDelayed(controlsAutoHide, 3500);
    }

    private void hideKeyboard() {
        try {
            InputMethodManager imm = (InputMethodManager)
                    getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null && getCurrentFocus() != null) {
                imm.hideSoftInputFromWindow(getCurrentFocus().getWindowToken(), 0);
            }
        } catch (Exception ignored) { }
    }

    // ============================================================ UI utama
    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(pal.bg);
        mainCol = col();
        mainCol.setBackgroundColor(pal.bg);
        root.addView(mainCol, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        headerBox = col();
        headerBox.setPadding(dp(16), dp(10), dp(16), dp(4));
        mainCol.addView(headerBox);

        contentBox = col();
        mainCol.addView(contentBox, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        bottomNav = new FrameLayout(this);
        bottomNav.setBackgroundColor(pal.surface);
        mainCol.addView(bottomNav);

        fabBox = new LinearLayout(this);
        fabBox.setOrientation(LinearLayout.VERTICAL);
        fabBox.setGravity(Gravity.CENTER_HORIZONTAL);
        fabBox.setPadding(dp(16), 0, dp(16), 0);
        fabBox.setVisibility(View.GONE);
        FrameLayout.LayoutParams fabLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fabLp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        fabLp.bottomMargin = dp(86);
        root.addView(fabBox, fabLp);

        snackBox = new LinearLayout(this);
        snackBox.setOrientation(LinearLayout.VERTICAL);
        snackBox.setPadding(dp(16), 0, dp(16), 0);
        snackBox.setVisibility(View.GONE);
        FrameLayout.LayoutParams snackLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        snackLp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        snackLp.bottomMargin = dp(152);
        root.addView(snackBox, snackLp);

        viewerBox = new FrameLayout(this);
        viewerBox.setBackgroundColor(Color.BLACK);
        viewerBox.setVisibility(View.GONE);
        viewerBox.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, orr, ob) -> {
            if (r - l != orr - ol) applyPageOffset();
        });
        root.addView(viewerBox, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(root);
        buildHeader();
        buildBottomNav();
    }

    private void buildHeader() {
        headerBox.removeAllViews();
        if (!selecting) wasSelecting = false;
        boolean headerEntrance = !screenKey().equals(lastScreenKey);
        if (selecting) {
            LinearLayout bar = row();
            bar.addView(iconButton("close", pal.text, v -> exitSelection()));
            bar.addView(text(selection.size() + " dipilih", 18, pal.text, true));
            View spring = new View(this);
            bar.addView(spring, new LinearLayout.LayoutParams(0, 1, 1f));
            boolean allSelected = selection.size() >= shown.size() && !shown.isEmpty();
            TextView selectAll = text(allSelected ? "Batalkan semua" : "Pilih semua",
                    14, pal.accent, true);
            selectAll.setGravity(Gravity.CENTER);
            selectAll.setMinHeight(dp(48));
            selectAll.setPadding(dp(14), dp(10), dp(14), dp(10));
            selectAll.setBackground(rippleBg(pal.chipBg, 999));
            pressable(selectAll, 0.94f);
            selectAll.setOnClickListener(v -> {
                haptic(v);
                if (allSelected) { exitSelection(); return; }
                for (MediaItem it : shown) selection.add(it.key());
                buildHeader();
                if (gridAdapter != null) gridAdapter.rebuild();
                updateFloatingActions();
            });
            bar.addView(selectAll);
            headerBox.addView(bar);
            if (!wasSelecting) animateIn(bar, 0, -14f, 0.98f);
            wasSelecting = true;
            return;
        }
        LinearLayout top = row();
        if (subScreen != null) {
            top.addView(iconButton("back", pal.text, v -> leaveSubScreen()));
        } else if (albumFilter != null) {
            top.addView(iconButton("back", pal.text,
                    v -> { albumFilter = null; refreshContent(); }));
        }
        titleView = text(subScreen != null ? subScreenTitle()
                : albumFilter != null ? albumFilter
                : "Album".equals(tab) ? "Album"
                : "Favorit".equals(tab) ? "Favorit"
                : "Lainnya".equals(tab) ? "Lainnya" : "Galeri", 28, pal.text, true);
        titleView.setSingleLine(true);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        top.addView(titleView, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (subScreen == null && ("Galeri".equals(tab) || "Favorit".equals(tab) || albumFilter != null)) {
            top.addView(headerAction("sort", v -> showSortDialog()));
        }
        // avatar inisial E seperti mockup
        TextView avatar = text("E", 14, pal.onAccent, true);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(rounded(pal.accent, 999));
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(dp(40), dp(40));
        ap.leftMargin = dp(8);
        top.addView(avatar, ap);
        headerBox.addView(top);

        if (subScreen == null && ("Galeri".equals(tab) || "Favorit".equals(tab) || albumFilter != null)) {
            searchBox = new EditText(this);
            searchBox.setHint("Cari foto, video, album…");
            searchBox.setHintTextColor(pal.muted);
            searchBox.setTextColor(pal.text);
            searchBox.setTextSize(15);
            searchBox.setSingleLine(true);
            searchBox.setMinHeight(dp(52));
            searchBox.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
            searchBox.setContentDescription("Cari foto, video, album");
            searchBox.setBackground(roundedStroke(pal.surface, pal.border, 999));
            searchBox.setPadding(dp(16), 0, dp(16), 0);
            searchBox.setGravity(Gravity.CENTER_VERTICAL);
            searchBox.setCompoundDrawablesWithIntrinsicBounds(
                    Icons.get("search", pal.muted, dp(20)), null, null, null);
            searchBox.setCompoundDrawablePadding(dp(9));
            if (!query.isEmpty()) searchBox.setText(query);
            updateSearchClear();
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sp.topMargin = dp(10);
            searchBox.setOnFocusChangeListener((v, hasFocus) -> {
                if (!motion()) return;
                v.animate().scaleX(hasFocus ? 1.015f : 1f)
                        .scaleY(hasFocus ? 1.04f : 1f)
                        .setDuration(240).setInterpolator(EASE_OUT).start();
            });
            searchBox.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
                @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
                @Override public void afterTextChanged(Editable s) {
                    query = s.toString().trim().toLowerCase(Locale.ROOT);
                    updateSearchClear();
                    applyFilter();
                }
            });
            headerBox.addView(searchBox, sp);
            searchBox.setPivotX(0f);
            if (headerEntrance) animateIn(searchBox, 30, 8f, 0.97f);

            LinearLayout chips = row();
            chips.setPadding(0, dp(10), 0, dp(2));
            String[] names = {"Semua", "Foto", "Video", "Favorit"};
            String[] chipIcons = {null, "image", "video", "heart"};
            for (int ci = 0; ci < names.length; ci++) {
                final String key = names[ci];
                boolean active = key.equals(filter);
                LinearLayout chip = row();
                chip.setGravity(Gravity.CENTER);
                chip.setBackground(rippleBg(active ? pal.accent : pal.chipBg, 999));
                chip.setPadding(dp(11), 0, dp(11), 0);
                if (chipIcons[ci] != null) {
                    ImageView ic = iconView(chipIcons[ci],
                            active ? pal.onAccent : pal.muted, 15);
                    chip.addView(ic, new LinearLayout.LayoutParams(dp(15), dp(15)));
                    chip.addView(spacer(5, 1));
                }
                TextView lab = text(key, 13.5f, active ? pal.onAccent : pal.muted, active);
                lab.setSingleLine(true);
                chip.addView(lab);
                chip.setContentDescription("Filter " + key);
                LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
                cp.rightMargin = dp(6);
                pressable(chip, 0.93f);
                chip.setOnClickListener(v -> {
                    haptic(v);
                    filter = key;
                    buildHeader();
                    applyFilter();
                    if (gridList != null && motion()) {
                        gridList.animate().cancel();
                        gridList.setAlpha(0.35f);
                        gridList.setTranslationY(dp(8));
                        gridList.animate().alpha(1f).translationY(0f)
                                .setDuration(320).setInterpolator(EASE_OUT).start();
                    }
                });
                chips.addView(chip, cp);
            }
            headerBox.addView(chips);
            if (headerEntrance) stagger(chips, 4);
            if (limitedAccess()) {
                LinearLayout banner = row();
                banner.setBackground(rounded(pal.chipBg, 16));
                banner.setPadding(dp(14), dp(6), dp(8), dp(6));
                TextView bt = text("Akses terbatas: hanya foto/video pilihanmu "
                        + "yang tampil.", 13, pal.text, false);
                banner.addView(bt, new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView manage = text("Kelola", 14, pal.accent, true);
                manage.setGravity(Gravity.CENTER);
                manage.setMinHeight(dp(48));
                manage.setPadding(dp(14), dp(10), dp(14), dp(10));
                manage.setOnClickListener(v -> {
                    Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + getPackageName()));
                    startActivity(i);
                });
                banner.addView(manage);
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                blp.topMargin = dp(10);
                headerBox.addView(banner, blp);
            }
        }
    }

    private void updateSearchClear() {
        if (searchBox == null) return;
        boolean has = searchBox.getText() != null
                && searchBox.getText().length() > 0;
        searchBox.setCompoundDrawablesWithIntrinsicBounds(
                Icons.get("search", pal.muted, dp(20)), null,
                has ? Icons.get("close", pal.muted, dp(20)) : null, null);
        searchBox.setOnTouchListener((v, e) -> {
            if (has && e.getAction() == MotionEvent.ACTION_UP
                    && e.getX() > v.getWidth() - dp(52)) {
                searchBox.setText("");
                query = "";
                updateSearchClear();
                applyFilter();
                return true;
            }
            return false;
        });
    }

    private boolean limitedAccess() {
        if (Build.VERSION.SDK_INT < 34) return false;
        boolean full = checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES)
                == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO)
                == PackageManager.PERMISSION_GRANTED;
        return !full && checkSelfPermission(
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
                == PackageManager.PERMISSION_GRANTED;
    }

    private ImageView headerAction(String icon, View.OnClickListener click) {
        return iconButton(icon, pal.text, click);
    }

    private void buildBottomNav() {
        bottomNav.removeAllViews();
        String[][] items = {{"gallery", "Galeri"}, {"albums", "Album"},
                {"heart", "Favorit"}, {"more", "Lainnya"}};
        int activeIndex = -1;
        for (int i = 0; i < items.length; i++) {
            if (items[i][1].equals(tab) && albumFilter == null) activeIndex = i;
        }
        // indikator pill yang meluncur di belakang tab aktif
        navIndicator = new View(this);
        navIndicator.setBackground(rounded(pal.chipBg, 999));
        navIndicator.setAlpha(activeIndex >= 0 ? 1f : 0f);
        FrameLayout.LayoutParams ip = new FrameLayout.LayoutParams(dp(64), dp(48));
        ip.gravity = Gravity.CENTER_VERTICAL | Gravity.START;
        bottomNav.addView(navIndicator, ip);

        navRow = row();
        navRow.setPadding(dp(8), dp(4), dp(8), dp(6));
        bottomNav.addView(navRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        for (int i = 0; i < items.length; i++) {
            final String name = items[i][1];
            boolean active = i == activeIndex;
            LinearLayout cell = col();
            cell.setGravity(Gravity.CENTER);
            ImageView icon = active
                    ? iconViewFilled(items[i][0], pal.accent, 23)
                    : iconView(items[i][0], pal.muted, 23);
            TextView label = text(name, 11.5f, active ? pal.accent : pal.muted, active);
            label.setGravity(Gravity.CENTER);
            cell.addView(icon);
            cell.addView(label);
            cell.setPadding(0, dp(4), 0, dp(2));
            cell.setMinimumHeight(dp(52));
            cell.setContentDescription(name + (active ? ", tab aktif" : ""));
            pressable(cell, 0.92f);
            if (active && lastNavIndex != i) {
                icon.post(() -> pop(icon, 0.72f));
                animateTextColor(label, pal.muted, pal.accent);
            }
            cell.setOnClickListener(v -> {
                haptic(v);
                hideKeyboard();
                if ("brankas".equals(subScreen)) vaultUnlocked = false;
                subScreen = null;
                tab = name;
                albumFilter = null;
                if ("Favorit".equals(name)) filter = "Favorit";
                else if ("Galeri".equals(name) && "Favorit".equals(filter)) filter = "Semua";
                refreshContent();
            });
            navRow.addView(cell, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        final int fromIndex = lastNavIndex;
        final int toIndex = activeIndex;
        final View indicator = navIndicator;
        bottomNav.post(() -> {
            int w = bottomNav.getWidth();
            if (w == 0 || toIndex < 0) return;
            int cellW = (w - dp(16)) / items.length;
            FrameLayout.LayoutParams lp =
                    (FrameLayout.LayoutParams) indicator.getLayoutParams();
            lp.width = cellW - dp(14);
            lp.height = dp(48);
            lp.leftMargin = dp(8) + dp(7);
            indicator.setLayoutParams(lp);
            float target = toIndex * cellW;
            if (motion() && fromIndex >= 0 && fromIndex != toIndex) {
                indicator.setTranslationX(fromIndex * cellW);
                indicator.animate().translationX(target).alpha(1f)
                        .setDuration(360).setInterpolator(EASE_OUT).start();
            } else {
                indicator.setTranslationX(target);
                indicator.setAlpha(1f);
            }
        });
        if (activeIndex >= 0) lastNavIndex = activeIndex;
    }

    private String screenKey() {
        if (!hasPermission()) return "izin";
        if (subScreen != null) return "sub:" + subScreen;
        if (albumFilter != null) return "album:" + albumFilter;
        return "tab:" + tab;
    }

    private int screenOrder() {
        if (!hasPermission()) return -1;
        if (subScreen != null) return 6;
        if (albumFilter != null) return 5;
        if ("Album".equals(tab)) return 1;
        if ("Favorit".equals(tab)) return 2;
        if ("Lainnya".equals(tab)) return 3;
        return 0;
    }

    private void refreshContent() {
        if (gridList != null && gridList.getParent() != null
                && gridList.getFirstVisiblePosition() >= 0) {
            gridFirstPos = gridList.getFirstVisiblePosition();
            View first = gridList.getChildAt(0);
            gridFirstOffset = first == null ? 0 : first.getTop() - gridList.getPaddingTop();
        }
        String key = screenKey();
        int order = screenOrder();
        boolean changed = !key.equals(lastScreenKey);
        int dir = order >= lastScreenOrder ? 1 : -1;
        buildHeader();
        buildBottomNav();
        contentBox.removeAllViews();
        if (!hasPermission()) showPermissionScreen();
        else if (subScreen != null) showSubScreen();
        else if ("Album".equals(tab) && albumFilter == null) showAlbums();
        else if ("Lainnya".equals(tab)) showSettings();
        else showGrid();
        if (changed && motion()) {
            // transisi layar: geser searah urutan tab + fade, header menyusul halus
            contentBox.animate().cancel();
            contentBox.setAlpha(0f);
            contentBox.setTranslationX(dir * dp(30));
            contentBox.setTranslationY(dp(6));
            contentBox.animate().alpha(1f).translationX(0f).translationY(0f)
                    .setDuration(360).setInterpolator(EASE_OUT).start();
            headerBox.animate().cancel();
            headerBox.setAlpha(0.35f);
            headerBox.setTranslationY(-dp(8));
            headerBox.animate().alpha(1f).translationY(0f)
                    .setDuration(320).setInterpolator(EASE_OUT).start();
            // isi scroll (album/pengaturan/sub-layar) muncul berjenjang
            if (contentBox.getChildCount() > 0
                    && contentBox.getChildAt(0) instanceof ScrollView) {
                ScrollView sv = (ScrollView) contentBox.getChildAt(0);
                if (sv.getChildCount() > 0 && sv.getChildAt(0) instanceof ViewGroup) {
                    stagger((ViewGroup) sv.getChildAt(0), 12);
                }
            }
        }
        lastScreenKey = key;
        lastScreenOrder = order;
        updateFloatingActions();
    }

    // ============================================================ splash
    private void showSplash() {
        final FrameLayout splash = new FrameLayout(this);
        splash.setBackgroundColor(pal.bg);
        LinearLayout center = col();
        center.setGravity(Gravity.CENTER);
        ImageView mark = new ImageView(this);
        mark.setImageDrawable(Icons.logo(dp(96)));
        center.addView(mark, new LinearLayout.LayoutParams(dp(96), dp(96)));
        TextView name = text("GaleriKu", 26, pal.text, true);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(16), 0, 0);
        center.addView(name);
        TextView sub = text("Foto & video, satu tempat", 14, pal.muted, false);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(4), 0, 0);
        center.addView(sub);
        splash.addView(center, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(splash, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (animationsOff()) {
            main.postDelayed(() -> root.removeView(splash), 250);
            return;
        }
        mark.setScaleX(0.5f); mark.setScaleY(0.5f); mark.setAlpha(0f);
        mark.animate().scaleX(1f).scaleY(1f).alpha(1f)
                .setDuration(540).setInterpolator(EASE_POP).start();
        animateIn(name, 130, 14f, 0.96f);
        animateIn(sub, 220, 12f, 0.97f);
        main.postDelayed(() -> {
            // circular reveal: lingkaran membesar dari tengah membuka layar utama
            int cx = splash.getWidth() / 2, cy = splash.getHeight() / 2;
            float radius = (float) Math.hypot(cx, cy);
            try {
                android.animation.Animator anim = ViewAnimationUtils
                        .createCircularReveal(mainCol, cx, cy, 0f, radius);
                anim.setDuration(620);
                anim.setInterpolator(EASE_OUT);
                splash.animate().alpha(0f).setDuration(620)
                        .setInterpolator(EASE_OUT)
                        .withEndAction(() -> root.removeView(splash)).start();
                anim.start();
            } catch (Exception e) {
                root.removeView(splash);
            }
        }, 680);
    }

    // ============================================================ izin
    private String[] neededPermissions() {
        if (Build.VERSION.SDK_INT >= 33) {
            return new String[]{Manifest.permission.READ_MEDIA_IMAGES,
                    Manifest.permission.READ_MEDIA_VIDEO};
        }
        return new String[]{Manifest.permission.READ_EXTERNAL_STORAGE};
    }

    private boolean hasPermission() {
        for (String p : neededPermissions()) {
            if (checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED) return true;
        }
        if (Build.VERSION.SDK_INT >= 34
                && checkSelfPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
                        == PackageManager.PERMISSION_GRANTED) return true;
        return false;
    }

    private void showPermissionScreen() {
        contentBox.removeAllViews();
        LinearLayout box = col();
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(36), dp(24), dp(36), dp(24));
        ImageView mark = new ImageView(this);
        mark.setImageDrawable(Icons.logo(dp(84)));
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(dp(84), dp(84));
        mp.gravity = Gravity.CENTER_HORIZONTAL;
        box.addView(mark, mp);
        TextView t = text("Izinkan akses foto & video", 21, pal.text, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(20), 0, 0);
        box.addView(t);
        TextView d = text("GaleriKu membaca foto dan video di HP-mu langsung dari "
                + "penyimpanan. Semua tetap di HP, tanpa akun dan tanpa internet.",
                15, pal.muted, false);
        d.setGravity(Gravity.CENTER);
        d.setPadding(0, dp(10), 0, 0);
        box.addView(d);
        TextView btn = text("Izinkan", 16, pal.onAccent, true);
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(rippleBg(pal.accent, 999));
        pressable(btn, 0.94f);
        btn.setPadding(dp(36), dp(14), dp(36), dp(14));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.gravity = Gravity.CENTER_HORIZONTAL;
        bp.topMargin = dp(24);
        btn.setOnClickListener(v -> requestPermissions(neededPermissions(), REQ_PERM));
        box.addView(btn, bp);
        TextView settings = text("Buka Pengaturan", 14, pal.accent, true);
        settings.setGravity(Gravity.CENTER);
        settings.setPadding(dp(16), dp(14), dp(16), dp(14));
        pressable(settings, 0.94f);
        settings.setOnClickListener(v -> {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName()));
            startActivity(i);
        });
        box.addView(settings);
        contentBox.addView(box, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        stagger(box, 6);
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code == REQ_PERM) {
            if (hasPermission()) loadMedia();
            else {
                refreshContent();
                snackbar("Izin belum diberikan, galeri belum bisa tampil.",
                        "Izinkan", v -> requestPermissions(neededPermissions(), REQ_PERM));
            }
        }
    }

    // ============================================================ data MediaStore
    private void loadMedia() {
        if (!mediaLoadedOnce && all.isEmpty() && hasPermission()) {
            contentBox.removeAllViews();
            contentBox.addView(loadingState("Memuat foto & video…"),
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT));
        }
        io.execute(() -> {
            List<MediaItem> items = new ArrayList<>();
            queryInto(items, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false);
            queryInto(items, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true);
            main.post(() -> {
                Collections.sort(items, (a, b) -> Long.compare(b.dateAdded, a.dateAdded));
                all.clear();
                all.addAll(items);
                mediaLoadedOnce = true;
                refreshContent();
                if (!prefs.getBoolean("onboarded", false)) {
                    prefs.edit().putBoolean("onboarded", true).apply();
                    new AnimBuilder()
                            .setIcon(Icons.logo(dp(40)))
                            .setTitle("Selamat datang di GaleriKu")
                            .setMessage("• Ketuk foto/video untuk membuka, geser "
                                    + "kanan-kiri untuk berpindah.\n"
                                    + "• Tahan foto untuk memilih banyak.\n"
                                    + "• Cubit grid untuk mengubah jumlah kolom.\n"
                                    + "• Video diputar langsung di sini, "
                                    + "double-tap untuk maju/mundur 10 detik.")
                            .setPositiveButton("Mulai", null)
                            .show();
                }
            });
        });
    }

    private void queryInto(List<MediaItem> out, Uri collection, boolean video) {
        List<String> cols = new ArrayList<>();
        cols.add(MediaStore.MediaColumns._ID);
        cols.add(MediaStore.MediaColumns.DISPLAY_NAME);
        cols.add(MediaStore.MediaColumns.MIME_TYPE);
        cols.add(MediaStore.MediaColumns.DATE_ADDED);
        cols.add(MediaStore.MediaColumns.SIZE);
        cols.add(MediaStore.MediaColumns.WIDTH);
        cols.add(MediaStore.MediaColumns.HEIGHT);
        cols.add(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME);
        if (Build.VERSION.SDK_INT >= 29) cols.add(MediaStore.MediaColumns.RELATIVE_PATH);
        if (video) cols.add(MediaStore.Video.Media.DURATION);
        String[] projection = cols.toArray(new String[0]);
        Cursor c = null;
        try {
            c = getContentResolver().query(collection, projection, null, null,
                    MediaStore.MediaColumns.DATE_ADDED + " DESC");
            if (c == null) return;
            while (c.moveToNext()) {
                MediaItem it = new MediaItem();
                it.id = c.getLong(0);
                it.uri = ContentUris.withAppendedId(collection, it.id);
                it.name = safe(c.getString(1));
                it.mime = safe(c.getString(2));
                it.dateAdded = c.getLong(3);
                it.size = c.getLong(4);
                it.width = c.getInt(5);
                it.height = c.getInt(6);
                it.bucket = safe(c.getString(7));
                int idx = 8;
                if (Build.VERSION.SDK_INT >= 29) it.path = safe(c.getString(idx++));
                if (video) it.duration = c.getLong(idx);
                it.isVideo = video;
                if (it.size > 0) out.add(it);
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
    }

    private String safe(String s) { return s == null ? "" : s; }

    // ============================================================ filter & urut
    private void applyFilter() {
        List<MediaItem> result = new ArrayList<>();
        for (MediaItem it : all) {
            if (albumFilter == null && hiddenBuckets.contains(it.bucket)) continue;
            if (albumFilter != null && !albumFilter.equals(it.bucket)) continue;
            if ("Foto".equals(filter) && it.isVideo) continue;
            if ("Video".equals(filter) && !it.isVideo) continue;
            if ("Favorit".equals(filter) && !favourites.contains(it.key())) continue;
            if (!query.isEmpty()) {
                String hay = (it.name + " " + it.bucket + " " + it.path).toLowerCase(Locale.ROOT);
                if (!hay.contains(query)) continue;
            }
            result.add(it);
        }
        Comparator<MediaItem> cmp;
        switch (sortMode) {
            case 1: cmp = (a, b) -> Long.compare(a.dateAdded, b.dateAdded); break;
            case 2: cmp = (a, b) -> a.name.compareToIgnoreCase(b.name); break;
            case 3: cmp = (a, b) -> Long.compare(b.size, a.size); break;
            default: cmp = (a, b) -> Long.compare(b.dateAdded, a.dateAdded);
        }
        Collections.sort(result, cmp);
        shown = result;
        if (gridAdapter != null) gridAdapter.rebuild();
        if (gridEmptyBox != null) {
            gridEmptyBox.removeAllViews();
            gridEmptyBox.setVisibility(result.isEmpty() ? View.VISIBLE : View.GONE);
            if (result.isEmpty()) {
                if (!query.isEmpty()) {
                    gridEmptyBox.addView(emptyState("search",
                            "Tidak ada hasil",
                            "Tidak ada yang cocok dengan \u201c" + query
                                    + "\u201d. Coba kata lain.",
                            "Hapus pencarian", v -> {
                                query = "";
                                if (searchBox != null) searchBox.setText("");
                                applyFilter();
                            }));
                } else if ("Favorit".equals(filter)) {
                    gridEmptyBox.addView(emptyState("heart",
                            "Belum ada favorit",
                            "Ketuk ikon hati saat membuka foto atau video "
                                    + "untuk menyimpannya di sini.",
                            "Lihat semua", v -> {
                                filter = "Semua"; tab = "Galeri";
                                refreshContent();
                            }));
                } else if ("Video".equals(filter)) {
                    gridEmptyBox.addView(emptyState("video", "Belum ada video",
                            "Video yang kamu rekam atau unduh akan tampil di sini.",
                            null, null));
                } else if ("Foto".equals(filter)) {
                    gridEmptyBox.addView(emptyState("image", "Belum ada foto",
                            "Foto yang kamu ambil atau unduh akan tampil di sini.",
                            null, null));
                } else {
                    gridEmptyBox.addView(emptyState("gallery",
                            "Belum ada foto atau video",
                            "Ambil foto atau video, lalu kembali ke sini.",
                            "Muat ulang", v -> loadMedia()));
                }
            }
        }
    }

    private void showSortDialog() {
        String[] names = {"Terbaru dulu", "Terlama dulu", "Nama A–Z", "Ukuran terbesar"};
        new AnimBuilder()
                .setTitle("Urutkan")
                .setSingleChoiceItems(names, sortMode, (d, which) -> {
                    sortMode = which;
                    prefs.edit().putInt("sort", which).apply();
                    applyFilter();
                    d.dismiss();
                })
                .show();
    }

    // ============================================================ grid
    private void showGrid() {
        contentBox.removeAllViews();
        gridList = new ListView(this);
        gridList.setDivider(null);
        gridList.setDividerHeight(0);
        gridList.setSelector(android.R.color.transparent);
        gridList.setPadding(dp(6), dp(2), dp(6), dp(16));
        gridList.setClipToPadding(false);
        gridAdapter = new GridAdapter();
        gridList.setAdapter(gridAdapter);
        // pinch di grid mengubah jumlah kolom
        final ScaleGestureDetector pinch = new ScaleGestureDetector(this,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    private float accum = 1f;
                    @Override public boolean onScale(ScaleGestureDetector d) {
                        accum *= d.getScaleFactor();
                        if (accum > 1.35f && columns > 2) {
                            columns--; accum = 1f; saveColumns();
                        } else if (accum < 0.74f && columns < 5) {
                            columns++; accum = 1f; saveColumns();
                        }
                        return true;
                    }
                });
        FrameLayout wrap = new FrameLayout(this);
        wrap.addView(gridList, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        gridEmptyBox = new LinearLayout(this);
        gridEmptyBox.setOrientation(LinearLayout.VERTICAL);
        gridEmptyBox.setGravity(Gravity.CENTER);
        gridEmptyBox.setVisibility(View.GONE);
        FrameLayout.LayoutParams ep = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        ep.gravity = Gravity.CENTER;
        wrap.addView(gridEmptyBox, ep);
        contentBox.addView(wrap, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        gridStaggerPending = true;
        animatedGridRows.clear();
        applyFilter();
        if (gridFirstPos > 0) {
            final int pos = gridFirstPos, off = gridFirstOffset;
            gridList.post(() -> gridList.setSelectionFromTop(pos, off));
        }
        // tarik ke bawah di posisi paling atas = muat ulang (seperti aplikasi resmi)
        final float[] pullDown = {0f};
        gridList.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override public void onScrollStateChanged(AbsListView v, int state) {
                if (state == AbsListView.OnScrollListener.SCROLL_STATE_TOUCH_SCROLL) {
                    hideKeyboard();
                }
            }
            @Override public void onScroll(AbsListView v, int first, int count,
                                           int total) { }
        });
        gridList.setOnTouchListener((v, e) -> {
            if (e.getPointerCount() > 1) { pinch.onTouchEvent(e); return true; }
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                pullDown[0] = e.getRawY();
            } else if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                boolean atTop = gridList.getFirstVisiblePosition() == 0
                        && (gridList.getChildAt(0) == null
                        || gridList.getChildAt(0).getTop() >= gridList.getPaddingTop() - 2);
                if (atTop && e.getRawY() - pullDown[0] > dp(110)) {
                    haptic(v);
                    snackbar("Memuat ulang galeri…", null, null);
                    mediaLoadedOnce = false;
                    loadMedia();
                }
            }
            return false;
        });
        main.postDelayed(() -> gridStaggerPending = false, 950);
    }

    private void saveColumns() {
        prefs.edit().putInt("columns", columns).apply();
        if (gridAdapter != null) gridAdapter.rebuild();
        toast(columns + " kolom");
    }

    private String dateLabel(long epochSec) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(epochSec * 1000L);
        Calendar today = Calendar.getInstance();
        Calendar yesterday = Calendar.getInstance();
        yesterday.add(Calendar.DAY_OF_YEAR, -1);
        if (sameDay(cal, today)) return "Hari ini";
        if (sameDay(cal, yesterday)) return "Kemarin";
        return new SimpleDateFormat("d MMMM yyyy", new Locale("id", "ID"))
                .format(new Date(epochSec * 1000L));
    }

    private boolean sameDay(Calendar a, Calendar b) {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR)
                && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    /** Baris list = judul tanggal atau satu baris ubin. */
    private class GridAdapter extends BaseAdapter {
        private final List<Object> rows = new ArrayList<>(); // String judul / List<MediaItem>

        void rebuild() {
            rows.clear();
            String lastLabel = null;
            List<MediaItem> rowItems = null;
            for (MediaItem it : shown) {
                String label = dateLabel(it.dateAdded);
                if (!label.equals(lastLabel)) {
                    lastLabel = label;
                    rows.add(label);
                    rowItems = null;
                }
                if (rowItems == null || rowItems.size() >= columns) {
                    rowItems = new ArrayList<>();
                    rows.add(rowItems);
                }
                rowItems.add(it);
            }
            notifyDataSetChanged();
        }

        @Override public int getCount() { return rows.size(); }
        @Override public Object getItem(int pos) { return rows.get(pos); }
        @Override public long getItemId(int pos) { return pos; }
        @Override public int getViewTypeCount() { return 2; }
        @Override public int getItemViewType(int pos) {
            return rows.get(pos) instanceof String ? 0 : 1;
        }
        @Override public boolean isEnabled(int pos) { return false; }

        @Override public View getView(int pos, View convert, ViewGroup parent) {
            Object rowObj = rows.get(pos);
            if (rowObj instanceof String) {
                TextView t;
                if (convert instanceof TextView) t = (TextView) convert;
                else {
                    t = text("", 15, pal.text, true);
                    t.setPadding(dp(6), dp(14), dp(6), dp(7));
                }
                t.setText((String) rowObj);
                t.setTextColor(pal.text);
                if (gridStaggerPending && pos < 14 && animatedGridRows.add(pos)) {
                    animateIn(t, pos * 30L, 14f, 0.98f);
                }
                return t;
            }
            @SuppressWarnings("unchecked")
            List<MediaItem> items = (List<MediaItem>) rowObj;
            LinearLayout rowView;
            if (convert instanceof LinearLayout) rowView = (LinearLayout) convert;
            else {
                rowView = new LinearLayout(MainActivity.this);
                rowView.setOrientation(LinearLayout.HORIZONTAL);
            }
            rowView.removeAllViews();
            int screenW = getResources().getDisplayMetrics().widthPixels;
            int cell = (screenW - dp(12) - dp(3) * (columns - 1)) / columns;
            for (int i = 0; i < columns; i++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cell, cell);
                if (i > 0) lp.leftMargin = dp(3);
                lp.bottomMargin = dp(3);
                if (i < items.size()) rowView.addView(makeTile(items.get(i), cell), lp);
                else {
                    View empty = new View(MainActivity.this);
                    rowView.addView(empty, lp);
                }
            }
            if (gridStaggerPending && pos < 14 && animatedGridRows.add(pos)) {
                animateIn(rowView, pos * 30L, 18f, 0.97f);
            }
            return rowView;
        }
    }

    private View makeTile(final MediaItem item, int cellPx) {
        FrameLayout tile = new FrameLayout(this);
        int radius = columns <= 3 ? 12 : 8;
        tile.setBackground(rounded(pal.surface2, radius));
        tile.setClipToOutline(true);
        tile.setForeground(rippleFg(radius));
        pressable(tile, 0.955f);
        ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        tile.addView(img, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        thumbs.load(item, img, Math.max(240, cellPx));

        if (item.isVideo) {
            LinearLayout badge = row();
            badge.setGravity(Gravity.CENTER);
            badge.setBackground(rounded(Color.argb(160, 0, 0, 0), 999));
            badge.setPadding(dp(7), dp(3), dp(8), dp(3));
            ImageView playIc = iconViewFilled("play", Color.WHITE, 11);
            badge.addView(playIc, new LinearLayout.LayoutParams(dp(11), dp(11)));
            badge.addView(spacer(3, 1));
            TextView dur = text(fmtDuration(item.duration), 11, Color.WHITE, true);
            dur.setSingleLine(true);
            badge.addView(dur);
            FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bp.gravity = Gravity.BOTTOM | Gravity.END;
            bp.rightMargin = dp(6); bp.bottomMargin = dp(6);
            tile.addView(badge, bp);
        }
        if (favourites.contains(item.key())) {
            ImageView heart = iconViewFilled("heart", Color.parseColor("#F43F5E"), 14);
            heart.setBackground(rounded(Color.argb(120, 0, 0, 0), 999));
            heart.setPadding(dp(4), dp(4), dp(4), dp(4));
            FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(dp(22), dp(22));
            hp.gravity = Gravity.TOP | Gravity.END;
            hp.rightMargin = dp(6); hp.topMargin = dp(6);
            tile.addView(heart, hp);
        }
        if (selecting && selection.contains(item.key())) {
            View veil = new View(this);
            veil.setBackgroundColor(Color.argb(90, Color.red(pal.accent),
                    Color.green(pal.accent), Color.blue(pal.accent)));
            tile.addView(veil, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            ImageView check = iconView("check", pal.onAccent, 15);
            check.setPadding(dp(5), dp(5), dp(5), dp(5));
            check.setBackground(rounded(pal.accent, 999));
            FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(dp(25), dp(25));
            cp.gravity = Gravity.TOP | Gravity.START;
            cp.leftMargin = dp(6); cp.topMargin = dp(6);
            tile.addView(check, cp);
            if (item.key().equals(lastToggledKey)) animateIn(check, 0, 0f, 0.35f);
        }
        tile.setContentDescription((item.isVideo ? "Video " : "Foto ") + item.name
                + (item.isVideo ? ", durasi " + fmtDuration(item.duration) : "")
                + (favourites.contains(item.key()) ? ", favorit" : ""));
        tile.setOnClickListener(v -> {
            if (selecting) {
                haptic(v);
                lastToggledKey = item.key();
                if (!selection.remove(item.key())) selection.add(item.key());
                if (selection.isEmpty()) exitSelection();
                else { buildHeader(); gridAdapter.rebuild(); updateFloatingActions(); }
            } else {
                openViewer(shown, shown.indexOf(item));
            }
        });
        tile.setOnLongClickListener(v -> {
            if (item.inVault) { vaultItemMenu(item); return true; }
            if (!selecting) {
                hapticLong(v);
                selecting = true;
                selection.clear();
                lastToggledKey = item.key();
                selection.add(item.key());
                buildHeader();
                gridAdapter.rebuild();
                updateFloatingActions();
            }
            return true;
        });
        return tile;
    }

    private void exitSelection() {
        selecting = false;
        selection.clear();
        buildHeader();
        if (gridAdapter != null) gridAdapter.rebuild();
        updateFloatingActions();
    }

    private List<MediaItem> selectedItems() {
        List<MediaItem> out = new ArrayList<>();
        for (MediaItem it : all) if (selection.contains(it.key())) out.add(it);
        return out;
    }

    private void favouriteSelection() {
        for (String k : selection) {
            if (!favourites.remove(k)) favourites.add(k);
        }
        saveFavourites();
        int n = selection.size();
        exitSelection();
        applyFilter();
        snackbar(n + " item diperbarui favoritnya", null, null);
    }

    private void saveFavourites() {
        prefs.edit().putStringSet("favourites", favourites).apply();
    }

    private void shareItems(List<MediaItem> items) {
        if (items.isEmpty()) return;
        Intent intent;
        if (items.size() == 1) {
            intent = new Intent(Intent.ACTION_SEND);
            intent.setType(items.get(0).mime.isEmpty() ? "*/*" : items.get(0).mime);
            intent.putExtra(Intent.EXTRA_STREAM, items.get(0).uri);
        } else {
            intent = new Intent(Intent.ACTION_SEND_MULTIPLE);
            intent.setType("*/*");
            ArrayList<Uri> uris = new ArrayList<>();
            for (MediaItem it : items) uris.add(it.uri);
            intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(intent, "Bagikan"));
    }

    private void shareSelection() {
        shareItems(selectedItems());
        exitSelection();
    }

    /** Hapus dengan pilihan: ke sampah (bawaan) atau permanen langsung. */
    private void deleteItems(final List<MediaItem> items) {
        if (items.isEmpty()) return;
        if (prefs.getBoolean("delete_permanent_default", false)) {
            confirmPermanentDelete(items);
            return;
        }
        new AnimBuilder()
                .setTitle("Hapus " + items.size() + " item?")
                .setMessage("Pindah ke sampah bisa dipulihkan selama 30 hari. "
                        + "Hapus permanen langsung hilang selamanya dan "
                        + "tidak bisa diurungkan.")
                .setPositiveButton("Ke sampah",
                        (d, w) -> trashItemsNow(items))
                .setNeutralButton("Hapus permanen",
                        (d, w) -> confirmPermanentDelete(items))
                .setNegativeButton("Batal", null)
                .show();
    }

    private void confirmPermanentDelete(final List<MediaItem> items) {
        new AnimBuilder()
                .setTitle("Hapus permanen " + items.size() + " item?")
                .setMessage("Item langsung hilang selamanya dari HP ini, "
                        + "tidak masuk sampah, dan tidak bisa dipulihkan "
                        + "atau diurungkan.")
                .setPositiveButton("Hapus permanen",
                        (d, w) -> permanentDeleteNow(items))
                .setNegativeButton("Batal", null)
                .show();
    }

    private void trashItemsNow(final List<MediaItem> items) {
        if (Build.VERSION.SDK_INT >= 30) {
            List<Uri> uris = new ArrayList<>();
            for (MediaItem it : items) uris.add(it.uri);
            pendingTrashUris = uris;
            pendingTrashCount = items.size();
            try {
                android.app.PendingIntent pi = MediaStore.createTrashRequest(
                        getContentResolver(), uris, true);
                startIntentSenderForResult(pi.getIntentSender(), REQ_TRASH, null, 0, 0, 0);
                return;
            } catch (Exception ignored) { }
        }
        permanentDeleteNow(items);
    }

    private void permanentDeleteNow(final List<MediaItem> items) {
        if (Build.VERSION.SDK_INT >= 30) {
            List<Uri> uris = new ArrayList<>();
            for (MediaItem it : items) uris.add(it.uri);
            try {
                android.app.PendingIntent pi = MediaStore.createDeleteRequest(
                        getContentResolver(), uris);
                startIntentSenderForResult(pi.getIntentSender(),
                        REQ_TRASH_DELETE, null, 0, 0, 0);
                return;
            } catch (Exception ignored) { }
        }
        int ok = 0;
        for (MediaItem it : items) {
            try { ok += getContentResolver().delete(it.uri, null, null); }
            catch (Exception ignored) { }
        }
        toast(ok + " item dihapus permanen");
        loadMedia();
    }

    private void deleteSelection() {
        List<MediaItem> items = selectedItems();
        exitSelection();
        deleteItems(items);
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code == REQ_TRASH && result == RESULT_OK) {
            final List<Uri> trashed = new ArrayList<>(pendingTrashUris);
            int n = pendingTrashCount;
            pendingTrashUris = new ArrayList<>();
            pendingTrashCount = 0;
            loadMedia();
            snackbar(n + " item dipindah ke sampah", "Urungkan", v -> {
                if (Build.VERSION.SDK_INT >= 30 && !trashed.isEmpty()) {
                    try {
                        android.app.PendingIntent pi = MediaStore.createTrashRequest(
                                getContentResolver(), trashed, false);
                        startIntentSenderForResult(pi.getIntentSender(),
                                REQ_TRASH_RESTORE, null, 0, 0, 0);
                    } catch (Exception e) {
                        toast("Tidak bisa mengurungkan di HP ini");
                    }
                }
            });
        }
        if ((code == REQ_TRASH_RESTORE || code == REQ_TRASH_DELETE) && result == RESULT_OK) {
            snackbar(code == REQ_TRASH_RESTORE
                    ? "Dipulihkan dari sampah" : "Dihapus permanen", null, null);
            listSelection.clear();
            loadMedia();
            if ("sampah".equals(subScreen)) loadTrash();
        }
    }

    // ============================================================ album
    private void showAlbums() {
        contentBox.removeAllViews();
        Map<String, List<MediaItem>> byBucket = new LinkedHashMap<>();
        for (MediaItem it : all) {
            if (hiddenBuckets.contains(it.bucket)) continue;
            String b = it.bucket.isEmpty() ? "Lainnya" : it.bucket;
            List<MediaItem> list = byBucket.get(b);
            if (list == null) { list = new ArrayList<>(); byBucket.put(b, list); }
            list.add(it);
        }
        List<Map.Entry<String, List<MediaItem>>> albums =
                new ArrayList<>(byBucket.entrySet());
        Collections.sort(albums, (a, b) -> Integer.compare(b.getValue().size(), a.getValue().size()));

        ScrollView scroll = new ScrollView(this);
        LinearLayout box = col();
        box.setPadding(dp(16), dp(6), dp(16), dp(20));
        int cols = 2;
        for (int i = 0; i < albums.size(); i += cols) {
            LinearLayout rowView = row();
            rowView.setGravity(Gravity.TOP);
            for (int j = 0; j < cols; j++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (j > 0) lp.leftMargin = dp(10);
                lp.bottomMargin = dp(14);
                if (i + j < albums.size()) {
                    rowView.addView(makeAlbumCard(albums.get(i + j)), lp);
                } else {
                    rowView.addView(new View(this), lp);
                }
            }
            box.addView(rowView);
        }
        if (albums.isEmpty()) {
            box.addView(emptyState("albums", "Belum ada album",
                    "Album muncul otomatis dari folder foto dan videomu.",
                    "Muat ulang", v -> loadMedia()));
        }
        scroll.addView(box);
        contentBox.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private View makeAlbumCard(final Map.Entry<String, List<MediaItem>> entry) {
        LinearLayout card = col();
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int cover = (screenW - dp(36) - dp(12)) / 2;
        FrameLayout coverBox = new FrameLayout(this);
        coverBox.setBackground(rounded(pal.surface2, 14));
        coverBox.setClipToOutline(true);
        ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        coverBox.addView(img, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        thumbs.load(entry.getValue().get(0), img, cover);
        card.addView(coverBox, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) (cover * 0.78f)));
        TextView name = text(entry.getKey(), 15, pal.text, true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setPadding(dp(2), dp(9), dp(2), 0);
        card.addView(name);
        int videos = 0;
        for (MediaItem it : entry.getValue()) if (it.isVideo) videos++;
        TextView count = text(entry.getValue().size() + " item"
                + (videos > 0 ? " · " + videos + " video" : ""), 13, pal.muted, false);
        count.setPadding(dp(2), dp(2), dp(2), 0);
        card.addView(count);
        card.setOnLongClickListener(v -> {
            new AnimBuilder()
                    .setTitle(entry.getKey())
                    .setItems(new String[]{"Buka album", "Sembunyikan folder ini"},
                            (d, w) -> {
                        if (w == 0) {
                            albumFilter = entry.getKey();
                            tab = "Galeri"; filter = "Semua";
                            refreshContent();
                            return;
                        }
                        hiddenBuckets.add(entry.getKey());
                        saveHidden();
                        refreshContent();
                        snackbar("Folder disembunyikan", "Urungkan", u -> {
                            hiddenBuckets.remove(entry.getKey());
                            saveHidden();
                            refreshContent();
                        });
                    }).show();
            return true;
        });
        coverBox.setForeground(rippleFg(14));
        card.setContentDescription("Album " + entry.getKey() + ", "
                + entry.getValue().size() + " item");
        pressable(card, 0.97f);
        card.setOnClickListener(v -> {
            albumFilter = entry.getKey();
            tab = "Galeri";
            filter = "Semua";
            refreshContent();
        });
        return card;
    }

    private TextView emptyText(String s) {
        TextView t = text(s, 15, pal.muted, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(24), dp(48), dp(24), dp(24));
        return t;
    }

    // ============================================================ lainnya / pengaturan
    private void showSettings() {
        contentBox.removeAllViews();
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = col();
        box.setPadding(dp(16), dp(2), dp(16), dp(24));

        box.addView(sectionTitle("Tampilan"));
        LinearLayout themeRow = row();
        themeRow.setBackground(rounded(pal.surface, 18));
        themeRow.setPadding(dp(4), dp(4), dp(4), dp(4));
        String[][] modes = {{"sistem", "Sistem"}, {"terang", "Terang"}, {"gelap", "Gelap"}};
        String[] modeIcons = {"phone", "sun", "moon"};
        String current = prefs.getString("theme", "sistem");
        for (int mi = 0; mi < modes.length; mi++) {
            final String key = modes[mi][0];
            boolean active = key.equals(current);
            LinearLayout seg = row();
            seg.setGravity(Gravity.CENTER);
            seg.setBackground(rippleBg(active ? pal.accent : Color.TRANSPARENT, 999));
            ImageView ic = iconView(modeIcons[mi],
                    active ? pal.onAccent : pal.muted, 17);
            seg.addView(ic, new LinearLayout.LayoutParams(dp(17), dp(17)));
            seg.addView(spacer(6, 1));
            TextView lab = text(modes[mi][1], 14,
                    active ? pal.onAccent : pal.muted, active);
            lab.setSingleLine(true);
            seg.addView(lab);
            seg.setContentDescription("Tema " + modes[mi][1]);
            pressable(seg, 0.94f);
            seg.setOnClickListener(v -> {
                haptic(v);
                prefs.edit().putString("theme", key).apply();
                recreate();
            });
            themeRow.addView(seg, new LinearLayout.LayoutParams(0, dp(44), 1f));
        }
        box.addView(themeRow);
        box.addView(hintText("Sistem mengikuti mode terang/gelap HP."));

        box.addView(sectionTitle("Grid"));
        LinearLayout gridRow = row();
        gridRow.setBackground(rounded(pal.surface, 18));
        gridRow.setGravity(Gravity.CENTER_VERTICAL);
        gridRow.setPadding(dp(16), dp(10), dp(12), dp(10));
        gridRow.addView(text("Kolom grid", 16, pal.text, false));
        View spring = new View(this);
        gridRow.addView(spring, new LinearLayout.LayoutParams(0, 1, 1f));
        gridRow.addView(stepButton("minus", columns > 2, v -> {
            if (columns > 2) { columns--; prefs.edit().putInt("columns", columns).apply(); refreshContent(); }
        }));
        TextView colVal = text(String.valueOf(columns), 17, pal.text, true);
        colVal.setGravity(Gravity.CENTER);
        colVal.setFontFeatureSettings("tnum");
        gridRow.addView(colVal, new LinearLayout.LayoutParams(dp(40),
                ViewGroup.LayoutParams.WRAP_CONTENT));
        gridRow.addView(stepButton("plus", columns < 5, v -> {
            if (columns < 5) { columns++; prefs.edit().putInt("columns", columns).apply(); refreshContent(); }
        }));
        box.addView(gridRow);
        box.addView(hintText("Bisa juga cubit (pinch) langsung di grid."));

        box.addView(sectionTitle("Hapus"));
        boolean permDefault = prefs.getBoolean(
                "delete_permanent_default", false);
        box.addView(menuRow("trash", "Hapus langsung permanen",
                permDefault ? "Aktif: tombol hapus langsung permanen "
                        + "(tetap ada konfirmasi)"
                        : "Nonaktif: tombol hapus menawarkan sampah "
                        + "atau permanen",
                v -> {
                    prefs.edit().putBoolean("delete_permanent_default",
                            !permDefault).apply();
                    refreshContent();
                }));
        addFeatureMenu(box);
        box.addView(sectionTitle("Penyimpanan media"));
        int photos = 0, videos = 0;
        long photoBytes = 0, videoBytes = 0;
        for (MediaItem it : all) {
            if (it.isVideo) { videos++; videoBytes += it.size; }
            else { photos++; photoBytes += it.size; }
        }
        LinearLayout stats = col();
        stats.setBackground(rounded(pal.surface, 18));
        stats.setPadding(dp(16), dp(14), dp(16), dp(14));
        stats.addView(statRow("image", "Foto", photos + " · " + fmtSize(photoBytes)));
        stats.addView(statRow("video", "Video", videos + " · " + fmtSize(videoBytes)));
        stats.addView(statRow("heart", "Favorit", String.valueOf(favourites.size())));
        box.addView(stats);

        box.addView(sectionTitle("Sampah"));
        LinearLayout trash = col();
        trash.setBackground(rounded(pal.surface, 18));
        trash.setPadding(dp(16), dp(14), dp(16), dp(14));
        trash.addView(text("Item yang dihapus masuk sampah dan otomatis hilang "
                + "permanen setelah 30 hari. Buka Sampah di menu Fitur di atas "
                + "untuk memulihkan atau menghapus permanen.", 14, pal.muted, false));
        box.addView(trash);

        box.addView(sectionTitle("Tentang"));
        LinearLayout about = col();
        about.setBackground(rounded(pal.surface, 18));
        about.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout aboutHead = row();
        ImageView aboutLogo = new ImageView(this);
        aboutLogo.setImageDrawable(Icons.logo(dp(34)));
        aboutHead.addView(aboutLogo, new LinearLayout.LayoutParams(dp(34), dp(34)));
        TextView aboutName = text("GaleriKu 1.6", 16, pal.text, true);
        aboutName.setPadding(dp(11), 0, 0, 0);
        aboutHead.addView(aboutName);
        about.addView(aboutHead);
        TextView desc = text("Galeri foto & video offline. Tanpa akun, "
                + "tanpa izin internet, semua tetap di HP-mu.", 14, pal.muted, false);
        desc.setPadding(0, dp(4), 0, 0);
        about.addView(desc);
        box.addView(about);

        scroll.addView(box);
        contentBox.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private TextView sectionTitle(String s) {
        TextView t = text(s, 14, pal.muted, true);
        t.setPadding(dp(4), dp(18), dp(4), dp(7));
        return t;
    }

    private TextView hintText(String s) {
        TextView t = text(s, 13, pal.muted, false);
        t.setPadding(dp(6), dp(7), dp(6), 0);
        return t;
    }

    /** Tombol stepper Material: lingkaran 40dp, ikon 20dp tepat di tengah. */
    private ImageView stepButton(String icon, boolean enabled,
                                 View.OnClickListener click) {
        ImageView iv = iconView(icon, enabled ? pal.text : pal.muted, 20);
        iv.setScaleType(ImageView.ScaleType.CENTER);
        iv.setBackground(rippleBg(pal.chipBg, 999));
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
        iv.setAlpha(enabled ? 1f : 0.35f);
        iv.setEnabled(enabled);
        iv.setContentDescription("minus".equals(icon)
                ? "Kurangi kolom" : "Tambah kolom");
        pressable(iv, 0.88f);
        if (enabled) iv.setOnClickListener(click);
        return iv;
    }

    private View statRow(String icon, String label, String value) {
        LinearLayout r = row();
        r.setPadding(0, dp(5), 0, dp(5));
        r.addView(iconView(icon, pal.accent, 20),
                new LinearLayout.LayoutParams(dp(20), dp(20)));
        TextView lab = text(label, 15, pal.text, false);
        lab.setPadding(dp(10), 0, 0, 0);
        r.addView(lab);
        View spring = new View(this);
        r.addView(spring, new LinearLayout.LayoutParams(0, 1, 1f));
        r.addView(text(value, 15, pal.muted, true));
        return r;
    }

    // ============================================================ viewer
    private void openViewer(List<MediaItem> list, int index) {
        if (index < 0 || list.isEmpty()) return;
        viewerList = new ArrayList<>(list);
        viewerIndex = index;
        controlsVisible = true;
        pageOffset = 0f;
        viewerClosing = false;
        viewerBox.animate().cancel();
        viewerBox.setVisibility(View.VISIBLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (motion()) {
            // terasa membesar dari ubin yang diketuk
            viewerBox.setAlpha(0f);
            viewerBox.setScaleX(0.9f);
            viewerBox.setScaleY(0.9f);
            viewerBox.setTranslationX(0f);
            viewerBox.animate().alpha(1f).scaleX(1f).scaleY(1f)
                    .setDuration(340).setInterpolator(EASE_OUT).start();
        }
        showViewerItem();
        scheduleControlsHide();
    }

    private void closeViewer() {
        main.removeCallbacks(controlsAutoHide);
        if (viewerClosing) return;
        if (pageAnim != null) { pageAnim.cancel(); pageAnim = null; }
        stopVideo();
        main.removeCallbacks(seekTicker);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        applyFilter();
        if (!motion() || viewerBox.getVisibility() != View.VISIBLE) {
            viewerBox.setVisibility(View.GONE);
            viewerBox.removeAllViews();
            return;
        }
        viewerClosing = true;
        viewerBox.animate().cancel();
        viewerBox.animate().alpha(0f).scaleX(0.94f).scaleY(0.94f)
                .setDuration(220).setInterpolator(EASE_DECEL)
                .withEndAction(() -> {
                    viewerClosing = false;
                    viewerBox.setVisibility(View.GONE);
                    viewerBox.removeAllViews();
                    viewerBox.setAlpha(1f);
                    viewerBox.setScaleX(1f);
                    viewerBox.setScaleY(1f);
                }).start();
    }

    private void stopVideo() {
        if (player != null) {
            try { player.release(); } catch (Exception ignored) { }
            player = null;
        }
        pipRequested = false;
        videoReady = false;
    }

    private int pageWidth() {
        int w = viewerBox.getWidth();
        return w > 0 ? w : getResources().getDisplayMetrics().widthPixels;
    }

    private void applyPageOffset() {
        // Hanya translationX float mentah: tanpa layout, tanpa pembulatan,
        // tanpa rebind selama drag -> tidak ada getaran.
        int w = pageWidth();
        if (prevPage != null) prevPage.setTranslationX(-w + pageOffset);
        if (curPage != null) curPage.setTranslationX(pageOffset);
        if (nextPage != null) nextPage.setTranslationX(w + pageOffset);
        if (chromeView != null && controlsVisible) {
            float f = Math.min(1f, Math.abs(pageOffset) / Math.max(1f, w));
            float alpha = 1f - 0.75f * f;
            if (Math.abs(chromeView.getAlpha() - alpha) > 0.01f) {
                chromeView.setAlpha(alpha);
            }
        }
    }

    private void setPageLayers(boolean hardware) {
        int type = hardware ? View.LAYER_TYPE_HARDWARE : View.LAYER_TYPE_NONE;
        if (prevPage != null) prevPage.setLayerType(type, null);
        if (curPage != null) curPage.setLayerType(type, null);
        if (nextPage != null) nextPage.setLayerType(type, null);
    }

    /** Tunda ganti bitmap sampai drag/settle selesai agar tidak kedip/getar. */
    private void deferBitmapSwap(Runnable r) {
        if (pageDragging || pageAnim != null) deferredBitmapSwaps.add(r);
        else r.run();
    }

    private void flushBitmapSwaps() {
        if (deferredBitmapSwaps.isEmpty()) return;
        List<Runnable> pending = new ArrayList<>(deferredBitmapSwaps);
        deferredBitmapSwaps.clear();
        for (Runnable r : pending) r.run();
    }

    /** Jari menggeser halaman: 1:1, rubber-band di ujung daftar. */
    private void onPageDrag(float dx) {
        if (!pageDragging) {
            // sekali saja di awal drag: kunci arah, matikan animasi lain,
            // naikkan halaman ke hardware layer.
            pageDragging = true;
            if (pageAnim != null) { pageAnim.cancel(); pageAnim = null; }
            if (chromeView != null) chromeView.animate().cancel();
            viewerBox.animate().cancel();
            setPageLayers(true);
        }
        int w = pageWidth();
        boolean noPrev = viewerIndex <= 0;
        boolean noNext = viewerIndex >= viewerList.size() - 1;
        if ((noPrev && dx > 0) || (noNext && dx < 0)) {
            float limit = w * 0.32f;
            pageOffset = Math.signum(dx) * limit
                    * (1f - (float) Math.exp(-Math.abs(dx) / limit));
        } else {
            pageOffset = Math.max(-w, Math.min(w, dx));
        }
        applyPageOffset();
    }

    /** Jari lepas: putuskan halaman tujuan dari jarak + kecepatan, lalu settle. */
    private void onPageEnd(float velocityX) {
        pageDragging = false;
        int w = pageWidth();
        int dir = 0;
        if (pageOffset < -w * 0.26f || (velocityX < -850f && pageOffset < -dp(18))) dir = 1;
        else if (pageOffset > w * 0.26f || (velocityX > 850f && pageOffset > dp(18))) dir = -1;
        if (dir != 0 && (viewerIndex + dir < 0
                || viewerIndex + dir >= viewerList.size())) dir = 0;
        settlePage(dir, velocityX);
    }

    private void settlePage(final int dir, float velocityX) {
        final int w = pageWidth();
        final float target = dir == 0 ? 0f : -dir * w;
        if (!motion() || Math.abs(target - pageOffset) < 1f) {
            pageOffset = target;
            applyPageOffset();
            finishPageSettle(dir);
            return;
        }
        if (pageAnim != null) pageAnim.cancel();
        final float from = pageOffset;
        float distance = Math.abs(target - from);
        long duration = (long) Math.max(170,
                Math.min(380, distance / Math.max(1.6f, Math.abs(velocityX) / 1000f)));
        pageAnim = ValueAnimator.ofFloat(from, target);
        pageAnim.setDuration(duration);
        pageAnim.setInterpolator(EASE_OUT);
        pageAnim.addUpdateListener(a -> {
            pageOffset = (Float) a.getAnimatedValue();
            applyPageOffset();
        });
        pageAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator a) {
                pageAnim = null;
                finishPageSettle(dir);
            }
        });
        pageAnim.start();
    }

    private void finishPageSettle(int dir) {
        pageDragging = false;
        setPageLayers(false);
        if (dir != 0) {
            viewerIndex += dir;
            pageOffset = 0f;
            deferredBitmapSwaps.clear();
            showViewerItem();
        } else {
            pageOffset = 0f;
            applyPageOffset();
            if (chromeView != null && controlsVisible) chromeView.setAlpha(1f);
            flushBitmapSwaps();
        }
    }

    private void viewerStep(int dir) {
        int next = viewerIndex + dir;
        if (next < 0 || next >= viewerList.size()) {
            toast(dir > 0 ? "Sudah paling akhir" : "Sudah paling awal");
            return;
        }
        settlePage(dir, dir * 1400f);
    }

    private void showViewerItem() {
        stopVideo();
        main.removeCallbacks(seekTicker);
        if (pageAnim != null) { pageAnim.cancel(); pageAnim = null; }
        pageOffset = 0f;
        viewerBox.removeAllViews();
        speed = 1f;
        final MediaItem item = viewerList.get(viewerIndex);

        pageStrip = new FrameLayout(this);
        viewerBox.addView(pageStrip, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        prevPage = viewerIndex > 0 ? buildNeighbourPage(viewerList.get(viewerIndex - 1)) : null;
        nextPage = viewerIndex < viewerList.size() - 1
                ? buildNeighbourPage(viewerList.get(viewerIndex + 1)) : null;
        curPage = new FrameLayout(this);
        curPage.setBackgroundColor(Color.BLACK);
        if (prevPage != null) pageStrip.addView(prevPage, pageParams());
        pageStrip.addView(curPage, pageParams());
        if (nextPage != null) pageStrip.addView(nextPage, pageParams());

        if (item.isVideo) buildVideoViewer(item, curPage);
        else buildPhotoViewer(item, curPage);

        chromeView = buildViewerChrome(item);
        viewerBox.addView(chromeView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (!controlsVisible) {
            chromeView.setAlpha(0f);
            chromeView.setVisibility(View.GONE);
        }
        applyPageOffset();
    }

    private FrameLayout.LayoutParams pageParams() {
        return new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private int viewerDecodePx() {
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        return Math.max(1080, Math.min(2048, Math.max(dm.widthPixels, dm.heightPixels)));
    }

    /** Halaman tetangga: poster/thumbnail langsung, foto penuh menyusul dari cache. */
    private FrameLayout buildNeighbourPage(final MediaItem item) {
        FrameLayout page = new FrameLayout(this);
        page.setBackgroundColor(Color.BLACK);
        page.setTag(item.key());
        final ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.FIT_CENTER);
        page.addView(img, pageParams());
        Bitmap cached = item.isVideo ? null : viewerCache.get(item.key());
        if (cached != null) {
            img.setImageBitmap(cached);
        } else {
            thumbs.load(item, img, 720);
            if (!item.isVideo) preloadPhoto(item, bmp -> {
                if (bmp != null && item.key().equals(page.getTag())
                        && page.getParent() != null) {
                    deferBitmapSwap(() -> {
                        if (item.key().equals(page.getTag())
                                && page.getParent() != null) img.setImageBitmap(bmp);
                    });
                }
            });
        }
        if (item.isVideo) {
            TextView badge = text(fmtDuration(item.duration), 14, Color.WHITE, true);
            setBtnIconFilled(badge, "play", Color.WHITE, 15);
            badge.setBackground(rounded(Color.argb(150, 0, 0, 0), 999));
            badge.setPadding(dp(12), dp(6), dp(12), dp(6));
            FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bp.gravity = Gravity.CENTER;
            page.addView(badge, bp);
        }
        return page;
    }

    private interface BitmapCallback { void onBitmap(Bitmap bmp); }

    /** Decode foto layar-penuh di latar, cache 6 terakhir. */
    private void preloadPhoto(final MediaItem item, final BitmapCallback cb) {
        Bitmap hit = viewerCache.get(item.key());
        if (hit != null) { if (cb != null) cb.onBitmap(hit); return; }
        viewerIo.execute(() -> {
            Bitmap bmp = decodeFull(item, viewerDecodePx());
            if (bmp != null) {
                synchronized (viewerCache) { viewerCache.put(item.key(), bmp); }
            }
            if (cb != null) main.post(() -> cb.onBitmap(bmp));
        });
    }

    private void buildPhotoViewer(final MediaItem item, FrameLayout parent) {
        final ZoomImageView img = new ZoomImageView(this);
        img.onSingleTap = () -> toggleControls();
        img.onPage = new ZoomImageView.PageListener() {
            @Override public void onDrag(float dx) { onPageDrag(dx); }
            @Override public void onEnd(float vx) { onPageEnd(vx); }
        };
        parent.addView(img, pageParams());
        Bitmap cached = viewerCache.get(item.key());
        if (cached != null) {
            img.setImageBitmap(cached);
            img.post(img::fitImage);
        } else {
            thumbs.load(item, img, 720);
            img.post(img::fitImage);
            preloadPhoto(item, bmp -> {
                if (bmp != null && viewerBox.getVisibility() == View.VISIBLE
                        && img.getParent() != null) {
                    deferBitmapSwap(() -> {
                        if (img.getParent() != null) img.setBitmapPreserve(bmp);
                    });
                }
            });
        }
    }

    private Bitmap decodeFull(MediaItem item, int maxPx) {
        try {
            InputStream in = getContentResolver().openInputStream(item.uri);
            if (in == null) return null;
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(in, null, bounds);
            in.close();
            int sample = 1;
            while (bounds.outWidth / (sample * 2) >= maxPx
                    || bounds.outHeight / (sample * 2) >= maxPx) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            in = getContentResolver().openInputStream(item.uri);
            Bitmap bmp = BitmapFactory.decodeStream(in, null, opts);
            if (in != null) in.close();
            return bmp;
        } catch (Exception e) {
            return null;
        }
    }

    private void buildVideoViewer(final MediaItem item, FrameLayout parent) {
        // TextureView (bukan SurfaceView) supaya halaman bisa digeser
        // mengikuti jari dengan transform GPU tanpa patah-patah.
        final TextureView texture = new TextureView(this);
        FrameLayout.LayoutParams vp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        vp.gravity = Gravity.CENTER;
        parent.addView(texture, vp);

        videoSpinner = new ProgressBar(this);
        videoSpinner.setIndeterminate(true);
        try {
            videoSpinner.getIndeterminateDrawable().setColorFilter(Color.WHITE,
                    android.graphics.PorterDuff.Mode.SRC_IN);
        } catch (Exception ignored) { }
        FrameLayout.LayoutParams spinLp = new FrameLayout.LayoutParams(dp(48), dp(48));
        spinLp.gravity = Gravity.CENTER;
        // poster di atas sampai frame pertama siap, tidak ada layar hitam kosong
        final ImageView poster = new ImageView(this);
        poster.setScaleType(ImageView.ScaleType.FIT_CENTER);
        parent.addView(poster, pageParams());
        thumbs.load(item, poster, 1080);
        parent.addView(videoSpinner, spinLp);

        player = new MediaPlayer();
        final MediaPlayer mp = player;
        try {
            mp.setDataSource(this, item.uri);
        } catch (Exception e) {
            if (videoSpinner != null) videoSpinner.setVisibility(View.GONE);
            toast("Video tidak bisa dibuka");
        }
        mp.setOnPreparedListener(m -> {
            if (player != m) return;
            videoReady = true;
            fitTexture(texture, m.getVideoWidth(), m.getVideoHeight());
            try { m.setPlaybackParams(m.getPlaybackParams().setSpeed(speed)); }
            catch (Exception ignored) { }
            m.start();
            if (videoSpinner != null) videoSpinner.setVisibility(View.GONE);
            scheduleControlsHide();
            main.removeCallbacks(seekTicker);
            main.post(seekTicker);
            poster.animate().alpha(0f).setDuration(220)
                    .withEndAction(() -> poster.setVisibility(View.GONE)).start();
        });
        mp.setOnCompletionListener(m -> {
            setPlayState(playBtn, false);
        });
        mp.setOnInfoListener((m, what, extra) -> {
            if (videoSpinner != null) {
                if (what == MediaPlayer.MEDIA_INFO_BUFFERING_START) {
                    videoSpinner.setVisibility(View.VISIBLE);
                } else if (what == MediaPlayer.MEDIA_INFO_BUFFERING_END
                        || what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                    videoSpinner.setVisibility(View.GONE);
                }
            }
            return true;
        });
        mp.setOnErrorListener((m, what, extra) -> {
            if (videoSpinner != null) videoSpinner.setVisibility(View.GONE);
            new AnimBuilder()
                    .setTitle("Video tidak bisa diputar")
                    .setMessage("Format video ini mungkin tidak didukung HP. "
                            + "Coba lagi atau buka dengan aplikasi lain.")
                    .setPositiveButton("Coba lagi", (d, w) -> showViewerItem())
                    .setNegativeButton("Tutup", (d, w) -> closeViewer())
                    .show();
            return true;
        });
        texture.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
                if (player == mp) {
                    mp.setSurface(new Surface(st));
                    if (!videoReady) {
                        try { mp.prepareAsync(); } catch (Exception ignored) { }
                    }
                }
            }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) { }
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
                if (player == mp) mp.setSurface(null);
                return true;
            }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture st) { }
        });

        // lapisan sentuh: tap = kontrol, double-tap kiri/kanan = ∓10 detik,
        // geser horizontal = halaman mengikuti jari (sama seperti foto)
        View touch = new View(this);
        final boolean[] paging = {false};
        final float[] down = new float[2];
        final VelocityTracker[] tracker = new VelocityTracker[1];
        final int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        final GestureDetector gd = new GestureDetector(this,
                new GestureDetector.SimpleOnGestureListener() {
                    @Override public boolean onSingleTapConfirmed(MotionEvent e) {
                        if (!paging[0]) toggleControls();
                        return true;
                    }
                    @Override public boolean onDoubleTap(MotionEvent e) {
                        if (paging[0] || !videoReady || player == null) return true;
                        boolean right = e.getX() > touch.getWidth() / 2f;
                        int target = player.getCurrentPosition() + (right ? 10000 : -10000);
                        target = Math.max(0, Math.min(target, player.getDuration()));
                        player.seekTo(target);
                        flashSeekHint(right ? "+10 detik" : "-10 detik");
                        return true;
                    }
                });
        touch.setOnTouchListener((v, e) -> {
            gd.onTouchEvent(e);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    // koordinat mentah layar: lapisan ini ikut bergeser
                    // bersama halaman, getX() relatif menyebabkan getaran
                    down[0] = e.getRawX(); down[1] = e.getRawY();
                    paging[0] = false;
                    if (tracker[0] != null) tracker[0].recycle();
                    tracker[0] = VelocityTracker.obtain();
                    tracker[0].addMovement(e);
                    break;
                case MotionEvent.ACTION_MOVE: {
                    if (tracker[0] != null) tracker[0].addMovement(e);
                    float dx = e.getRawX() - down[0], dy = e.getRawY() - down[1];
                    if (!paging[0] && Math.abs(dx) > slop
                            && Math.abs(dx) > Math.abs(dy) * 1.35f) {
                        paging[0] = true;
                    }
                    if (paging[0]) onPageDrag(dx - Math.signum(dx) * slop);
                    break;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (paging[0]) {
                        float vx = 0f;
                        if (tracker[0] != null
                                && e.getActionMasked() == MotionEvent.ACTION_UP) {
                            tracker[0].addMovement(e);
                            tracker[0].computeCurrentVelocity(1000);
                            vx = tracker[0].getXVelocity();
                        }
                        onPageEnd(vx);
                    }
                    paging[0] = false;
                    if (tracker[0] != null) { tracker[0].recycle(); tracker[0] = null; }
                    break;
            }
            return true;
        });
        parent.addView(touch, pageParams());

        seekHint = text("", 17, Color.WHITE, true);
        seekHint.setGravity(Gravity.CENTER);
        seekHint.setBackground(rounded(Color.argb(140, 0, 0, 0), 999));
        seekHint.setPadding(dp(20), dp(10), dp(20), dp(10));
        seekHint.setVisibility(View.GONE);
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hp.gravity = Gravity.CENTER;
        parent.addView(seekHint, hp);
    }

    /** Ukuran TextureView pas rasio video di dalam layar (tidak melar). */
    private void fitTexture(final TextureView texture, final int vw, final int vh) {
        if (vw <= 0 || vh <= 0) return;
        texture.post(() -> {
            View parent = (View) texture.getParent();
            if (parent == null || parent.getWidth() == 0) return;
            float scale = Math.min((float) parent.getWidth() / vw,
                    (float) parent.getHeight() / vh);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    Math.round(vw * scale), Math.round(vh * scale));
            lp.gravity = Gravity.CENTER;
            texture.setLayoutParams(lp);
        });
    }

    private void flashSeekHint(String s) {
        if (seekHint == null) return;
        seekHint.setText(s);
        seekHint.setVisibility(View.VISIBLE);
        seekHint.animate().cancel();
        if (motion()) {
            seekHint.setAlpha(0f);
            seekHint.setScaleX(0.72f);
            seekHint.setScaleY(0.72f);
            seekHint.setTranslationX(s.startsWith("+") ? dp(16) : -dp(16));
            seekHint.animate().alpha(1f).scaleX(1f).scaleY(1f).translationX(0f)
                    .setDuration(260).setInterpolator(EASE_POP)
                    .withEndAction(() -> seekHint.animate().alpha(0f)
                            .setStartDelay(420).setDuration(280)
                            .setInterpolator(EASE_DECEL)
                            .withEndAction(() -> seekHint.setVisibility(View.GONE))
                            .start())
                    .start();
        } else {
            seekHint.setAlpha(1f);
            seekHint.animate().alpha(0f).setStartDelay(450).setDuration(300)
                    .withEndAction(() -> seekHint.setVisibility(View.GONE)).start();
        }
    }

    private void toggleControls() {
        controlsVisible = !controlsVisible;
        if (controlsVisible) scheduleControlsHide();
        else main.removeCallbacks(controlsAutoHide);
        View chrome = viewerBox.findViewWithTag("chrome");
        if (chrome != null) {
            if (animationsOff()) chrome.setVisibility(controlsVisible ? View.VISIBLE : View.GONE);
            else {
                chrome.setVisibility(View.VISIBLE);
                View top = chrome.findViewWithTag("chromeTop");
                View bottom = chrome.findViewWithTag("chromeBottom");
                chrome.animate().cancel();
                chrome.animate().alpha(controlsVisible ? 1f : 0f)
                        .setDuration(240).setInterpolator(EASE_OUT)
                        .withEndAction(() -> {
                            if (!controlsVisible) chrome.setVisibility(View.GONE);
                        }).start();
                if (top != null) top.animate()
                        .translationY(controlsVisible ? 0f : -dp(26))
                        .setDuration(260).setInterpolator(EASE_OUT).start();
                if (bottom != null) bottom.animate()
                        .translationY(controlsVisible ? 0f : dp(26))
                        .setDuration(260).setInterpolator(EASE_OUT).start();
            }
        }
    }

    /** Scrim gradasi hitam -> transparan (atas) / sebaliknya (bawah). */
    private GradientDrawable scrim(boolean top) {
        GradientDrawable g = new GradientDrawable(
                top ? GradientDrawable.Orientation.TOP_BOTTOM
                        : GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{Color.argb(190, 0, 0, 0), Color.argb(90, 0, 0, 0),
                        Color.TRANSPARENT});
        return g;
    }

    /** Sel aksi viewer: ikon di atas label, seperti Google Photos. */
    private LinearLayout viewerAction(String icon, String label,
                                      View.OnClickListener click) {
        LinearLayout cell = col();
        cell.setGravity(Gravity.CENTER);
        cell.setPadding(dp(4), dp(8), dp(4), dp(6));
        cell.setMinimumHeight(dp(56));
        cell.setContentDescription(label);
        ImageView iv = iconView(icon, Color.WHITE, 24);
        iv.setTag("actionIcon");
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(24), dp(24));
        ip.gravity = Gravity.CENTER_HORIZONTAL;
        cell.addView(iv, ip);
        TextView t = text(label, 12, Color.WHITE, false);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setPadding(0, dp(3), 0, 0);
        cell.addView(t);
        cell.setBackground(new RippleDrawable(
                ColorStateList.valueOf(Color.argb(70, 255, 255, 255)),
                null, rounded(Color.WHITE, 16)));
        pressable(cell, 0.92f);
        if (click != null) cell.setOnClickListener(click);
        return cell;
    }

    /** Menu overflow viewer: semua aksi sekunder di satu tempat. */
    private void viewerOverflow(final MediaItem item) {
        final java.util.List<String> labels = new java.util.ArrayList<>();
        final java.util.List<Runnable> acts = new java.util.ArrayList<>();
        labels.add("Detail"); acts.add(() -> showDetails(item));
        if (!item.isVideo && !item.inVault) {
            labels.add("Edit foto"); acts.add(() -> openEditor(item));
        }
        if (!item.inVault) {
            labels.add("Masukkan ke Brankas");
            acts.add(() -> vaultDialog(Collections.singletonList(item)));
        }
        labels.add("Slideshow"); acts.add(() -> startSlideshowFrom(item));
        if (!item.inVault) {
            labels.add("Hapus permanen");
            acts.add(() -> { closeViewer();
                    confirmPermanentDelete(
                            Collections.singletonList(item)); });
        }
        if (item.isVideo) {
            labels.add("Kecepatan putar (" + speedLabel() + ")");
            acts.add(() -> { cycleSpeed(); toast("Kecepatan " + speedLabel()); });
            labels.add("Layar penuh"); acts.add(() -> toggleFullscreen());
            if (Build.VERSION.SDK_INT >= 26) {
                labels.add("Picture-in-Picture"); acts.add(() -> enterPip());
            }
        }
        new AnimBuilder()
                .setTitle(dateLabel(item.dateAdded))
                .setItems(labels.toArray(new String[0]),
                        (d, w) -> acts.get(w).run())
                .show();
    }

    private String speedLabel() {
        return (speed == (int) speed ? String.valueOf((int) speed)
                : String.valueOf(speed).replace('.', ',')) + "×";
    }

    private View buildViewerChrome(final MediaItem item) {
        LinearLayout chrome = col();
        chrome.setTag("chrome");
        // atas: kembali + tanggal/album + overflow, di atas scrim gradasi
        LinearLayout top = row();
        top.setTag("chromeTop");
        top.setBackground(scrim(true));
        top.setPadding(dp(6), dp(14), dp(6), dp(30));
        top.addView(iconButton("back", Color.WHITE, v -> closeViewer()));
        LinearLayout titles = col();
        viewerTitle = text(dateLabel(item.dateAdded), 16, Color.WHITE, true);
        viewerTitle.setSingleLine(true);
        viewerTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titles.addView(viewerTitle);
        titles.addView(text(item.bucket.isEmpty() ? "Galeri" : item.bucket,
                13, Color.argb(215, 255, 255, 255), false));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tp.leftMargin = dp(4);
        top.addView(titles, tp);
        top.addView(iconButton("more_vert", Color.WHITE,
                v -> viewerOverflow(item)));
        chrome.addView(top);

        View spring = new View(this);
        chrome.addView(spring, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // bawah: scrim gradasi, seek (video) + satu baris aksi
        LinearLayout bottom = col();
        bottom.setTag("chromeBottom");
        bottom.setBackground(scrim(false));
        bottom.setPadding(dp(14), dp(30), dp(14), dp(14));

        if (item.isVideo) {
            // transport ringkas di tengah: -10, putar/jeda, +10
            LinearLayout controls = row();
            controls.setGravity(Gravity.CENTER);
            controls.addView(viewerBtn("rewind10", v -> seekBy(-10000)));
            playBtn = viewerBtn("pause", v -> togglePlay());
            playBtn.setBackground(rounded(Color.argb(90, 0, 0, 0), 999));
            LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(dp(64), dp(64));
            pp.leftMargin = dp(18); pp.rightMargin = dp(18);
            controls.addView(playBtn, pp);
            controls.addView(viewerBtn("forward10", v -> seekBy(10000)));
            bottom.addView(controls);

            LinearLayout seekRow = row();
            seekRow.setGravity(Gravity.CENTER_VERTICAL);
            timeLabel = text("0:00", 12.5f, Color.WHITE, false);
            seekRow.addView(timeLabel);
            seekBar = new SeekBar(this);
            seekBar.setMax((int) Math.max(1, item.duration));
            seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                    if (fromUser && videoReady) {
                        timeLabel.setText(fmtDuration(p));
                    }
                }
                @Override public void onStartTrackingTouch(SeekBar sb) { seekDragging = true; main.removeCallbacks(controlsAutoHide); }
                @Override public void onStopTrackingTouch(SeekBar sb) {
                    seekDragging = false;
                    if (videoReady) player.seekTo(sb.getProgress());
                    flashSeekHint(fmtDuration(sb.getProgress()));
                    scheduleControlsHide();
                }
            });
            LinearLayout.LayoutParams sbp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            sbp.leftMargin = dp(8); sbp.rightMargin = dp(8);
            seekRow.addView(seekBar, sbp);
            seekRow.addView(text(fmtDuration(item.duration), 12.5f,
                    Color.argb(215, 255, 255, 255), false));
            bottom.addView(seekRow);
            videoControls = bottom;
        }

        // satu baris aksi: Favorit, Bagikan, Hapus, Lainnya
        LinearLayout actions = row();
        actions.setGravity(Gravity.CENTER);
        final LinearLayout favCell = viewerAction("heart", "Favorit", null);
        final ImageView favIcon = (ImageView) favCell.findViewWithTag("actionIcon");
        final Runnable paintFav = () -> {
            boolean fav = favourites.contains(item.key());
            favIcon.setImageDrawable(fav
                    ? Icons.filled("heart", Color.parseColor("#F43F5E"), dp(24))
                    : Icons.get("heart", Color.WHITE, dp(24)));
        };
        paintFav.run();
        favCell.setOnClickListener(v -> {
            boolean nowFav = !favourites.remove(item.key());
            if (nowFav) favourites.add(item.key());
            saveFavourites();
            haptic(v);
            paintFav.run();
            pop(favCell, 0.82f);
            if (nowFav && motion()) {
                ImageView burst = iconViewFilled("heart",
                        Color.parseColor("#F43F5E"), 88);
                FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                bp.gravity = Gravity.CENTER;
                viewerBox.addView(burst, bp);
                burst.setAlpha(0f);
                burst.setScaleX(0.35f);
                burst.setScaleY(0.35f);
                burst.animate().alpha(1f).scaleX(1.15f).scaleY(1.15f)
                        .setDuration(300).setInterpolator(EASE_POP)
                        .withEndAction(() -> burst.animate().alpha(0f)
                                .scaleX(1.35f).scaleY(1.35f).translationY(-dp(36))
                                .setDuration(340).setInterpolator(EASE_DECEL)
                                .withEndAction(() -> viewerBox.removeView(burst))
                                .start())
                        .start();
            }
        });
        actions.addView(favCell, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        actions.addView(viewerAction("share", "Bagikan", v -> {
            if (item.inVault) shareVaultItem(item);
            else shareItems(Collections.singletonList(item));
        }), new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (item.inVault) {
            actions.addView(viewerAction("restore", "Pulihkan", v -> {
                closeViewer();
                restoreVaultItems(Collections.singletonList(item));
            }), new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            actions.addView(viewerAction("trash", "Hapus", v -> {
                closeViewer();
                confirmDeleteVault(Collections.singletonList(item));
            }), new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        } else {
            actions.addView(viewerAction("trash", "Hapus", v -> {
                closeViewer();
                deleteItems(Collections.singletonList(item));
            }), new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        actions.addView(viewerAction("more_vert", "Lainnya",
                v -> viewerOverflow(item)),
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bottom.addView(actions);
        chrome.addView(bottom);
        animateIn(top, 40, -18f, 1f);
        animateIn(bottom, 40, 18f, 1f);
        return chrome;
    }

    private TextView viewerBtn(String label, View.OnClickListener click) {
        TextView t = text("", 13.5f, Color.WHITE, true);
        t.setSingleLine(true);
        String[] iconOnly = {"prev", "next", "pause", "play"};
        boolean handled = false;
        for (String n : iconOnly) {
            if (n.equals(label)) {
                t.setCompoundDrawablesWithIntrinsicBounds(
                        Icons.filled(n, Color.WHITE, dp(26)), null, null, null);
                t.setCompoundDrawablePadding(0);
                handled = true;
            }
        }
        if ("rewind10".equals(label) || "forward10".equals(label)) {
            setBtnIcon(t, label.startsWith("rewind") ? "rewind" : "forward",
                    Color.WHITE, 22);
            t.setText("10");
            handled = true;
        }
        if (!handled) t.setText(applyGlyphIcon(t, label, Color.WHITE, 20));
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(48));
        t.setMinWidth(dp(48));
        t.setPadding(dp(10), dp(8), dp(10), dp(8));
        t.setBackground(new RippleDrawable(
                ColorStateList.valueOf(Color.argb(70, 255, 255, 255)),
                null, rounded(Color.WHITE, 999)));
        pressable(t, 0.9f);
        if (click != null) t.setOnClickListener(click);
        return t;
    }

    private void togglePlay() {
        scheduleControlsHide();
        if (player == null || !videoReady) return;
        if (player.isPlaying()) player.pause();
        else {
            if (player.getCurrentPosition() >= player.getDuration() - 300) {
                player.seekTo(0);
            }
            player.start();
        }
        if (playBtn != null) setPlayState(playBtn, player.isPlaying());
    }

    private void seekBy(int deltaMs) {
        if (player == null || !videoReady) return;
        int target = Math.max(0, Math.min(
                player.getCurrentPosition() + deltaMs, player.getDuration()));
        player.seekTo(target);
        flashSeekHint(deltaMs > 0 ? "+10 detik" : "-10 detik");
    }

    private void cycleSpeed() {
        float[] speeds = {0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f};
        int idx = 3;
        for (int i = 0; i < speeds.length; i++) if (speeds[i] == speed) idx = i;
        speed = speeds[(idx + 1) % speeds.length];
        if (speedBtn != null) {
            speedBtn.setText((speed == (int) speed ? String.valueOf((int) speed)
                    : String.valueOf(speed).replace('.', ',')) + "×");
        }
        if (player != null && videoReady) {
            try {
                player.setPlaybackParams(player.getPlaybackParams().setSpeed(speed));
            } catch (Exception e) {
                toast("Kecepatan tidak didukung video ini");
            }
        }
    }

    private void toggleFullscreen() {
        int current = getResources().getConfiguration().orientation;
        if (current == Configuration.ORIENTATION_LANDSCAPE) {
            setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        } else {
            setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        }
    }

    private void enterPip() {
        if (Build.VERSION.SDK_INT < 26 || player == null) return;
        try {
            MediaItem item = viewerList.get(viewerIndex);
            int w = item.width > 0 ? item.width : 16;
            int h = item.height > 0 ? item.height : 9;
            float ratio = Math.max(0.42f, Math.min(2.39f, (float) w / h));
            PictureInPictureParams params = new PictureInPictureParams.Builder()
                    .setAspectRatio(new Rational((int) (ratio * 100), 100)).build();
            pipRequested = true;
            enterPictureInPictureMode(params);
        } catch (Exception ignored) { }
    }

    private void showDetails(MediaItem item) {
        String date = new SimpleDateFormat("EEEE, d MMMM yyyy HH:mm", new Locale("id", "ID"))
                .format(new Date(item.dateAdded * 1000L));
        StringBuilder sb = new StringBuilder();
        sb.append("Nama: ").append(item.name).append('\n');
        sb.append("Jenis: ").append(item.isVideo ? "Video" : "Foto");
        if (!item.mime.isEmpty()) sb.append(" (").append(item.mime).append(')');
        sb.append('\n');
        sb.append("Tanggal: ").append(date).append('\n');
        sb.append("Ukuran: ").append(fmtSize(item.size)).append('\n');
        if (item.width > 0 && item.height > 0) {
            sb.append("Resolusi: ").append(item.width).append(" × ").append(item.height)
                    .append('\n');
        }
        if (item.isVideo) sb.append("Durasi: ").append(fmtDuration(item.duration)).append('\n');
        sb.append("Album: ").append(item.bucket).append('\n');
        if (!item.path.isEmpty()) sb.append("Lokasi: ").append(item.path);
        new AnimBuilder()
                .setTitle("Detail")
                .setMessage(sb.toString())
                .setPositiveButton("Tutup", null)
                .show();
    }

    // ============================================================ v1.1: menu & sub-layar
    private String subScreenTitle() {
        if ("brankas".equals(subScreen)) return "Brankas";
        if ("sembunyi".equals(subScreen)) return "Folder tersembunyi";
        if ("duplikat".equals(subScreen)) return "Duplikat";
        if ("besar".equals(subScreen)) return "File besar";
        if ("sampah".equals(subScreen)) return "Sampah";
        if ("kenangan".equals(subScreen)) return "Kenangan";
        return "Galeri";
    }

    private void openSubScreen(String name) {
        subScreen = name;
        if ("sampah".equals(name)) trashItems = new ArrayList<>();
        savedScrollY = 0;
        listSelection.clear();
        tab = "Lainnya";
        refreshContent();
    }

    private void leaveSubScreen() {
        if ("brankas".equals(subScreen)) vaultUnlocked = false;
        subScreen = null;
        listSelection.clear();
        refreshContent();
    }

    private void showSubScreen() {
        if ("brankas".equals(subScreen)) showVault();
        else if ("sembunyi".equals(subScreen)) showHidden();
        else if ("duplikat".equals(subScreen)) showDuplicates();
        else if ("besar".equals(subScreen)) showLarge();
        else if ("sampah".equals(subScreen)) showTrash();
        else if ("kenangan".equals(subScreen)) showMemories();
        else { subScreen = null; showGrid(); }
    }

    private View menuRow(String icon, String title, String subtitle,
                         View.OnClickListener click) {
        LinearLayout r = row();
        r.setBackground(rippleBg(pal.surface, 18));
        pressable(r, 0.98f);
        r.setPadding(dp(14), dp(11), dp(12), dp(11));
        FrameLayout icBox = new FrameLayout(this);
        icBox.setBackground(rounded(pal.chipBg, 14));
        ImageView ic = iconView(icon, pal.accent, 23);
        FrameLayout.LayoutParams icp = new FrameLayout.LayoutParams(dp(23), dp(23));
        icp.gravity = Gravity.CENTER;
        icBox.addView(ic, icp);
        r.addView(icBox, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout texts = col();
        texts.setPadding(dp(12), 0, dp(8), 0);
        texts.addView(text(title, 15.5f, pal.text, true));
        TextView sub = text(subtitle, 13, pal.muted, false);
        sub.setPadding(0, dp(2), 0, 0);
        texts.addView(sub);
        r.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(iconView("chevron", pal.muted, 22),
                new LinearLayout.LayoutParams(dp(22), dp(22)));
        r.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        r.setLayoutParams(lp);
        return r;
    }

    private void addFeatureMenu(LinearLayout box) {
        box.addView(sectionTitle("Fitur"));
        box.addView(menuRow("lock", "Brankas",
                "Foto & video privat, dibuka sidik jari / PIN",
                v -> ensureVaultAuth(() -> openSubScreen("brankas"))));
        box.addView(menuRow("eye_off", "Folder tersembunyi",
                hiddenBuckets.isEmpty() ? "Sembunyikan folder dari galeri"
                        : hiddenBuckets.size() + " folder disembunyikan",
                v -> openSubScreen("sembunyi")));
        box.addView(menuRow("duplicate", "Duplikat",
                "Cari file kembar, hemat penyimpanan",
                v -> openSubScreen("duplikat")));
        box.addView(menuRow("storage", "File besar",
                "Video & foto paling besar di HP",
                v -> openSubScreen("besar")));
        box.addView(menuRow("trash", "Sampah",
                "Pulihkan atau hapus permanen (30 hari)",
                v -> openSubScreen("sampah")));
        box.addView(menuRow("sparkles", "Kenangan",
                "Hari ini di tahun lalu & acak untukmu",
                v -> openSubScreen("kenangan")));
        box.addView(menuRow("slideshow", "Slideshow",
                "Putar foto bergantian layar penuh",
                v -> startSlideshow(visiblePhotos(), 0)));
    }

    private List<MediaItem> visiblePhotos() {
        List<MediaItem> out = new ArrayList<>();
        for (MediaItem it : all) {
            if (!it.isVideo && !hiddenBuckets.contains(it.bucket)) out.add(it);
        }
        return out;
    }

    private void saveHidden() {
        prefs.edit().putStringSet("hiddenBuckets", hiddenBuckets).apply();
    }

    /** Baris media dengan centang pilihan, dipakai duplikat/besar/sampah. */
    private View mediaListRow(final MediaItem item, String meta,
                              final Runnable onToggle) {
        LinearLayout r = row();
        r.setBackground(rippleBg(pal.surface, 16));
        pressable(r, 0.98f);
        r.setPadding(dp(10), dp(10), dp(14), dp(10));
        FrameLayout thumbBox = new FrameLayout(this);
        thumbBox.setBackground(rounded(pal.surface2, 12));
        thumbBox.setClipToOutline(true);
        ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumbBox.addView(img, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        thumbs.load(item, img, 240);
        if (item.isVideo) {
            ImageView b = iconViewFilled("play", Color.WHITE, 14);
            b.setBackground(rounded(Color.argb(150, 0, 0, 0), 999));
            b.setPadding(dp(5), dp(3), dp(5), dp(3));
            FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bp.gravity = Gravity.BOTTOM | Gravity.START;
            bp.leftMargin = dp(5); bp.bottomMargin = dp(5);
            thumbBox.addView(b, bp);
        }
        r.addView(thumbBox, new LinearLayout.LayoutParams(dp(52), dp(52)));
        LinearLayout texts = col();
        texts.setPadding(dp(12), 0, dp(8), 0);
        TextView name = text(item.name, 14.5f, pal.text, true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(name);
        TextView m = text(meta, 13, pal.muted, false);
        m.setPadding(0, dp(3), 0, 0);
        texts.addView(m);
        r.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        boolean checked = listSelection.contains(item.key());
        ImageView check = checked
                ? iconView("check", pal.onAccent, 17)
                : new ImageView(this);
        check.setPadding(dp(6), dp(6), dp(6), dp(6));
        check.setBackground(checked ? rounded(pal.accent, 999)
                : roundedStroke(pal.surface, pal.border, 999));
        r.addView(check, new LinearLayout.LayoutParams(dp(28), dp(28)));
        if (checked && item.key().equals(lastToggledKey)) animateIn(check, 0, 0f, 0.35f);
        r.setContentDescription(item.name + ", " + meta
                + (checked ? ", terpilih" : ", belum terpilih"));
        r.setOnClickListener(v -> {
            haptic(v);
            lastToggledKey = item.key();
            if (!listSelection.remove(item.key())) listSelection.add(item.key());
            if (onToggle != null) onToggle.run();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        r.setLayoutParams(lp);
        return r;
    }

    private View primaryButton(String label, View.OnClickListener click) {
        String[] parsed = parseGlyph(label);
        LinearLayout b = iconLabelBtn(parsed[0], parsed[1], pal.accent, pal.onAccent,
                52, 15f, click);
        return b;
    }

    private View ghostButton(String label, int color, View.OnClickListener click) {
        String[] parsed = parseGlyph(label);
        LinearLayout b = iconLabelBtn(parsed[0], parsed[1], pal.surface, color,
                48, 14.5f, click);
        b.setBackground(rippleStrokeBg(pal.surface, pal.border, 999));
        return b;
    }

    private String[] parseGlyph(String label) {
        String[][] map = {
            {"🔒", "lock"}, {"🗑", "trash"}, {"🙈", "eye_off"}, {"👁", "eye"},
            {"⧉", "duplicate"}, {"🗄", "storage"}, {"✨", "sparkles"},
            {"🔀", "shuffle"}, {"⛶", "fullscreen"}, {"▣", "pip"},
            {"⤴", "share"}, {"↩", "restore"}, {"✎", "edit"},
            {"⟳", "rotate"}, {"↔", "flip_h"}, {"↕", "flip_v"},
            {"⇅", "sort"}, {"▶", "play"}, {"♥", "heart"}, {"♡", "heart"},
        };
        for (String[] m : map) {
            if (label.startsWith(m[0])) {
                return new String[]{m[1], label.substring(m[0].length()).trim()};
            }
        }
        return new String[]{null, label};
    }

    private LinearLayout scrollBox() {
        if (currentScroll != null && subScreen != null
                && subScreen.equals(savedScrollScreen)) {
            savedScrollY = currentScroll.getScrollY();
        }
        ScrollView scroll = new ScrollView(this);
        currentScroll = scroll;
        savedScrollScreen = subScreen;
        if (savedScrollY > 0) {
            final int y = savedScrollY;
            scroll.post(() -> scroll.scrollTo(0, y));
        }
        LinearLayout box = col();
        box.setPadding(dp(16), dp(6), dp(16), dp(24));
        scroll.addView(box);
        contentBox.removeAllViews();
        contentBox.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return box;
    }

    // ============================================================ v1.1: autentikasi brankas
    private boolean biometricAvailable() {
        try {
            BiometricManager bm = getSystemService(BiometricManager.class);
            if (bm == null) return false;
            int result;
            if (Build.VERSION.SDK_INT >= 30) {
                result = bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK);
            } else {
                result = bm.canAuthenticate();
            }
            return result == BiometricManager.BIOMETRIC_SUCCESS;
        } catch (Exception e) { return false; }
    }

    private boolean hasPin() { return prefs.contains("vaultPinHash"); }

    private String pinHash(String salt, String pin) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest((salt + ":" + pin).getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) sb.append(String.format(Locale.US, "%02x", b));
            return sb.toString();
        } catch (Exception e) { return ""; }
    }

    private void ensureVaultAuth(final Runnable onOk) {
        if (vaultUnlocked) { onOk.run(); return; }
        if (!hasPin() && !biometricAvailable()) {
            setPinDialog(() -> { vaultUnlocked = true; onOk.run(); });
            return;
        }
        if (biometricAvailable()) {
            try {
                BiometricPrompt prompt = new BiometricPrompt.Builder(this)
                        .setTitle("Buka Brankas")
                        .setSubtitle("Verifikasi sidik jari / wajah")
                        .setNegativeButton(hasPin() ? "Pakai PIN" : "Batal",
                                getMainExecutor(), (d, w) -> {
                                    if (hasPin()) pinDialog(onOk);
                                })
                        .build();
                prompt.authenticate(new CancellationSignal(), getMainExecutor(),
                        new BiometricPrompt.AuthenticationCallback() {
                            @Override public void onAuthenticationSucceeded(
                                    BiometricPrompt.AuthenticationResult result) {
                                vaultUnlocked = true;
                                onOk.run();
                            }
                            @Override public void onAuthenticationError(int code, CharSequence msg) {
                                if (hasPin() && code != 13 /* tombol negatif */
                                        && code != 10 /* dibatalkan pengguna */) {
                                    pinDialog(onOk);
                                }
                            }
                        });
                return;
            } catch (Exception ignored) { }
        }
        if (hasPin()) pinDialog(onOk);
        else setPinDialog(() -> { vaultUnlocked = true; onOk.run(); });
    }

    private EditText pinField(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(InputType.TYPE_CLASS_NUMBER
                | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        e.setTextSize(20);
        e.setGravity(Gravity.CENTER);
        e.setSingleLine(true);
        return e;
    }

    private void pinDialog(final Runnable onOk) {
        LinearLayout box = col();
        box.setPadding(dp(24), dp(12), dp(24), dp(4));
        final EditText field = pinField("PIN brankas");
        box.addView(field);
        new AnimBuilder()
                .setTitle("Masukkan PIN")
                .setView(box)
                .setPositiveButton("Buka", (d, w) -> {
                    String pin = field.getText().toString();
                    String salt = prefs.getString("vaultPinSalt", "");
                    if (pinHash(salt, pin).equals(prefs.getString("vaultPinHash", ""))) {
                        vaultUnlocked = true;
                        onOk.run();
                    } else {
                        toast("PIN salah");
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void setPinDialog(final Runnable onDone) {
        LinearLayout box = col();
        box.setPadding(dp(24), dp(12), dp(24), dp(4));
        box.addView(text("Buat PIN 4–6 angka sebagai cadangan bila sidik jari "
                + "tidak tersedia. Ingat baik-baik, PIN tidak bisa dipulihkan.",
                14, pal.muted, false));
        final EditText first = pinField("PIN baru");
        first.setPadding(0, dp(14), 0, dp(6));
        box.addView(first);
        final EditText second = pinField("Ulangi PIN");
        box.addView(second);
        new AnimBuilder()
                .setTitle("Buat PIN Brankas")
                .setView(box)
                .setPositiveButton("Simpan", (d, w) -> {
                    String a = first.getText().toString();
                    String b = second.getText().toString();
                    if (a.length() < 4 || a.length() > 6 || !a.matches("\\d+")) {
                        toast("PIN harus 4–6 angka");
                        return;
                    }
                    if (!a.equals(b)) { toast("PIN tidak sama"); return; }
                    byte[] saltBytes = new byte[16];
                    new SecureRandom().nextBytes(saltBytes);
                    StringBuilder salt = new StringBuilder();
                    for (byte x : saltBytes) salt.append(String.format(Locale.US, "%02x", x));
                    prefs.edit()
                            .putString("vaultPinSalt", salt.toString())
                            .putString("vaultPinHash", pinHash(salt.toString(), a))
                            .apply();
                    toast("PIN tersimpan");
                    if (onDone != null) onDone.run();
                })
                .setNegativeButton("Nanti saja", (d, w) -> {
                    if (onDone != null && biometricAvailable()) onDone.run();
                })
                .show();
    }

    // ============================================================ v1.1: brankas
    private File vaultDir() {
        File dir = new File(getFilesDir(), "vault");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    private void vaultSelectionDialog() {
        vaultDialog(selectedItems());
        exitSelection();
    }

    private void vaultDialog(final List<MediaItem> items) {
        if (items.isEmpty()) return;
        ensureVaultAuth(() -> new AnimBuilder()
                .setTitle("Masukkan ke Brankas")
                .setMessage(items.size() + " item disalin ke ruang privat aplikasi "
                        + "dan tidak tampil di galeri mana pun.")
                .setPositiveButton("Pindah (asli ke sampah)",
                        (d, w) -> copyToVault(items, true))
                .setNeutralButton("Salin saja", (d, w) -> copyToVault(items, false))
                .setNegativeButton("Batal", null)
                .show());
    }

    private String sanitizeName(String name) {
        String clean = name.replaceAll("[^A-Za-z0-9._-]", "_");
        if (clean.isEmpty() || clean.startsWith(".")) clean = "media" + clean;
        return clean;
    }

    private void copyToVault(final List<MediaItem> items, final boolean deleteOriginal) {
        toast("Menyalin ke brankas…");
        io.execute(() -> {
            final List<MediaItem> ok = new ArrayList<>();
            int fail = 0;
            for (MediaItem item : items) {
                try {
                    String fileName = System.currentTimeMillis() + "_"
                            + sanitizeName(item.name);
                    File dest = new File(vaultDir(), fileName);
                    long written = copyStream(getContentResolver()
                            .openInputStream(item.uri), new FileOutputStream(dest));
                    if (written <= 0 || (item.size > 0 && written != item.size)) {
                        dest.delete();
                        fail++;
                        continue;
                    }
                    Properties meta = new Properties();
                    meta.setProperty("name", item.name);
                    meta.setProperty("mime", item.mime);
                    meta.setProperty("video", String.valueOf(item.isVideo));
                    meta.setProperty("date", String.valueOf(item.dateAdded));
                    meta.setProperty("size", String.valueOf(written));
                    meta.setProperty("width", String.valueOf(item.width));
                    meta.setProperty("height", String.valueOf(item.height));
                    meta.setProperty("duration", String.valueOf(item.duration));
                    meta.setProperty("bucket", item.bucket);
                    FileOutputStream mo = new FileOutputStream(
                            new File(vaultDir(), fileName + ".meta"));
                    meta.store(mo, "GaleriKu vault");
                    mo.close();
                    ok.add(item);
                } catch (Exception e) {
                    fail++;
                }
            }
            final int failCount = fail;
            main.post(() -> {
                if (!ok.isEmpty()) {
                    toast(ok.size() + " item masuk brankas"
                            + (failCount > 0 ? ", " + failCount + " gagal" : ""));
                    if (deleteOriginal) trashItemsNow(ok);
                    if ("brankas".equals(subScreen)) showVault();
                } else {
                    toast("Gagal menyalin ke brankas, file asli tidak diubah");
                }
            });
        });
    }

    private long copyStream(InputStream in, OutputStream out) throws Exception {
        if (in == null) throw new Exception("input kosong");
        long total = 0;
        byte[] buffer = new byte[64 * 1024];
        int read;
        try {
            while ((read = in.read(buffer)) > 0) {
                out.write(buffer, 0, read);
                total += read;
            }
            out.flush();
        } finally {
            try { in.close(); } catch (Exception ignored) { }
            try { out.close(); } catch (Exception ignored) { }
        }
        return total;
    }

    private List<MediaItem> listVault() {
        List<MediaItem> out = new ArrayList<>();
        File[] files = vaultDir().listFiles();
        if (files == null) return out;
        for (File f : files) {
            if (f.getName().endsWith(".meta") || !f.isFile()) continue;
            MediaItem item = new MediaItem();
            item.inVault = true;
            item.vaultPath = f.getAbsolutePath();
            item.uri = Uri.fromFile(f);
            item.name = f.getName();
            item.size = f.length();
            item.dateAdded = f.lastModified() / 1000;
            item.bucket = "Brankas";
            File metaFile = new File(vaultDir(), f.getName() + ".meta");
            if (metaFile.exists()) {
                try {
                    Properties meta = new Properties();
                    FileInputStream in = new FileInputStream(metaFile);
                    meta.load(in);
                    in.close();
                    item.name = meta.getProperty("name", item.name);
                    item.mime = meta.getProperty("mime", "");
                    item.isVideo = Boolean.parseBoolean(meta.getProperty("video", "false"));
                    item.dateAdded = Long.parseLong(meta.getProperty("date",
                            String.valueOf(item.dateAdded)));
                    item.width = Integer.parseInt(meta.getProperty("width", "0"));
                    item.height = Integer.parseInt(meta.getProperty("height", "0"));
                    item.duration = Long.parseLong(meta.getProperty("duration", "0"));
                } catch (Exception ignored) { }
            }
            if (item.mime.isEmpty()) {
                String lower = item.name.toLowerCase(Locale.ROOT);
                item.isVideo = lower.endsWith(".mp4") || lower.endsWith(".mov")
                        || lower.endsWith(".mkv") || lower.endsWith(".webm");
                item.mime = item.isVideo ? "video/mp4" : "image/jpeg";
            }
            out.add(item);
        }
        Collections.sort(out, (a, b) -> Long.compare(b.dateAdded, a.dateAdded));
        return out;
    }

    private void showVault() {
        if (!vaultUnlocked) {
            LinearLayout box = scrollBox();
            box.setGravity(Gravity.CENTER);
            ImageView lock = iconView("lock", pal.accent, 64);
            LinearLayout.LayoutParams lkp = new LinearLayout.LayoutParams(dp(64), dp(64));
            lkp.gravity = Gravity.CENTER_HORIZONTAL;
            box.addView(lock, lkp);
            TextView t = text("Brankas terkunci", 20, pal.text, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(14), 0, dp(18));
            box.addView(t);
            View btn = primaryButton("Buka Brankas",
                    v -> ensureVaultAuth(() -> refreshContent()));
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bp.gravity = Gravity.CENTER_HORIZONTAL;
            box.addView(btn, bp);
            return;
        }
        vaultItems = listVault();
        shown = vaultItems;
        LinearLayout box = scrollBox();
        long total = 0;
        for (MediaItem it : vaultItems) total += it.size;
        box.addView(text(vaultItems.size() + " item · " + fmtSize(total)
                + " · tersimpan di ruang privat aplikasi", 14, pal.muted, false));
        LinearLayout actions = row();
        actions.setPadding(0, dp(12), 0, dp(14));
        actions.addView(ghostButton(hasPin() ? "Ganti PIN" : "Buat PIN",
                pal.text, v -> setPinDialog(null)));
        View spring = new View(this);
        actions.addView(spring, new LinearLayout.LayoutParams(0, 1, 1f));
        actions.addView(ghostButton("Kunci sekarang", pal.danger, v -> {
            vaultUnlocked = false;
            refreshContent();
        }));
        box.addView(actions);
        if (vaultItems.isEmpty()) {
            box.addView(emptyState("lock", "Brankas kosong",
                    "Pilih foto/video di galeri, lalu ketuk Brankas pada "
                            + "tombol melayang untuk memasukkannya ke sini.",
                    "Ke Galeri", v -> { subScreen = null; tab = "Galeri";
                            vaultUnlocked = false; refreshContent(); }));
            return;
        }
        int cols = Math.max(2, Math.min(4, columns));
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int cell = (screenW - dp(36) - dp(8) * (cols - 1)) / cols;
        for (int i = 0; i < vaultItems.size(); i += cols) {
            LinearLayout rowView = row();
            rowView.setGravity(Gravity.TOP);
            for (int j = 0; j < cols; j++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cell, cell);
                if (j > 0) lp.leftMargin = dp(8);
                lp.bottomMargin = dp(8);
                if (i + j < vaultItems.size()) {
                    rowView.addView(makeTile(vaultItems.get(i + j), cell), lp);
                } else {
                    rowView.addView(new View(this), lp);
                }
            }
            box.addView(rowView);
        }
        box.addView(hintText("Ketuk untuk membuka, tahan untuk pulihkan / bagikan / "
                + "hapus. File brankas tidak tampil di galeri lain dan terhapus "
                + "bila aplikasi dicopot."));
    }

    private void vaultItemMenu(final MediaItem item) {
        new AnimBuilder()
                .setTitle(item.name)
                .setItems(new String[]{"Pulihkan ke galeri", "Bagikan",
                        "Hapus permanen"}, (d, w) -> {
                    if (w == 0) restoreVaultItems(Collections.singletonList(item));
                    else if (w == 1) shareVaultItem(item);
                    else confirmDeleteVault(Collections.singletonList(item));
                }).show();
    }

    private void shareVaultItem(MediaItem item) {
        File f = new File(item.vaultPath);
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType(item.mime.isEmpty() ? "*/*" : item.mime);
        intent.putExtra(Intent.EXTRA_STREAM, VaultProvider.uriFor(f));
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(intent, "Bagikan"));
    }

    private void confirmDeleteVault(final List<MediaItem> items) {
        new AnimBuilder()
                .setTitle("Hapus permanen dari brankas?")
                .setMessage(items.size() + " item akan hilang selamanya dan "
                        + "tidak bisa dipulihkan.")
                .setPositiveButton("Hapus permanen", (d, w) -> {
                    for (MediaItem it : items) {
                        new File(it.vaultPath).delete();
                        new File(it.vaultPath + ".meta").delete();
                    }
                    toast("Dihapus permanen");
                    if ("brankas".equals(subScreen)) showVault();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void restoreVaultItems(final List<MediaItem> items) {
        toast("Memulihkan…");
        io.execute(() -> {
            int ok = 0, fail = 0;
            for (MediaItem item : items) {
                Uri dest = null;
                try {
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.MediaColumns.DISPLAY_NAME, item.name);
                    values.put(MediaStore.MediaColumns.MIME_TYPE,
                            item.mime.isEmpty() ? (item.isVideo ? "video/mp4" : "image/jpeg")
                                    : item.mime);
                    if (Build.VERSION.SDK_INT >= 29) {
                        values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                                item.isVideo ? "Movies/GaleriKu" : "Pictures/GaleriKu");
                        values.put(MediaStore.MediaColumns.IS_PENDING, 1);
                    }
                    Uri collection = item.isVideo
                            ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                            : MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
                    dest = getContentResolver().insert(collection, values);
                    if (dest == null) { fail++; continue; }
                    long written = copyStream(new FileInputStream(item.vaultPath),
                            getContentResolver().openOutputStream(dest));
                    if (written <= 0 || written != new File(item.vaultPath).length()) {
                        getContentResolver().delete(dest, null, null);
                        fail++;
                        continue;
                    }
                    if (Build.VERSION.SDK_INT >= 29) {
                        ContentValues done = new ContentValues();
                        done.put(MediaStore.MediaColumns.IS_PENDING, 0);
                        getContentResolver().update(dest, done, null, null);
                    }
                    // salinan galeri terverifikasi, baru hapus dari brankas
                    new File(item.vaultPath).delete();
                    new File(item.vaultPath + ".meta").delete();
                    ok++;
                } catch (Exception e) {
                    if (dest != null) {
                        try { getContentResolver().delete(dest, null, null); }
                        catch (Exception ignored) { }
                    }
                    fail++;
                }
            }
            final int okCount = ok, failCount = fail;
            main.post(() -> {
                toast(okCount + " item dipulihkan ke galeri"
                        + (failCount > 0 ? ", " + failCount + " gagal (tetap di brankas)" : ""));
                loadMedia();
                if ("brankas".equals(subScreen)) showVault();
            });
        });
    }

    // ============================================================ v1.1: folder tersembunyi
    private View selectAllRow(List<MediaItem> pool, String label) {
        LinearLayout r = row();
        r.setPadding(0, dp(4), 0, dp(10));
        boolean allSel = !pool.isEmpty();
        for (MediaItem it : pool) if (!listSelection.contains(it.key())) allSel = false;
        TextView t = text(allSel ? "Batalkan semua" : "Pilih semua",
                14, pal.accent, true);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(48));
        t.setPadding(dp(16), dp(10), dp(16), dp(10));
        t.setBackground(rippleBg(pal.chipBg, 999));
        pressable(t, 0.94f);
        final boolean select = !allSel;
        t.setOnClickListener(v -> {
            haptic(v);
            if (select) {
                for (MediaItem it : pool) listSelection.add(it.key());
            } else {
                for (MediaItem it : pool) listSelection.remove(it.key());
            }
            refreshContent();
        });
        r.addView(t);
        View spring = new View(this);
        r.addView(spring, new LinearLayout.LayoutParams(0, 1, 1f));
        if (!listSelection.isEmpty()) {
            r.addView(text(listSelection.size() + " " + label, 13, pal.muted, true));
        }
        return r;
    }

    private void showHidden() {
        LinearLayout box = scrollBox();
        box.addView(text("Folder tersembunyi tidak tampil di Galeri, Album, "
                + "Favorit, dan pencarian. File-nya tetap ada di HP dan bisa "
                + "dilihat aplikasi lain.", 14, pal.muted, false));
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (MediaItem it : all) {
            Integer c = counts.get(it.bucket);
            counts.put(it.bucket, c == null ? 1 : c + 1);
        }
        List<String> buckets = new ArrayList<>(counts.keySet());
        Collections.sort(buckets, String.CASE_INSENSITIVE_ORDER);
        box.addView(sectionTitle("Semua folder"));
        for (final String bucket : buckets) {
            final boolean hidden = hiddenBuckets.contains(bucket);
            LinearLayout r = row();
            r.setBackground(rounded(pal.surface, 16));
            r.setPadding(dp(16), dp(13), dp(12), dp(13));
            LinearLayout texts = col();
            TextView name = text(bucket.isEmpty() ? "Lainnya" : bucket, 16, pal.text, true);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            texts.addView(name);
            texts.addView(text(counts.get(bucket) + " item"
                    + (hidden ? " · tersembunyi" : ""), 13, pal.muted, false));
            r.addView(texts, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView toggle = text(hidden ? "Tampilkan" : "Sembunyikan",
                    14, hidden ? pal.accent : pal.muted, true);
            setBtnIcon(toggle, hidden ? "eye" : "eye_off",
                    hidden ? pal.accent : pal.muted, 17);
            toggle.setPadding(dp(14), dp(10), dp(14), dp(10));
            toggle.setMinHeight(dp(48));
            toggle.setGravity(Gravity.CENTER);
            toggle.setBackground(rippleBg(pal.chipBg, 999));
            r.addView(toggle);
            r.setContentDescription("Folder " + bucket
                    + (hidden ? ", tersembunyi" : ", tampil"));
            r.setOnClickListener(v -> {
                haptic(v);
                boolean nowHidden = !hiddenBuckets.remove(bucket);
                if (nowHidden) hiddenBuckets.add(bucket);
                saveHidden();
                refreshContent();
                snackbar(nowHidden ? "Folder disembunyikan" : "Folder ditampilkan",
                        "Urungkan", u -> {
                            if (nowHidden) hiddenBuckets.remove(bucket);
                            else hiddenBuckets.add(bucket);
                            saveHidden();
                            refreshContent();
                        });
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(8);
            r.setLayoutParams(lp);
            box.addView(r);
        }
        if (buckets.isEmpty()) {
            box.addView(emptyState("folder", "Belum ada folder",
                    "Folder foto dan video akan tampil di sini.", null, null));
        }
    }

    // ============================================================ v1.1: duplikat & file besar
    private String hashSample(MediaItem item) {
        try {
            android.os.ParcelFileDescriptor pfd =
                    getContentResolver().openFileDescriptor(item.uri, "r");
            if (pfd == null) return null;
            FileInputStream in = new FileInputStream(pfd.getFileDescriptor());
            java.nio.channels.FileChannel channel = in.getChannel();
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(String.valueOf(item.size).getBytes("UTF-8"));
            long[] offsets = {0, Math.max(0, item.size / 2 - 32768),
                    Math.max(0, item.size - 65536)};
            byte[] buffer = new byte[65536];
            for (long offset : offsets) {
                channel.position(offset);
                int read = in.read(buffer);
                if (read > 0) md.update(buffer, 0, read);
            }
            in.close();
            pfd.close();
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest()) sb.append(String.format(Locale.US, "%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }

    private void showDuplicates() {
        LinearLayout box = scrollBox();
        box.addView(text("Memindai file dengan ukuran sama, lalu membandingkan "
                + "isi awal, tengah, dan akhir file. Folder tersembunyi dilewati.",
                14, pal.muted, false));
        View scan = primaryButton("Pindai duplikat", v -> scanDuplicates());
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.topMargin = dp(16);
        sp.gravity = Gravity.CENTER_HORIZONTAL;
        box.addView(scan, sp);
        if (dupGroups.isEmpty()) {
            box.addView(emptyState("duplicate", "Belum ada hasil pindaian",
                    "Ketuk Pindai duplikat, GaleriKu membandingkan isi file "
                            + "yang ukurannya sama.",
                    null, null));
            return;
        }
        long reclaim = 0;
        int extras = 0;
        for (List<MediaItem> group : dupGroups) {
            for (int i = 1; i < group.size(); i++) {
                reclaim += group.get(i).size;
                extras++;
            }
        }
        box.addView(sectionTitle(dupGroups.size() + " grup kembar · " + extras
                + " salinan ekstra · bisa hemat " + fmtSize(reclaim)));
        box.addView(hintText("Item pertama tiap grup ditandai Simpan. "
                + "Centang yang mau dihapus ke sampah, bisa diubah."));
        List<MediaItem> dupPool = new ArrayList<>();
        for (List<MediaItem> g : dupGroups) dupPool.addAll(g);
        box.addView(selectAllRow(dupPool, "terpilih"));
        int groupNo = 1;
        for (List<MediaItem> group : dupGroups) {
            box.addView(sectionTitle("Grup " + groupNo++ + " · "
                    + fmtSize(group.get(0).size) + " per file"));
            for (int i = 0; i < group.size(); i++) {
                MediaItem item = group.get(i);
                String meta = (i == 0 ? "Simpan · " : "")
                        + item.bucket + " · " + dateLabel(item.dateAdded)
                        + " · " + fmtSize(item.size);
                box.addView(mediaListRow(item, meta, () -> refreshContent()));
            }
        }
        box.addView(spacer(1, 96)); // ruang aman di bawah FAB melayang
        box.addView(hintText("Tombol hapus melayang di bawah: item masuk "
                + "sampah dulu, masih bisa dipulihkan 30 hari."));
    }

    private void scanDuplicates() {
        scanCancelled = false;
        final TextView progressText = text("Menyiapkan…", 15, pal.text, false);
        final ProgressBar progressBar = new ProgressBar(
                this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setProgress(0);
        try {
            progressBar.getProgressDrawable().setColorFilter(pal.accent,
                    android.graphics.PorterDuff.Mode.SRC_IN);
        } catch (Exception ignored) { }
        LinearLayout progressBox = col();
        progressBox.setPadding(dp(24), dp(18), dp(24), dp(18));
        progressBox.addView(progressText);
        LinearLayout.LayoutParams pblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pblp.topMargin = dp(14);
        progressBox.addView(progressBar, pblp);
        final AlertDialog dialog = new AnimBuilder()
                .setTitle("Memindai duplikat")
                .setView(progressBox)
                .setNegativeButton("Batal", (d, w) -> scanCancelled = true)
                .setCancelable(false)
                .show();
        io.execute(() -> {
            Map<String, List<MediaItem>> bySize = new LinkedHashMap<>();
            for (MediaItem it : all) {
                if (hiddenBuckets.contains(it.bucket) || it.size <= 0) continue;
                String key = it.size + (it.isVideo ? "v" : "p");
                List<MediaItem> list = bySize.get(key);
                if (list == null) { list = new ArrayList<>(); bySize.put(key, list); }
                list.add(it);
            }
            List<MediaItem> candidates = new ArrayList<>();
            for (List<MediaItem> list : bySize.values()) {
                if (list.size() > 1) candidates.addAll(list);
            }
            Map<String, List<MediaItem>> byHash = new LinkedHashMap<>();
            int done = 0;
            for (MediaItem it : candidates) {
                if (scanCancelled) break;
                String hash = hashSample(it);
                done++;
                if (hash != null) {
                    List<MediaItem> list = byHash.get(hash);
                    if (list == null) { list = new ArrayList<>(); byHash.put(hash, list); }
                    list.add(it);
                }
                if (done % 10 == 0) {
                    final int d = done, total = candidates.size();
                    main.post(() -> {
                        progressText.setText("Membandingkan " + d + " dari "
                                + total + " file…");
                        progressBar.setProgress(total == 0 ? 100
                                : (int) (d * 100L / total));
                    });
                }
            }
            final List<List<MediaItem>> groups = new ArrayList<>();
            for (List<MediaItem> list : byHash.values()) {
                if (list.size() > 1) {
                    Collections.sort(list,
                            (a, b) -> Long.compare(b.dateAdded, a.dateAdded));
                    groups.add(list);
                }
            }
            Collections.sort(groups, (a, b) -> Long.compare(
                    b.get(0).size * (b.size() - 1), a.get(0).size * (a.size() - 1)));
            main.post(() -> {
                dialog.dismiss();
                if (scanCancelled) { toast("Pindaian dibatalkan"); return; }
                dupGroups = groups;
                listSelection.clear();
                for (List<MediaItem> group : groups) {
                    for (int i = 1; i < group.size(); i++) {
                        listSelection.add(group.get(i).key());
                    }
                }
                snackbar(groups.isEmpty() ? "Tidak ada duplikat, bersih!"
                        : groups.size() + " grup duplikat ditemukan", null, null);
                if ("duplikat".equals(subScreen)) refreshContent();
            });
        });
    }

    private void showLarge() {
        largeItems = new ArrayList<>();
        for (MediaItem it : all) {
            if (!hiddenBuckets.contains(it.bucket) && it.size >= 10L * 1024 * 1024) {
                largeItems.add(it);
            }
        }
        Collections.sort(largeItems, (a, b) -> Long.compare(b.size, a.size));
        if (largeItems.size() > 100) {
            largeItems = new ArrayList<>(largeItems.subList(0, 100));
        }
        LinearLayout box = scrollBox();
        long total = 0;
        for (MediaItem it : largeItems) total += it.size;
        box.addView(text("File 10 MB ke atas, terbesar dulu. Total "
                + largeItems.size() + " file · " + fmtSize(total)
                + ". Folder tersembunyi dilewati.", 14, pal.muted, false));
        box.addView(spacer(1, 14));
        if (largeItems.isEmpty()) {
            box.addView(emptyState("storage", "Tidak ada file besar",
                    "Tidak ada file 10 MB ke atas. Penyimpananmu ramping!",
                    null, null));
            return;
        }
        box.addView(selectAllRow(largeItems, "terpilih"));
        for (MediaItem item : largeItems) {
            String meta = fmtSize(item.size) + " · " + item.bucket + " · "
                    + dateLabel(item.dateAdded)
                    + (item.isVideo ? " · " + fmtDuration(item.duration) : "");
            box.addView(mediaListRow(item, meta, () -> refreshContent()));
        }
        box.addView(spacer(1, 96));
        box.addView(hintText("Tombol hapus melayang di bawah: item masuk "
                + "sampah dulu, masih bisa dipulihkan 30 hari."));
    }

    // ============================================================ v1.1: sampah in-app
    private void showTrash() {
        LinearLayout box = scrollBox();
        if (Build.VERSION.SDK_INT < 30) {
            box.addView(emptyText("Sampah in-app butuh Android 11 ke atas.\n"
                    + "Pulihkan lewat aplikasi Files / Galeri bawaan."));
            return;
        }
        box.addView(text("Item di sampah otomatis hilang permanen setelah "
                + "30 hari. Yang tampil di sini sampah yang bisa diakses GaleriKu.",
                14, pal.muted, false));
        box.addView(spacer(1, 14));
        if (trashItems.isEmpty() && !trashLoadedOnce) {
            box.addView(loadingState("Memuat sampah…"));
            loadTrash();
            return;
        }
        if (trashItems.isEmpty()) {
            box.addView(emptyState("trash", "Sampah kosong",
                    "Item yang kamu hapus dari GaleriKu tampil di sini "
                            + "selama 30 hari sebelum hilang permanen.",
                    null, null));
            return;
        }
        box.addView(selectAllRow(trashItems, "terpilih"));
        for (MediaItem item : trashItems) {
            String meta = fmtSize(item.size) + " · " + item.bucket;
            if (item.expires > 0) {
                long days = Math.max(0,
                        (item.expires * 1000L - System.currentTimeMillis()) / 86400000L);
                meta += " · hilang dalam " + days + " hari";
            }
            box.addView(mediaListRow(item, meta, () -> refreshContent()));
        }
        box.addView(spacer(1, 96));
    }

    private boolean trashLoadedOnce = false;

    private void loadTrash() {
        if (Build.VERSION.SDK_INT < 30) return;
        io.execute(() -> {
            List<MediaItem> items = new ArrayList<>();
            queryTrashed(items, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false);
            queryTrashed(items, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true);
            Collections.sort(items, (a, b) -> Long.compare(b.dateAdded, a.dateAdded));
            main.post(() -> {
                trashItems = items;
                trashLoadedOnce = true;
                if ("sampah".equals(subScreen)) {
                    // render ulang tanpa memicu loadTrash berulang
                    LinearLayout box = scrollBox();
                    if (trashItems.isEmpty()) {
                        box.addView(emptyState("trash", "Sampah kosong",
                                "Item yang kamu hapus dari GaleriKu tampil di "
                                        + "sini selama 30 hari sebelum hilang "
                                        + "permanen.", null, null));
                        updateFloatingActions();
                        return;
                    }
                    box.addView(text(trashItems.size()
                            + " item di sampah. Centang untuk memulihkan atau "
                            + "menghapus permanen.", 14, pal.muted, false));
                    box.addView(spacer(1, 14));
                    box.addView(selectAllRow(trashItems, "terpilih"));
                    for (MediaItem item : trashItems) {
                        String meta = fmtSize(item.size) + " · " + item.bucket;
                        if (item.expires > 0) {
                            long days = Math.max(0, (item.expires * 1000L
                                    - System.currentTimeMillis()) / 86400000L);
                            meta += " · hilang dalam " + days + " hari";
                        }
                        box.addView(mediaListRow(item, meta, () -> refreshContent()));
                    }
                    box.addView(spacer(1, 96));
                    updateFloatingActions();
                }
            });
        });
    }

    private void queryTrashed(List<MediaItem> out, Uri collection, boolean video) {
        String[] projection = {
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.MIME_TYPE,
                MediaStore.MediaColumns.DATE_ADDED,
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
                "date_expires"};
        android.os.Bundle args = new android.os.Bundle();
        args.putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY);
        Cursor c = null;
        try {
            c = getContentResolver().query(collection, projection, args, null);
            if (c == null) return;
            while (c.moveToNext()) {
                MediaItem it = new MediaItem();
                it.id = c.getLong(0);
                it.uri = ContentUris.withAppendedId(collection, it.id);
                it.name = safe(c.getString(1));
                it.mime = safe(c.getString(2));
                it.dateAdded = c.getLong(3);
                it.size = c.getLong(4);
                it.bucket = safe(c.getString(5));
                it.expires = c.getLong(6);
                it.isVideo = video;
                out.add(it);
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
    }

    private void trashAction(boolean permanent) {
        if (Build.VERSION.SDK_INT < 30 || listSelection.isEmpty()) return;
        List<Uri> uris = new ArrayList<>();
        for (MediaItem it : trashItems) {
            if (listSelection.contains(it.key())) uris.add(it.uri);
        }
        if (uris.isEmpty()) return;
        try {
            android.app.PendingIntent pi = permanent
                    ? MediaStore.createDeleteRequest(getContentResolver(), uris)
                    : MediaStore.createTrashRequest(getContentResolver(), uris, false);
            startIntentSenderForResult(pi.getIntentSender(),
                    permanent ? REQ_TRASH_DELETE : REQ_TRASH_RESTORE, null, 0, 0, 0);
        } catch (Exception e) {
            toast("Tidak bisa memproses sampah di HP ini");
        }
    }

    // ============================================================ v1.1: kenangan & slideshow
    private void showMemories() {
        LinearLayout box = scrollBox();
        Calendar now = Calendar.getInstance();
        List<MediaItem> onThisDay = new ArrayList<>();
        for (MediaItem it : all) {
            if (hiddenBuckets.contains(it.bucket)) continue;
            Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(it.dateAdded * 1000L);
            if (cal.get(Calendar.MONTH) == now.get(Calendar.MONTH)
                    && cal.get(Calendar.DAY_OF_MONTH) == now.get(Calendar.DAY_OF_MONTH)
                    && cal.get(Calendar.YEAR) < now.get(Calendar.YEAR)) {
                onThisDay.add(it);
            }
        }
        List<MediaItem> random = new ArrayList<>();
        List<MediaItem> pool = new ArrayList<>();
        for (MediaItem it : all) {
            if (!hiddenBuckets.contains(it.bucket)) pool.add(it);
        }
        Collections.shuffle(pool, new Random());
        for (int i = 0; i < Math.min(12, pool.size()); i++) random.add(pool.get(i));

        List<MediaItem> combined = new ArrayList<>();
        combined.addAll(onThisDay);
        for (MediaItem it : random) if (!combined.contains(it)) combined.add(it);
        shown = combined;

        if (!onThisDay.isEmpty()) {
            box.addView(sectionTitle("Hari ini di tahun lalu"));
            addTileGrid(box, onThisDay);
        }
        box.addView(sectionTitle("Acak untukmu"));
        if (random.isEmpty()) {
            box.addView(emptyState("sparkles", "Belum ada kenangan",
                    "Foto dan video lamamu akan muncul di sini.",
                    null, null));
        } else {
            addTileGrid(box, random);
        }
        List<MediaItem> photos = new ArrayList<>();
        for (MediaItem it : combined) if (!it.isVideo) photos.add(it);
        if (!photos.isEmpty()) {
            View btn = primaryButton("▶ Slideshow kenangan",
                    v -> startSlideshow(photos, 0));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(16);
            lp.gravity = Gravity.CENTER_HORIZONTAL;
            box.addView(btn, lp);
        }
    }

    private void addTileGrid(LinearLayout box, List<MediaItem> items) {
        int cols = 3;
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int cell = (screenW - dp(36) - dp(8) * (cols - 1)) / cols;
        for (int i = 0; i < items.size(); i += cols) {
            LinearLayout rowView = row();
            rowView.setGravity(Gravity.TOP);
            for (int j = 0; j < cols; j++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cell, cell);
                if (j > 0) lp.leftMargin = dp(8);
                lp.bottomMargin = dp(8);
                if (i + j < items.size()) {
                    rowView.addView(makeTile(items.get(i + j), cell), lp);
                } else {
                    rowView.addView(new View(this), lp);
                }
            }
            box.addView(rowView);
        }
    }

    private final Runnable slideTicker = new Runnable() {
        @Override public void run() {
            if (!slidePlaying) return;
            slideStep(1);
            main.postDelayed(this, slideIntervalSec * 1000L);
        }
    };

    private void startSlideshowFrom(MediaItem start) {
        List<MediaItem> photos = visiblePhotos();
        int index = photos.indexOf(start);
        if (start.isVideo) {
            toast("Slideshow untuk foto, mulai dari foto terbaru");
            index = 0;
        }
        closeViewer();
        startSlideshow(photos, Math.max(0, index));
    }

    private void startSlideshow(List<MediaItem> photos, int index) {
        if (photos.isEmpty()) { toast("Tidak ada foto untuk slideshow"); return; }
        slideList = new ArrayList<>(photos);
        if (slideShuffle) Collections.shuffle(slideList, new Random());
        slideIndex = Math.max(0, Math.min(index, slideList.size() - 1));
        if (slideBox == null) {
            slideBox = new FrameLayout(this);
            slideBox.setBackgroundColor(Color.BLACK);
            root.addView(slideBox, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        slideBox.removeAllViews();
        slideBox.animate().cancel();
        slideBox.setVisibility(View.VISIBLE);
        if (motion()) {
            slideBox.setAlpha(0f);
            slideBox.setScaleX(0.96f);
            slideBox.setScaleY(0.96f);
            slideBox.animate().alpha(1f).scaleX(1f).scaleY(1f)
                    .setDuration(340).setInterpolator(EASE_OUT).start();
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        slideImgA = new ImageView(this);
        slideImgA.setScaleType(ImageView.ScaleType.CENTER_CROP);
        slideImgB = new ImageView(this);
        slideImgB.setScaleType(ImageView.ScaleType.CENTER_CROP);
        slideImgB.setAlpha(0f);
        slideBox.addView(slideImgA, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        slideBox.addView(slideImgB, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        slideUseA = true;

        View touch = new View(this);
        final GestureDetector gd = new GestureDetector(this,
                new GestureDetector.SimpleOnGestureListener() {
                    @Override public boolean onSingleTapConfirmed(MotionEvent e) {
                        toggleSlidePlay();
                        return true;
                    }
                    @Override public boolean onFling(MotionEvent e1, MotionEvent e2,
                                                     float vx, float vy) {
                        if (Math.abs(vx) > 800) {
                            slideStep(vx < 0 ? 1 : -1);
                            restartSlideTimer();
                            return true;
                        }
                        return false;
                    }
                });
        touch.setOnTouchListener((v, e) -> gd.onTouchEvent(e));
        slideBox.addView(touch, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout top = row();
        top.setPadding(dp(14), dp(14), dp(14), dp(10));
        slideCounter = text("", 15, Color.WHITE, true);
        slideCounter.setBackground(rounded(Color.argb(120, 0, 0, 0), 999));
        slideCounter.setPadding(dp(14), dp(7), dp(14), dp(7));
        top.addView(slideCounter);
        View spring = new View(this);
        top.addView(spring, new LinearLayout.LayoutParams(0, 1, 1f));
        ImageView close = iconButton("close", Color.WHITE, v -> closeSlideshow());
        close.setBackground(rounded(Color.argb(120, 0, 0, 0), 999));
        top.addView(close);
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.gravity = Gravity.TOP;
        slideBox.addView(top, tp);

        LinearLayout bottom = row();
        bottom.setGravity(Gravity.CENTER);
        bottom.setBackground(rounded(Color.argb(120, 0, 0, 0), 0));
        bottom.setPadding(dp(10), dp(10), dp(10), dp(16));
        bottom.addView(viewerBtn("prev", v -> { slideStep(-1); restartSlideTimer(); }));
        slidePlayBtn = viewerBtn("pause", v -> toggleSlidePlay());
        bottom.addView(slidePlayBtn);
        bottom.addView(viewerBtn("next", v -> { slideStep(1); restartSlideTimer(); }));
        final TextView intervalBtn = viewerBtn(slideIntervalSec + " dtk", null);
        intervalBtn.setOnClickListener(v -> {
            slideIntervalSec = slideIntervalSec == 3 ? 5 : slideIntervalSec == 5 ? 10 : 3;
            intervalBtn.setText(slideIntervalSec + " dtk");
            restartSlideTimer();
        });
        bottom.addView(intervalBtn);
        final TextView shuffleBtn = viewerBtn(slideShuffle ? "🔀 Acak (aktif)" : "🔀 Acak", null);
        shuffleBtn.setOnClickListener(v -> {
            slideShuffle = !slideShuffle;
            shuffleBtn.setText(slideShuffle ? "Acak (aktif)" : "Acak");
            if (slideShuffle) {
                MediaItem current = slideList.get(slideIndex);
                Collections.shuffle(slideList, new Random());
                slideIndex = Math.max(0, slideList.indexOf(current));
            }
        });
        bottom.addView(shuffleBtn);
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.gravity = Gravity.BOTTOM;
        slideBox.addView(bottom, bp);

        slidePlaying = true;
        showSlide(false);
        restartSlideTimer();
        scheduleSlideChromeHide(top, bottom);
    }

    private void scheduleSlideChromeHide(View top, View bottom) {
        main.postDelayed(() -> {
            if (slideBox != null && slideBox.getVisibility() == View.VISIBLE
                    && slidePlaying && motion()) {
                top.animate().alpha(0f).translationY(-dp(16))
                        .setDuration(320).setInterpolator(EASE_OUT).start();
                bottom.animate().alpha(0f).translationY(dp(16))
                        .setDuration(320).setInterpolator(EASE_OUT).start();
            }
        }, 3600);
    }

    private void restartSlideTimer() {
        main.removeCallbacks(slideTicker);
        if (slidePlaying) main.postDelayed(slideTicker, slideIntervalSec * 1000L);
    }

    private void toggleSlidePlay() {
        slidePlaying = !slidePlaying;
        setPlayState(slidePlayBtn, slidePlaying);
        restartSlideTimer();
    }

    private void slideStep(int dir) {
        if (slideList.isEmpty()) return;
        slideIndex = (slideIndex + dir + slideList.size()) % slideList.size();
        showSlide(true);
    }

    private void showSlide(boolean animate) {
        if (slideList.isEmpty()) return;
        final MediaItem item = slideList.get(slideIndex);
        if (slideCounter != null) {
            slideCounter.setText((slideIndex + 1) + " / " + slideList.size()
                    + " · " + dateLabel(item.dateAdded));
        }
        io.execute(() -> {
            Bitmap bmp = decodeFull(item, 1600);
            main.post(() -> {
                if (slideBox == null || slideBox.getVisibility() != View.VISIBLE
                        || bmp == null) return;
                ImageView incoming = slideUseA ? slideImgB : slideImgA;
                ImageView outgoing = slideUseA ? slideImgA : slideImgB;
                if (!animate || animationsOff()) {
                    slideImgA.setImageBitmap(bmp);
                    slideImgA.setAlpha(1f);
                    slideImgB.setAlpha(0f);
                    slideUseA = true;
                    kenBurns(slideImgA);
                    return;
                }
                incoming.setImageBitmap(bmp);
                incoming.setAlpha(0f);
                incoming.animate().alpha(1f).setDuration(600).start();
                outgoing.animate().alpha(0f).setDuration(600).start();
                slideUseA = !slideUseA;
                kenBurns(incoming);
            });
        });
    }

    private void kenBurns(ImageView img) {
        if (animationsOff()) return;
        img.setScaleX(1f);
        img.setScaleY(1f);
        img.animate().scaleX(1.08f).scaleY(1.08f)
                .setDuration(slideIntervalSec * 1000L + 600)
                .setInterpolator(new android.view.animation.LinearInterpolator()).start();
    }

    private void closeSlideshow() {
        slidePlaying = false;
        main.removeCallbacks(slideTicker);
        if (slideBox != null && slideBox.getVisibility() == View.VISIBLE && motion()) {
            final FrameLayout box = slideBox;
            box.animate().cancel();
            box.animate().alpha(0f).scaleX(0.96f).scaleY(0.96f)
                    .setDuration(220).setInterpolator(EASE_DECEL)
                    .withEndAction(() -> {
                        box.setVisibility(View.GONE);
                        box.removeAllViews();
                        box.setAlpha(1f);
                        box.setScaleX(1f);
                        box.setScaleY(1f);
                    }).start();
        } else if (slideBox != null) {
            slideBox.setVisibility(View.GONE);
            slideBox.removeAllViews();
        }
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    // ============================================================ v1.1: editor foto
    private void openEditor(final MediaItem item) {
        if (item.isVideo) { toast("Editor untuk foto"); return; }
        closeViewer();
        editorItem = item;
        editorRatio = 0f;
        editorOffX = 0;
        editorOffY = 0;
        editorUndo.clear();
        editorPreCrop = null;
        if (editorBox == null) {
            editorBox = new FrameLayout(this);
            root.addView(editorBox, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        editorBox.setBackgroundColor(pal.bg);
        editorBox.removeAllViews();
        editorBox.animate().cancel();
        editorBox.setVisibility(View.VISIBLE);
        if (motion()) {
            editorBox.setAlpha(0f);
            editorBox.setTranslationY(dp(36));
            editorBox.animate().alpha(1f).translationY(0f)
                    .setDuration(340).setInterpolator(EASE_OUT).start();
        }

        LinearLayout colBox = col();
        LinearLayout top = row();
        top.setPadding(dp(10), dp(12), dp(14), dp(8));
        top.addView(iconButton("close", pal.text, v -> confirmCloseEditor()));
        LinearLayout titles = col();
        titles.addView(text("Edit foto", 19, pal.text, true));
        titles.addView(text("Disimpan sebagai salinan, asli tidak diubah",
                13, pal.muted, false));
        top.addView(titles, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(primaryButton("Simpan salinan", v -> saveEditedCopy()));
        colBox.addView(top);

        FrameLayout previewWrap = new FrameLayout(this);
        previewWrap.setBackgroundColor(Color.BLACK);
        editorPreview = new ImageView(this);
        editorPreview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        editorPreview.setContentDescription("Pratinjau foto yang diedit");
        previewWrap.addView(editorPreview, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        ProgressBar editorSpinner = new ProgressBar(this);
        editorSpinner.setIndeterminate(true);
        try {
            editorSpinner.getIndeterminateDrawable().setColorFilter(Color.WHITE,
                    android.graphics.PorterDuff.Mode.SRC_IN);
        } catch (Exception ignored) { }
        editorSpinner.setTag("editorSpinner");
        FrameLayout.LayoutParams eslp = new FrameLayout.LayoutParams(dp(48), dp(48));
        eslp.gravity = Gravity.CENTER;
        previewWrap.addView(editorSpinner, eslp);
        colBox.addView(previewWrap, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout tools = row();
        tools.setGravity(Gravity.CENTER);
        tools.setPadding(dp(8), dp(12), dp(8), dp(2));
        tools.addView(editorTool("⟳ Putar", v -> transformEditor(90, 1, 1)));
        tools.addView(editorTool("↔ Balik", v -> transformEditor(0, -1, 1)));
        tools.addView(editorTool("↕ Balik", v -> transformEditor(0, 1, -1)));
        tools.addView(editorTool("↩ Urungkan", v -> undoEditor()));
        tools.addView(editorTool("Atur ulang", v -> {
            if (editorOriginal != null) {
                pushUndo();
                editorCurrent = editorOriginal;
                editorRatio = 0f;
                editorPreCrop = null;
                refreshEditor();
            }
        }));
        colBox.addView(tools);

        LinearLayout chips = row();
        chips.setGravity(Gravity.CENTER);
        chips.setPadding(dp(8), dp(8), dp(8), dp(4));
        String[] labels = {"Asli", "1:1", "4:3", "3:4", "16:9", "9:16"};
        float[] ratios = {0f, 1f, 4f / 3f, 3f / 4f, 16f / 9f, 9f / 16f};
        for (int i = 0; i < labels.length; i++) {
            final float ratio = ratios[i];
            TextView chip = text(labels[i], 14, pal.muted, true);
            chip.setBackground(rippleBg(pal.chipBg, 999));
            pressable(chip, 0.92f);
            chip.setPadding(dp(15), dp(10), dp(15), dp(10));
            chip.setMinHeight(dp(48));
            chip.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cp.rightMargin = dp(7);
            chip.setOnClickListener(v -> applyCropRatio(ratio));
            chips.addView(chip, cp);
        }
        colBox.addView(chips);

        LinearLayout sliders = col();
        sliders.setPadding(dp(22), dp(4), dp(22), dp(16));
        sliders.addView(editorSlider("Geser horizontal", true));
        sliders.addView(editorSlider("Geser vertikal", false));
        colBox.addView(sliders);

        editorBox.addView(colBox, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        io.execute(() -> {
            Bitmap bmp = decodeFull(item, 4096);
            main.post(() -> {
                if (bmp == null) {
                    toast("Foto tidak bisa dibuka untuk diedit");
                    closeEditor();
                    return;
                }
                editorOriginal = bmp;
                editorCurrent = bmp;
                View spinner = editorBox.findViewWithTag("editorSpinner");
                if (spinner != null) spinner.setVisibility(View.GONE);
                refreshEditor();
            });
        });
    }

    private View editorTool(String label, View.OnClickListener click) {
        String[] parsed = parseGlyph(label);
        if ("Atur ulang".equals(parsed[1])) parsed[0] = "reset";
        LinearLayout cell = col();
        cell.setGravity(Gravity.CENTER);
        cell.setMinimumHeight(dp(56));
        cell.setPadding(dp(4), dp(7), dp(4), dp(7));
        cell.setBackground(rippleBg(pal.surface, 16));
        if (parsed[0] != null) {
            ImageView ic = iconView(parsed[0], pal.text, 20);
            cell.addView(ic, new LinearLayout.LayoutParams(dp(20), dp(20)));
        }
        TextView lab = text(parsed[1], 11.5f, pal.text, true);
        lab.setSingleLine(true);
        lab.setPadding(0, dp(4), 0, 0);
        cell.addView(lab);
        cell.setContentDescription(parsed[1]);
        pressable(cell, 0.92f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = dp(6);
        cell.setLayoutParams(lp);
        cell.setOnClickListener(v -> { haptic(v); click.onClick(v); });
        return cell;
    }

    private View editorSlider(String label, final boolean horizontal) {
        LinearLayout r = row();
        TextView name = text(label, 13, pal.muted, false);
        name.setMinWidth(dp(132));
        r.addView(name);
        SeekBar bar = new SeekBar(this);
        bar.setMax(200);
        bar.setProgress(100);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                if (!fromUser) return;
                if (horizontal) editorOffX = p - 100;
                else editorOffY = p - 100;
                if (editorRatio > 0 && editorPreCrop != null) {
                    editorCurrent = cropBitmap(editorPreCrop, editorRatio,
                            editorOffX, editorOffY);
                    refreshEditor();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { }
            @Override public void onStopTrackingTouch(SeekBar sb) { }
        });
        r.addView(bar, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return r;
    }

    private void refreshEditor() {
        if (editorPreview != null && editorCurrent != null) {
            editorPreview.setImageBitmap(editorCurrent);
        }
    }

    private void pushUndo() {
        if (editorCurrent != null) {
            editorUndo.add(editorCurrent);
            while (editorUndo.size() > 6) editorUndo.remove(0);
        }
    }

    private void undoEditor() {
        if (editorUndo.isEmpty()) { toast("Tidak ada yang diurungkan"); return; }
        editorCurrent = editorUndo.remove(editorUndo.size() - 1);
        editorRatio = 0f;
        editorPreCrop = null;
        refreshEditor();
    }

    private void transformEditor(float rotate, float scaleX, float scaleY) {
        if (editorCurrent == null) return;
        pushUndo();
        Matrix matrix = new Matrix();
        if (rotate != 0) matrix.postRotate(rotate);
        if (scaleX != 1 || scaleY != 1) matrix.postScale(scaleX, scaleY);
        editorCurrent = Bitmap.createBitmap(editorCurrent, 0, 0,
                editorCurrent.getWidth(), editorCurrent.getHeight(), matrix, true);
        editorRatio = 0f;
        editorPreCrop = null;
        refreshEditor();
    }

    private void applyCropRatio(float ratio) {
        if (editorCurrent == null) return;
        if (ratio <= 0) {
            if (editorPreCrop != null) {
                editorCurrent = editorPreCrop;
                editorPreCrop = null;
                editorRatio = 0f;
                refreshEditor();
            }
            return;
        }
        if (editorRatio <= 0) {
            pushUndo();
            editorPreCrop = editorCurrent;
        }
        editorRatio = ratio;
        editorCurrent = cropBitmap(editorPreCrop, ratio, editorOffX, editorOffY);
        refreshEditor();
        toast("Potongan " + ratioLabel(ratio) + ", geser pakai slider bila perlu");
    }

    private String ratioLabel(float ratio) {
        if (ratio == 1f) return "1:1";
        if (Math.abs(ratio - 4f / 3f) < 0.01f) return "4:3";
        if (Math.abs(ratio - 3f / 4f) < 0.01f) return "3:4";
        if (Math.abs(ratio - 16f / 9f) < 0.01f) return "16:9";
        return "9:16";
    }

    private Bitmap cropBitmap(Bitmap src, float ratio, int offX, int offY) {
        int w = src.getWidth(), h = src.getHeight();
        int cropW = w, cropH = (int) (w / ratio);
        if (cropH > h) {
            cropH = h;
            cropW = (int) (h * ratio);
        }
        int maxX = w - cropW, maxY = h - cropH;
        int x = (int) ((offX + 100) / 200f * maxX);
        int y = (int) ((offY + 100) / 200f * maxY);
        x = Math.max(0, Math.min(x, maxX));
        y = Math.max(0, Math.min(y, maxY));
        return Bitmap.createBitmap(src, x, y, cropW, cropH);
    }

    private void saveEditedCopy() {
        if (editorCurrent == null || editorItem == null) return;
        final Bitmap toSave = editorCurrent;
        final MediaItem source = editorItem;
        toast("Menyimpan salinan…");
        io.execute(() -> {
            Uri dest = null;
            boolean ok = false;
            try {
                boolean png = "image/png".equals(source.mime);
                String base = source.name.replaceAll("\\.[^.]+$", "");
                String name = base + "_edit_" + System.currentTimeMillis()
                        + (png ? ".png" : ".jpg");
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                values.put(MediaStore.MediaColumns.MIME_TYPE,
                        png ? "image/png" : "image/jpeg");
                if (Build.VERSION.SDK_INT >= 29) {
                    values.put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/GaleriKu");
                    values.put(MediaStore.MediaColumns.IS_PENDING, 1);
                }
                dest = getContentResolver().insert(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
                if (dest != null) {
                    OutputStream out = getContentResolver().openOutputStream(dest);
                    ok = toSave.compress(png ? Bitmap.CompressFormat.PNG
                            : Bitmap.CompressFormat.JPEG, 92, out);
                    if (out != null) out.close();
                    if (ok && Build.VERSION.SDK_INT >= 29) {
                        ContentValues done = new ContentValues();
                        done.put(MediaStore.MediaColumns.IS_PENDING, 0);
                        getContentResolver().update(dest, done, null, null);
                    }
                }
            } catch (Exception e) {
                ok = false;
            }
            if (!ok && dest != null) {
                try { getContentResolver().delete(dest, null, null); }
                catch (Exception ignored) { }
            }
            final boolean success = ok;
            main.post(() -> {
                if (success) {
                    toast("Salinan tersimpan di album GaleriKu");
                    closeEditor();
                    loadMedia();
                } else {
                    toast("Gagal menyimpan, foto asli tidak diubah");
                }
            });
        });
    }

    private void confirmCloseEditor() {
        boolean edited = !editorUndo.isEmpty() || editorRatio > 0;
        if (!edited) { closeEditor(); return; }
        new AnimBuilder()
                .setTitle("Buang perubahan?")
                .setMessage("Editan belum disimpan sebagai salinan. "
                        + "Foto asli tidak berubah.")
                .setPositiveButton("Buang", (d, w) -> closeEditor())
                .setNegativeButton("Lanjut edit", null)
                .show();
    }

    private void closeEditor() {
        if (editorBox != null && editorBox.getVisibility() == View.VISIBLE && motion()) {
            final FrameLayout box = editorBox;
            box.animate().cancel();
            box.animate().alpha(0f).translationY(dp(30))
                    .setDuration(220).setInterpolator(EASE_DECEL)
                    .withEndAction(() -> {
                        box.setVisibility(View.GONE);
                        box.removeAllViews();
                        box.setAlpha(1f);
                        box.setTranslationY(0f);
                    }).start();
        } else if (editorBox != null) {
            editorBox.setVisibility(View.GONE);
            editorBox.removeAllViews();
        }
        editorOriginal = null;
        editorCurrent = null;
        editorPreCrop = null;
        editorUndo.clear();
        editorItem = null;
    }

}
