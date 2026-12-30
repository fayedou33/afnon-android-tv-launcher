package tv.afnon.home;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

/**
 * Every app in one column beside the favourites. It turns under the chosen app, which stays in the middle: the further one
 * is from it, the more it melts into the picture, until it is gone, so nothing is ever cut at an edge. One view takes
 * the focus for the whole column; {@link #turn} moves it. An app's icon is read off the main thread when it comes near.
 */
final class AppWheel extends FrameLayout {
    /** Between two apps, and how many of them from the middle an app is fully gone (design px). */
    private static final float STEP = 116, GONE = 3.4f;
    private static final long TURN_MS = 260;

    private final List<String> apps = new ArrayList<>();
    private final List<LinearLayout> items = new ArrayList<>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Typeface plain, bold;
    private final IntFunction<String> name;
    private final boolean[] read;
    private ValueAnimator turning;
    private int chosen;
    /** Where the column is, in apps; between two of them while it turns. */
    private float at;

    AppWheel(Context c, List<String> apps, IntFunction<String> name, Typeface plain, Typeface bold) {
        super(c);
        this.apps.addAll(apps);
        this.name = name;
        this.plain = plain;
        this.bold = bold;
        read = new boolean[apps.size()];
        for (int i = 0; i < apps.size(); i++) items.add(null);
        setFocusable(true);
        setSoundEffectsEnabled(false);
        setClipChildren(false);
        setOnClickListener(v -> { if (!this.apps.isEmpty()) Apps.launch(getContext(), this.apps.get(chosen)); });
        lay();
    }

    boolean isEmpty() { return apps.isEmpty(); }

    int chosen() { return chosen; }

    /** One app down (1) or up (-1); false at either end. */
    boolean turn(int by) {
        int to = chosen + by;
        if (to < 0 || to >= apps.size()) return false;
        chosen = to;
        Sounds.move(getContext());
        if (turning != null) turning.cancel();
        turning = ValueAnimator.ofFloat(at, to);
        turning.setDuration(TURN_MS);
        turning.setInterpolator(Ui.EASE);
        turning.addUpdateListener(a -> {
            at = (float) a.getAnimatedValue();
            lay();
        });
        turning.start();
        setContentDescription(name.apply(chosen));
        return true;
    }

    @Override
    public boolean performClick() {
        Sounds.ok(getContext());
        return super.performClick();
    }

    @Override
    protected void onFocusChanged(boolean gained, int direction, android.graphics.Rect previous) {
        super.onFocusChanged(gained, direction, previous);
        if (gained) Sounds.move(getContext());
        if (!apps.isEmpty()) setContentDescription(name.apply(chosen));
        lay();
    }

    /** Puts every near app in its place, with its size and how much of it still shows; makes and reads them on the way. */
    private void lay() {
        int near = (int) GONE + 2;
        for (int i = 0; i < items.size(); i++) {
            float d = i - at, away = Math.abs(d);
            LinearLayout v = items.get(i);
            if (away >= GONE) {
                if (v != null) v.setVisibility(INVISIBLE);
                if (away < near) read(i);
                continue;
            }
            if (v == null) items.set(i, v = item(i));
            read(i);
            boolean on = i == chosen && isFocused();
            float show = 1 - away / GONE, middle = Math.max(0, 1 - away), scale = 1 + (isFocused() ? 0.28f : 0) * middle;
            v.setVisibility(VISIBLE);
            v.setTranslationY(Ui.px(STEP) * (d + (isFocused() ? Math.signum(d) * Math.min(1, away) * 0.12f : 0)));
            // Curved: gone sooner and more gently than a straight line.
            v.setAlpha((float) Math.pow(show, 1.6) * (isFocused() ? 1f : 0.85f));
            v.setScaleX(scale);
            v.setScaleY(scale);
            ((TextView) v.getChildAt(1)).setTypeface(on ? bold : plain);
        }
    }

    private LinearLayout item(int i) {
        Context c = getContext();
        LinearLayout v = new LinearLayout(c);
        v.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(c);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.addView(icon, new LinearLayout.LayoutParams(Ui.ipx(76), Ui.ipx(76)));
        TextView t = new TextView(c);
        t.setText(name.apply(i));
        t.setTypeface(plain);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.px(25));
        t.setTextColor(0xFFFFFFFF);
        t.setShadowLayer(Ui.px(8), 0, Ui.px(2), 0x80000000);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMarginStart(Ui.ipx(20));
        v.addView(t, lp);
        LayoutParams vp = new LayoutParams(Ui.ipx(300), Ui.ipx(90), Gravity.CENTER_VERTICAL | Gravity.START);
        addView(v, vp);
        // It grows from its icon's side, so the names stay in line and inside the screen.
        v.setPivotX(getResources().getConfiguration().getLayoutDirection() == LAYOUT_DIRECTION_RTL ? Ui.px(300) : 0);
        v.setPivotY(Ui.px(45));
        return v;
    }

    private void read(int i) {
        if (read[i]) return;
        read[i] = true;
        Context c = getContext();
        String pkg = apps.get(i);
        new Thread(() -> {
            Drawable large = Apps.largeIcon(c, pkg), d = large != null ? large : Apps.icon(c, pkg);
            main.post(() -> {
                if (items.get(i) == null) items.set(i, item(i));
                ((ImageView) items.get(i).getChildAt(0)).setImageDrawable(d);
                lay();
            });
        }, "app-icon").start();
    }
}
