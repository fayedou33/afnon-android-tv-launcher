package tv.afnon.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

/**
 * The slideshow filling the screen: one picture fades into the next. It has no timer of its own: its screen calls
 * {@link #tick} every second. A light shade at the top and bottom keeps white text readable on a bright picture.
 */
final class PhotoView extends FrameLayout {
    static final long STAY_MS = 15_000;
    private static final long FADE_MS = 1500;
    /** The picture last shown: a screen opening over Home starts with it at once, not with a plain ground. */
    private static Bitmap last;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ImageView[] layers = new ImageView[2];
    private final android.animation.ValueAnimator[] moves = new android.animation.ValueAnimator[2];
    private final java.util.Random random = new java.util.Random();
    private boolean closer = true;
    private final View shade;
    private int front;
    private long shownAt;
    private boolean loading, any;

    /** dim: a darker shade all over, for screens full of text. */
    PhotoView(Context c, boolean dim) {
        super(c);
        setBackgroundColor(0xFF10202C);
        for (int i = 0; i < 2; i++) {
            layers[i] = new ImageView(c);
            layers[i].setScaleType(ImageView.ScaleType.CENTER_CROP);
            layers[i].setAlpha(0f);
            addView(layers[i], new LayoutParams(-1, -1));
        }
        shade = new View(c);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            dim ? new int[] {0x99000000, 0x80000000, 0x99000000}
                : new int[] {0x73000000, 0x1A000000, 0x00000000, 0x33000000, 0x99000000}));
        addView(shade, new LayoutParams(-1, -1));
        if (last != null) {
            layers[0].setImageBitmap(last);
            layers[0].setAlpha(1f);
            drift(layers[0]);
            any = true;
            shownAt = SystemClock.elapsedRealtime();
        }
    }

    /** Shows the next picture when this one's time is up. */
    void tick() {
        if (loading || !shownHere || (any && SystemClock.elapsedRealtime() - shownAt < stay)) return;
        Context c = getContext().getApplicationContext();
        int w = getResources().getDisplayMetrics().widthPixels, h = getResources().getDisplayMetrics().heightPixels;
        loading = true;
        new Thread(() -> {
            String path = Photos.next(c);
            if (path != null && Photos.video(path)) {
                main.post(() -> play(path));
                return;
            }
            Bitmap b = path == null ? null : Photos.load(c, path, w, h);
            main.post(() -> done(b));
        }, "photo").start();
    }

    // ---- a video: silent, over and over, filling the screen

    private android.view.TextureView screen;
    private android.media.MediaPlayer player;
    private boolean shownHere = true;
    private long stay = STAY_MS;

    private void play(String path) {
        if (!shownHere) {
            loading = false;
            return;
        }
        stopVideo();
        android.view.TextureView v = new android.view.TextureView(getContext());
        screen = v;
        v.setAlpha(0.01f);   // at 0 it might never be drawn, and so never ready
        addView(v, new LayoutParams(-1, -1));
        shade.bringToFront();
        v.setSurfaceTextureListener(new android.view.TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(android.graphics.SurfaceTexture t, int w, int h) {
                if (screen == v) start(path, v, t);
            }

            @Override public void onSurfaceTextureSizeChanged(android.graphics.SurfaceTexture t, int w, int h) {}

            @Override public boolean onSurfaceTextureDestroyed(android.graphics.SurfaceTexture t) { return true; }

            @Override public void onSurfaceTextureUpdated(android.graphics.SurfaceTexture t) {}
        });
        // Nothing within a few seconds: the TV can't, or is busy. On to the next one.
        main.postDelayed(() -> {
            if (screen == v && loading) failed(path);
        }, 8000);
    }

    private void start(String path, android.view.TextureView v, android.graphics.SurfaceTexture t) {
        android.media.MediaPlayer p = new android.media.MediaPlayer();
        player = p;
        try {
            p.setDataSource(path);
            p.setSurface(new android.view.Surface(t));
            p.setVolume(0f, 0f);
            p.setLooping(true);
            p.setOnErrorListener((m, what, extra) -> {
                if (player == p) failed(path);
                return true;
            });
            p.setOnVideoSizeChangedListener((m, w, h) -> fill(v, w, h));
            p.setOnPreparedListener(m -> {
                if (player != p) return;
                m.start();
                loading = false;
                any = true;
                shownAt = SystemClock.elapsedRealtime();
                // A short one twice or more; a long one not to its end.
                stay = Math.max(STAY_MS, Math.min(2 * STAY_MS, m.getDuration()));
                v.animate().alpha(1f).setStartDelay(150).setDuration(FADE_MS).start();
            });
            p.prepareAsync();
        } catch (java.io.IOException | RuntimeException e) {
            failed(path);
        }
    }

    /** As the pictures: the screen is filled and what doesn't fit is cut evenly. */
    private void fill(android.view.TextureView v, int w, int h) {
        if (w <= 0 || h <= 0 || v.getWidth() == 0) return;
        float vw = v.getWidth(), vh = v.getHeight(), k = Math.max(vw / w, vh / h);
        android.graphics.Matrix m = new android.graphics.Matrix();
        m.setScale(w * k / vw, h * k / vh, vw / 2, vh / 2);
        v.setTransform(m);
    }

    private void failed(String path) {
        Photos.cannotPlay(path);
        stopVideo();
        loading = false;
        shownAt = 0;
    }

    private void stopVideo() {
        android.media.MediaPlayer p = player;
        player = null;
        if (p != null) {
            try {
                p.release();
            } catch (RuntimeException ignored) {
                // Gone already.
            }
        }
        if (screen != null) removeView(screen);
        screen = null;
    }

    /** A slow camera move over the picture while it is up: a little closer, and a little to one side; never past its edge. */
    private void drift(ImageView v) {
        if (moves[v == layers[0] ? 0 : 1] != null) moves[v == layers[0] ? 0 : 1].cancel();
        if (!Photos.moving(getContext())) {
            v.setScaleX(1f);
            v.setScaleY(1f);
            v.setTranslationX(0);
            v.setTranslationY(0);
            return;
        }
        float from = closer ? 1.02f : 1.12f, to = closer ? 1.12f : 1.02f;
        closer = !closer;
        float x = (random.nextBoolean() ? 1 : -1) * 0.04f, y = (random.nextBoolean() ? 1 : -1) * 0.02f;
        android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(STAY_MS + 3 * FADE_MS);
        a.setInterpolator(new android.view.animation.LinearInterpolator());
        a.addUpdateListener(t -> {
            float k = (float) t.getAnimatedValue(), s = from + (to - from) * k;
            // As far to the side as this much of zoom leaves room for.
            float room = (s - 1.02f) / 0.1f;
            v.setScaleX(s);
            v.setScaleY(s);
            v.setTranslationX(v.getWidth() * x * room);
            v.setTranslationY(v.getHeight() * y * room);
        });
        moves[v == layers[0] ? 0 : 1] = a;
        a.start();
    }

    /** The screen went behind another: nothing moves, or keeps the TV busy, unseen. */
    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        shownHere = visibility == VISIBLE;
        // An app in front needs the TV's video decoder: this one lets go of it at once, and another picture comes on return.
        if (!shownHere && screen != null) {
            stopVideo();
            loading = false;
            shownAt = SystemClock.elapsedRealtime() - stay;
        }
        for (android.animation.ValueAnimator a : moves) {
            if (a == null) continue;
            if (visibility == VISIBLE) a.resume();
            else a.pause();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        shownHere = getWindowVisibility() == VISIBLE;
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        shownHere = false;
        stopVideo();
        loading = false;
        for (android.animation.ValueAnimator a : moves) if (a != null) a.cancel();
    }

    private void done(Bitmap b) {
        loading = false;
        shownAt = SystemClock.elapsedRealtime();
        stay = STAY_MS;
        // An unreadable picture is passed over after its turn.
        if (b == null) return;
        ImageView in = layers[1 - front], out = layers[front];
        front = 1 - front;
        last = b;
        in.setImageBitmap(b);
        // In over out, and the shade over both.
        in.bringToFront();
        shade.bringToFront();
        out.setAlpha(any ? 1f : 0f);
        in.setAlpha(0f);
        drift(in);
        // Over a video the picture fades in too; the video then stops and lets go of the TV's decoder.
        if (screen != null) out.setAlpha(0f);
        in.animate().alpha(1f).setDuration(any ? FADE_MS : 400).withEndAction(() -> {
            stopVideo();
            out.setAlpha(0f);
            out.setImageDrawable(null);
        }).start();
        any = true;
    }
}
