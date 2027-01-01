package tv.afnon.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;

import java.util.Random;

/**
 * A cat after a mouse along the foot of Home, now and then, in one of three short stories. Two strips share it: the mouse may run
 * and hide behind the favourites (the back one), the cat is in front of them. Drawn as plain shapes, only while a story
 * plays; any key ends it. Settings → Image and display turns it off.
 */
final class Chase {
    /** The strip's top and height on the screen, and the ground in it (design px). */
    static final float TOP = 640, HEIGHT = 300, GROUND = 278;
    /** An icon's middle above the ground. */
    private static final float ICON = 83;
    /** From the last key to the first story, and from one to the next. */
    private static final long FIRST_MS = 15_000, NEXT_MS = 75_000;
    static final int HIDE = 0, TABLES_TURNED = 1, CHEESE = 2;

    private static final int CAT = 0xFFF2983A, CAT_DARK = 0xFFC8701E, CAT_LIGHT = 0xFFFFE6C4;
    private static final int MOUSE = 0xFFC3C8D2, MOUSE_DARK = 0xFF969DAB, PINK = 0xFFF49AA8, INK = 0xFF2B2320;

    final View back, front;
    private final Random random = new Random();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private int story = -1, last = -1;
    private boolean mirrored;
    private float spot;
    private long startedAt, endedAt;

    Chase(Context c) {
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        back = new Strip(c, true);
        front = new Strip(c, false);
    }

    static boolean on(Context c) { return Prefs.of(c).getBoolean("chase", true); }

    static void set(Context c, boolean on) { Prefs.of(c).edit().putBoolean("chase", on).apply(); }

    boolean playing() { return story >= 0; }

    /**
     * Every second from Home while nothing is open over it. quietMs: since the last key. icons: the favourites' logos, or null
     * when they are not on the screen.
     */
    void tick(long quietMs, Drawable[] icons) {
        long now = SystemClock.uptimeMillis();
        if (playing() || quietMs < FIRST_MS || (endedAt != 0 && now - endedAt < NEXT_MS)) return;
        int next = random.nextInt(3);
        if (next == last) next = (next + 1) % 3;
        play(next, random.nextBoolean(), icons);
    }

    void play(int which, boolean mirror, Drawable[] icons) {
        mirrored = mirror && which != CHEESE;
        if (which == HIDE && !findSpot(icons)) which = TABLES_TURNED;
        last = story = which;
        startedAt = SystemClock.uptimeMillis();
        back.setVisibility(View.VISIBLE);
        front.setVisibility(View.VISIBLE);
        redraw();
    }

    void stop() {
        if (!playing()) return;
        story = -1;
        endedAt = SystemClock.uptimeMillis();
        back.setVisibility(View.GONE);
        front.setVisibility(View.GONE);
    }

    private void redraw() {
        back.postInvalidateOnAnimation();
        front.postInvalidateOnAnimation();
    }

    /** The icon that hides a mouse best, well inside the screen; false if none does. */
    private boolean findSpot(Drawable[] icons) {
        float best = 0.72f;
        boolean found = false;
        for (int i = 0; icons != null && i < icons.length; i++) {
            if (!(icons[i] instanceof BitmapDrawable)) continue;
            float x = 186 + 272 * i, u = mirrored ? 1920 - x : x;
            if (u < 420 || u > 1500) continue;
            android.graphics.Bitmap b = ((BitmapDrawable) icons[i]).getBitmap();
            int w = b.getWidth(), h = b.getHeight(), in = 0, n = 0;
            for (int a = 0; a < 12; a++) for (int k = 0; k < 8; k++, n++) {
                if (b.getPixel(w / 4 + a * w / 24, h * 3 / 8 + k * h / 32) >>> 24 > 200) in++;
            }
            float covered = in / (float) n + random.nextFloat() * 0.1f;
            if (covered > best) {
                best = covered;
                spot = u;
                found = true;
            }
        }
        return found;
    }

    private final class Strip extends View {
        private final boolean behind;

        Strip(Context c, boolean behind) {
            super(c);
            this.behind = behind;
            setVisibility(GONE);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override
        protected void onDraw(Canvas k) {
            if (!playing()) return;
            float t = (SystemClock.uptimeMillis() - startedAt) / 1000f, s = Ui.px(1);
            k.save();
            k.scale(s, s);
            if (mirrored) k.scale(-1, 1, 960, 0);
            k.translate(0, GROUND);
            boolean more = story == HIDE ? hide(k, t, behind) : story == TABLES_TURNED ? turned(k, t, behind) : cheese(k, t, behind);
            k.restore();
            if (more) postInvalidateOnAnimation();
            else post(Chase.this::stop);
        }
    }

    // ---------------------------------------------------------------- the stories: false once over

    /** The mouse hides behind an icon; the cat looks everywhere but there. */
    private boolean hide(Canvas k, float t, boolean behind) {
        float h = spot, in = (h + 80) / 520, stand = h - 185, came = 0.7f + (stand + 160) / 560, b = Math.max(in, came) + 0.3f;
        float out = b + 3.5f, sees = b + 4f, runs = b + 4.4f;
        if (behind) {
            float up = ICON - 32;
            if (t < in) {
                float x = -80 + 520 * t, jump = clamp((t - in + 0.3f) / 0.3f);
                mouse(k, x, up * jump + 14 * (float) Math.sin(Math.PI * jump), 1, x / 60, true);
            } else if (t < out) {
                // Its head comes out on the far side while the cat looks the other way.
                float peek = ease((t - b - 1.1f) / 0.25f) * (1 - ease((t - b - 2f) / 0.15f));
                mouse(k, h + 78 * peek, up, 1, 0, false);
            } else {
                float d = t - out, x = h + 60 + 600 * d;
                mouse(k, x, up * (1 - clamp(d / 0.25f)), 1, x / 60, true);
            }
            return true;
        }
        if (t < 0.7f) return true;
        if (t < came) {
            float x = -160 + 560 * (t - 0.7f);
            catRuns(k, x, 0, 1, x / 150, 1);
        } else if (t < sees) {
            float d = t - b;
            int look = d < 1 || (d >= 2.1f && d < 3.1f) ? 1 : -1;
            catSits(k, stand, look, t, d >= 2.1f && d < 3.3f ? "?" : null, 0);
        } else if (t < runs) {
            catSits(k, stand, 1, t, "!", 26 * (float) Math.sin(Math.PI * clamp((t - sees) / 0.3f)));
        } else {
            float x = stand + 680 * (t - runs);
            catRuns(k, x, 0, 1, x / 150, 1);
            return x < 2100;
        }
        return true;
    }

    /** They cross the screen, and come back the other way round. */
    private boolean turned(Canvas k, float t, boolean behind) {
        if (behind) return true;
        float there = 4.6f;
        if (t < there) {
            float m = -80 + 600 * t, c = m - 330;
            mouse(k, m, 0, 1, m / 60, true);
            catRuns(k, c, 0, 1, c / 150, 1);
            return true;
        }
        float c = 2080 - 620 * (t - there - 0.5f), m = c + 300;
        catRuns(k, c, 0, -1, -c / 150, 1);
        mouse(k, m, 0, -1, -m / 60, true);
        return m > -120;
    }

    /** The cat creeps up on a mouse at its cheese, leaps, and is left with the cheese. */
    private boolean cheese(Canvas k, float t, boolean behind) {
        if (behind) return true;
        float at = 1470, crouch = 1090, came = (crouch + 160) / 330f, leap = came + 1.1f, lands = leap + 0.5f, runs = lands - 0.12f;
        boolean eaten = t > lands + 2.6f;
        if (!eaten) piece(k, at + 46);
        // The mouse was there first.
        if (t < runs) mouse(k, at, 2 * Math.abs((float) Math.sin(t * 14)), 1, 0, false);
        else {
            float x = at + 760 * (t - runs);
            if (x < 2050) mouse(k, x, 0, 1, x / 60, true);
        }
        if (t < came) {
            float x = -160 + 330 * t;
            catRuns(k, x, 0, 1, x / 150, 0.82f);
        } else if (t < leap) {
            catRuns(k, crouch + 5 * (float) Math.sin(t * 26), 0, 1, 0.1f, 0.66f);
        } else if (t < lands) {
            float d = (t - leap) / 0.5f;
            catRuns(k, crouch + (at - 40 - crouch) * d, 130 * (float) Math.sin(Math.PI * d), 1, 0.25f, 1);
        } else if (t < lands + 3.2f) {
            float d = t - lands;
            catSits(k, at - 40, 1, t, d < 1.2f ? "?" : null, d > 1.6f && d < 2.6f ? 3 * Math.abs((float) Math.sin(t * 12)) : 0);
        } else {
            float x = at - 40 + 430 * (t - lands - 3.2f);
            catRuns(k, x, 0, 1, x / 150, 1);
            return x < 2100;
        }
        return true;
    }

    private static float clamp(float v) { return Math.max(0, Math.min(1, v)); }

    private static float ease(float v) {
        v = clamp(v);
        return v * v * (3 - 2 * v);
    }

    // ---------------------------------------------------------------- the animals, feet at (x, up) above the ground, facing right

    private void begin(Canvas k, float x, float up, int way, float size, float wide) {
        fill.setColor(0x38000000);
        float s = Math.max(0.4f, 1 - up / 260);
        if (up < 200) k.drawOval(x - wide * s, -7, x + wide * s, 7, fill);
        k.save();
        k.translate(x, -up);
        k.scale(way * size, size);
    }

    private void stroke(Canvas k, int colour, float width) {
        line.setColor(colour);
        line.setStrokeWidth(width);
        k.drawPath(path, line);
    }

    private void oval(Canvas k, int colour, float x, float y, float rx, float ry) {
        fill.setColor(colour);
        k.drawOval(x - rx, y - ry, x + rx, y + ry, fill);
    }

    private void leg(Canvas k, int colour, float x, float y, float swing, float lift, float width) {
        path.rewind();
        path.moveTo(x, y);
        path.quadTo(x + swing * 0.2f + 6, y * 0.45f, x + swing, -width / 2 - lift);
        stroke(k, colour, width);
    }

    /** stride: how many gallops it has made; tall: 1 up, less when it creeps. */
    private void catRuns(Canvas k, float x, float up, int way, float stride, float tall) {
        begin(k, x, up, way, 1.12f, 74);
        k.scale(1, tall);
        double p = stride * 2 * Math.PI;
        float s = (float) Math.sin(p), bob = 7 * Math.abs(s);
        path.rewind();
        path.moveTo(-52, -66 - bob);
        path.quadTo(-96, -70 + 10 * s, -116, -106 + 12 * (float) Math.cos(p));
        stroke(k, CAT_DARK, 14);
        for (int i = 0; i < 4; i++) {
            boolean far = i % 2 == 0, fore = i >= 2;
            double a = p + (fore ? 2.6 : 0) + (far ? 0.7 : 0);
            leg(k, far ? CAT_DARK : CAT, fore ? 36 : -38, -46 - bob, 36 * (float) Math.sin(a), 15 * Math.max(0, (float) Math.cos(a)), 15);
        }
        oval(k, CAT, 0, -60 - bob, 58 + 5 * s, 27);
        oval(k, CAT_LIGHT, 4, -46 - bob, 38, 11);
        for (int i = -1; i < 2; i++) {
            path.rewind();
            path.moveTo(i * 20 - 6, -85 - bob);
            path.lineTo(i * 20 - 10, -70 - bob);
            stroke(k, CAT_DARK, 6);
        }
        catHead(k, 62, -90 - bob);
        k.restore();
    }

    private void catSits(Canvas k, float x, int way, float t, String says, float up) {
        begin(k, x, up, way, 1.12f, 52);
        float wag = (float) Math.sin(t * 5);
        path.rewind();
        path.moveTo(-26, -12);
        path.quadTo(-70, -8, -76 + 8 * wag, -44 - 6 * wag);
        stroke(k, CAT_DARK, 14);
        oval(k, CAT, -6, -40, 38, 40);
        oval(k, CAT_LIGHT, 10, -44, 19, 30);
        leg(k, CAT, 12, -40, 2, 0, 15);
        leg(k, CAT, 26, -40, 2, 0, 15);
        catHead(k, 12, -102);
        k.restore();
        if (says == null) return;
        fill.setColor(0xFFFFFFFF);
        fill.setTextSize(64);
        fill.setFakeBoldText(true);
        fill.setTextAlign(Paint.Align.CENTER);
        k.save();
        // The mark reads the right way in a mirrored story too.
        k.translate(x + 64 * way, -150 - up);
        if (mirrored) k.scale(-1, 1);
        k.drawText(says, 0, 0, fill);
        k.restore();
    }

    private void catHead(Canvas k, float x, float y) {
        for (int i = 0; i < 2; i++) {
            float e = x - 16 + i * 26;
            path.rewind();
            path.moveTo(e - 12, y - 16);
            path.lineTo(e - 3, y - 46);
            path.lineTo(e + 14, y - 20);
            path.close();
            fill.setColor(i == 0 ? CAT_DARK : CAT);
            k.drawPath(path, fill);
        }
        oval(k, CAT, x, y, 32, 28);
        oval(k, CAT_LIGHT, x + 17, y + 10, 16, 12);
        oval(k, 0xFFFFFFFF, x + 2, y - 5, 7.5f, 8.5f);
        oval(k, 0xFFFFFFFF, x + 21, y - 5, 7, 8.5f);
        oval(k, INK, x + 5, y - 4, 4, 5.5f);
        oval(k, INK, x + 23, y - 4, 4, 5.5f);
        oval(k, PINK, x + 24, y + 5, 4.5f, 3.2f);
        path.rewind();
        path.moveTo(x + 14, y + 12);
        path.quadTo(x + 19, y + 17, x + 24, y + 11);
        path.moveTo(x + 6, y + 7);
        path.lineTo(x - 14, y + 4);
        path.moveTo(x + 6, y + 12);
        path.lineTo(x - 13, y + 14);
        stroke(k, INK, 2);
    }

    private void mouse(Canvas k, float x, float up, int way, float stride, boolean runs) {
        if (up > 45) {
            // Behind an icon: no shadow on the ground.
            k.save();
            k.translate(x, -up);
            k.scale(way * 1.25f, 1.25f);
        } else begin(k, x, up, way, 1.25f, 40);
        double p = stride * 2 * Math.PI;
        float s = (float) Math.sin(p);
        path.rewind();
        path.moveTo(-28, -14);
        path.cubicTo(-46, -8 + 6 * s, -52, -26 - 6 * s, -74, -20 + 8 * s);
        stroke(k, PINK, 4);
        for (int i = 0; i < 4; i++) {
            double a = p + i * 1.7;
            leg(k, MOUSE_DARK, i < 2 ? -16 : 14, -12, runs ? 11 * (float) Math.sin(a) : 2, runs ? 4 * Math.max(0, (float) Math.cos(a)) : 0, 6);
        }
        oval(k, MOUSE, -2, -21, 31, 17);
        path.rewind();
        path.moveTo(12, -38);
        path.quadTo(34, -38, 46, -22);
        path.quadTo(36, -10, 14, -9);
        path.close();
        fill.setColor(MOUSE);
        k.drawPath(path, fill);
        oval(k, MOUSE_DARK, 10, -42, 12, 12);
        oval(k, PINK, 11, -41, 7, 7);
        oval(k, INK, 29, -27, 3.4f, 4);
        oval(k, 0xFFFFFFFF, 30, -28.5f, 1.2f, 1.2f);
        oval(k, PINK, 46, -22, 4, 3.5f);
        k.restore();
    }

    private void piece(Canvas k, float x) {
        path.rewind();
        path.moveTo(x, 0);
        path.lineTo(x + 62, 0);
        path.lineTo(x + 62, -42);
        path.close();
        fill.setColor(0xFFFFD34D);
        k.drawPath(path, fill);
        oval(k, 0xFFE0A92E, x + 46, -12, 6, 5);
        oval(k, 0xFFE0A92E, x + 52, -27, 4, 4);
    }
}
