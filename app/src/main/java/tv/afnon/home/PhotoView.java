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

import java.util.List;

/**
 * The slideshow filling the screen: one picture fades into the next. It has no timer of its own: its screen calls
 * {@link #tick} every second. A light shade at the top and bottom keeps white text readable on a bright picture.
 */
final class PhotoView extends FrameLayout {
    static final long STAY_MS = 20_000;
    private static final long FADE_MS = 1500;
    /** Shared, so the screensaver carries on from Home's picture instead of starting over. */
    private static int index = -1;
    /** The picture last shown: a screen opening over Home starts with it at once, not with a plain ground. */
    private static Bitmap last;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ImageView[] layers = new ImageView[2];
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
            any = true;
            shownAt = SystemClock.elapsedRealtime();
        }
    }

    /** Shows the next picture when this one's time is up. */
    void tick() {
        if (loading || (any && SystemClock.elapsedRealtime() - shownAt < STAY_MS)) return;
        Context c = getContext().getApplicationContext();
        int w = getResources().getDisplayMetrics().widthPixels, h = getResources().getDisplayMetrics().heightPixels;
        boolean first = !any;
        loading = true;
        new Thread(() -> {
            List<String> all = Photos.all(c);
            // One picture only: it is already up.
            if (all.isEmpty() || (all.size() == 1 && !first)) {
                main.post(() -> done(null));
                return;
            }
            // A screen built again (language, back from the screensaver) starts on the picture that was up.
            index = (Math.max(0, first ? index : index + 1)) % all.size();
            Bitmap b = Photos.load(c, all.get(index), w, h);
            main.post(() -> done(b));
        }, "photo").start();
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
        in.animate().alpha(1f).setDuration(any ? FADE_MS : 400).withEndAction(() -> {
            out.setAlpha(0f);
            out.setImageDrawable(null);
        }).start();
        any = true;
    }
}
