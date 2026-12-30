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
        if (loading || (any && SystemClock.elapsedRealtime() - shownAt < STAY_MS)) return;
        Context c = getContext().getApplicationContext();
        int w = getResources().getDisplayMetrics().widthPixels, h = getResources().getDisplayMetrics().heightPixels;
        loading = true;
        new Thread(() -> {
            String path = Photos.next(c);
            Bitmap b = path == null ? null : Photos.load(c, path, w, h);
            main.post(() -> done(b));
        }, "photo").start();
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
        for (android.animation.ValueAnimator a : moves) {
            if (a == null) continue;
            if (visibility == VISIBLE) a.resume();
            else a.pause();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        for (android.animation.ValueAnimator a : moves) if (a != null) a.cancel();
    }

    private void done(Bitmap b) {
        loading = false;
        shownAt = SystemClock.elapsedRealtime();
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
        in.animate().alpha(1f).setDuration(any ? FADE_MS : 400).withEndAction(() -> {
            out.setAlpha(0f);
            out.setImageDrawable(null);
        }).start();
        any = true;
    }
}
