package tv.afnon.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.widget.FrameLayout;

/**
 * A focusable surface: app tiles, pill buttons and the arch's foot button.
 *
 * <p>The view is larger than the design rect by {@link #REACH} on every side, room for it to grow. Place it with
 * REACH subtracted from x and y and added twice to w and h. At rest: see-through ({@link Ui#GLASS}). Focused: white, scaled up,
 * its content in {@link Ui#ON_FOCUS}.
 */
class FocusTile extends FrameLayout {
    static final float REACH = Tokens.FOCUS_RING_OFFSET + Tokens.FOCUS_RING_WIDTH;

    interface Look {
        /** Recolour the tile's content for the focused or resting state. */
        void apply(boolean focused);
    }

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final float radius;
    private int restFill;
    private int restBorder;
    private float restBorderWidth;
    private Look look;
    private boolean bare;
    private float focusScale = Tokens.FOCUS_SCALE;

    FocusTile(Context c, float radiusDesignPx) {
        super(c);
        radius = Ui.px(radiusDesignPx);
        int reach = Ui.ipx(REACH);
        setPadding(reach, reach, reach, reach);
        setWillNotDraw(false);
        setFocusable(true);
        setClickable(true);
        setClipChildren(false);
        setSoundEffectsEnabled(false);   // Sounds has its own
        border.setStyle(Paint.Style.STROKE);
        setRest(Ui.GLASS, 0, 0);
    }

    /** Resting fill (0 for none) and border (width 0 for none). */
    FocusTile setRest(int fillColor, int borderColor, float borderWidthDesignPx) {
        restFill = fillColor;
        restBorder = borderColor;
        restBorderWidth = Ui.px(borderWidthDesignPx);
        invalidate();
        return this;
    }

    /** The "All apps" tile: a dashed border instead of a fill. */
    FocusTile setDashed() {
        border.setPathEffect(new DashPathEffect(new float[] {Ui.px(8), Ui.px(6)}, 0));
        return this;
    }

    /** Nothing drawn round the content, focused or not: it only grows (Home, straight on the picture). */
    FocusTile setBare() {
        bare = true;
        return this;
    }

    /** Rows scale less than tiles (tokens.json focus.scale-row, 1.04). */
    FocusTile setFocusScale(float s) {
        focusScale = s;
        return this;
    }

    FocusTile setLook(Look l) {
        look = l;
        l.apply(isFocused());
        return this;
    }

    @Override
    protected void onFocusChanged(boolean gained, int direction, android.graphics.Rect previous) {
        super.onFocusChanged(gained, direction, previous);
        if (gained) Sounds.move(getContext());
        float s = gained ? focusScale : 1f;
        animate().scaleX(s).scaleY(s).setDuration(Tokens.DUR_FOCUS_MS).setInterpolator(Ui.EASE).start();
        if (look != null) look.apply(gained);
        invalidate();
    }

    @Override
    public boolean performClick() {
        Sounds.ok(getContext());
        return super.performClick();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (bare) return;
        float reach = Ui.px(REACH);
        box.set(reach, reach, getWidth() - reach, getHeight() - reach);
        boolean focused = isFocused();
        int f = focused ? Ui.GLASS_FOCUS : restFill;
        if (f != 0) {
            fill.setColor(f);
            c.drawRoundRect(box, radius, radius, fill);
        }
        if (!focused && restBorderWidth > 0) {
            border.setColor(restBorder);
            border.setStrokeWidth(restBorderWidth);
            float h = restBorderWidth / 2;
            box.inset(h, h);
            c.drawRoundRect(box, radius - h, radius - h, border);
            box.inset(-h, -h);
        }
    }
}
