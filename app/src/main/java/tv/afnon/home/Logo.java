package tv.afnon.home;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.LruCache;

import java.util.ArrayDeque;

/**
 * An app's logo without the square it comes on, straight on the picture: the plain colour round it is taken off, from the
 * outside in, so what the logo encloses stays (YouTube's white arrow). An icon that is a picture to its edges has nothing
 * to take off: its edges melt instead. Drawn once per app and kept.
 */
final class Logo {
    private Logo() {}

    private static final int SIZE = 256, EDGE = 12;
    /** How far a colour may be from the square's own and still be it, and the least a logo differs from it. */
    private static final int SAME = 30, OTHER = 110;
    private static final LruCache<String, Drawable> kept = new LruCache<>(60);

    /** Already drawn, or null. */
    static Drawable ready(Context c, String pkg) { return kept.get(key(c, pkg)); }

    /** Off the main thread: a few tens of milliseconds the first time. Null if the app has no icon. */
    static Drawable of(Context c, String pkg) {
        String key = key(c, pkg);
        Drawable d = kept.get(key);
        if (d != null) return d;
        Drawable icon = Apps.largeIcon(c, pkg);
        if (icon == null) icon = Apps.icon(c, pkg);
        if (icon == null) return null;
        Bitmap b;
        try {
            b = cut(icon);
        } catch (RuntimeException | OutOfMemoryError e) {
            return icon;
        }
        d = new BitmapDrawable(c.getResources(), b);
        kept.put(key, d);
        return d;
    }

    private static String key(Context c, String pkg) {
        try {
            return pkg + "/" + c.getPackageManager().getPackageInfo(pkg, 0).lastUpdateTime;
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    static Bitmap cut(Drawable icon) {
        icon = icon.mutate();
        if (icon instanceof AdaptiveIconDrawable) {
            // The square is a layer of its own, except when the logo is on it.
            Drawable front = ((AdaptiveIconDrawable) icon).getForeground();
            if (front != null) {
                int[] p = pixels(front, true);
                int seen = count(p);
                if (seen > p.length / 50 && seen < p.length * 9 / 10) return finish(p, plate(p));
            }
            // Without the mask's rounded corners, which are not the app's.
            Bitmap b = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
            Canvas k = new Canvas(b);
            Drawable back = ((AdaptiveIconDrawable) icon).getBackground();
            if (back != null) draw(back, k, true);
            if (front != null) draw(front, k, true);
            int[] p = new int[SIZE * SIZE];
            b.getPixels(p, 0, SIZE, 0, 0, SIZE, SIZE);
            b.recycle();
            return finish(p, plate(p));
        }
        int[] p = pixels(icon, false);
        return finish(p, plate(p));
    }

    /** An adaptive layer is half as large again as what shows of it. */
    private static void draw(Drawable d, Canvas k, boolean layer) {
        int m = layer ? SIZE / 4 : 0;
        int w = d.getIntrinsicWidth(), h = d.getIntrinsicHeight(), dx = 0, dy = 0;
        if (!layer && w > 0 && h > 0 && w != h) {
            if (w > h) dy = (SIZE - SIZE * h / w) / 2;
            else dx = (SIZE - SIZE * w / h) / 2;
        }
        Rect was = d.copyBounds();
        d.setBounds(dx - m, dy - m, SIZE - dx + m, SIZE - dy + m);
        d.draw(k);
        d.setBounds(was);
    }

    private static int[] pixels(Drawable d, boolean layer) {
        Bitmap b = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        draw(d, new Canvas(b), layer);
        int[] p = new int[SIZE * SIZE];
        b.getPixels(p, 0, SIZE, 0, 0, SIZE, SIZE);
        b.recycle();
        return p;
    }

    private static int count(int[] p) {
        int n = 0;
        for (int v : p) if (v >>> 24 > 40) n++;
        return n;
    }

    private static int far(int a, int b) {
        return Math.max(Math.abs((a >> 16 & 255) - (b >> 16 & 255)),
            Math.max(Math.abs((a >> 8 & 255) - (b >> 8 & 255)), Math.abs((a & 255) - (b & 255))));
    }

    /** The pixel a little inside the icon's outline on each row and column, from all four sides; -1 where there is none. */
    private static int[] outline(int[] p) {
        int[] out = new int[SIZE * 4];
        for (int side = 0; side < 4; side++) {
            for (int i = 0; i < SIZE; i++) {
                int at = -1;
                for (int j = 0; j < SIZE; j++) {
                    int q = spot(side, i, j);
                    if (p[q] >>> 24 < 200) continue;
                    int in = Math.min(SIZE - 1, j + 4);
                    at = p[spot(side, i, in)] >>> 24 >= 200 ? spot(side, i, in) : q;
                    break;
                }
                out[side * SIZE + i] = at;
            }
        }
        return out;
    }

    private static int spot(int side, int i, int j) {
        switch (side) {
            case 0: return i * SIZE + j;
            case 1: return i * SIZE + SIZE - 1 - j;
            case 2: return j * SIZE + i;
            default: return (SIZE - 1 - j) * SIZE + i;
        }
    }

    /**
     * Takes the square off {@code p} when there is one: an outline of one colour, enclosing something else. True when {@code p}
     * is then a logo on its own (also when it always was), false for a picture to its edges.
     */
    private static boolean plate(int[] p) {
        int[] line = outline(p);
        int n = 0;
        int[] r = new int[line.length], g = new int[line.length], b = new int[line.length];
        for (int q : line) {
            if (q < 0) continue;
            r[n] = p[q] >> 16 & 255;
            g[n] = p[q] >> 8 & 255;
            b[n++] = p[q] & 255;
        }
        if (n == 0) return true;
        java.util.Arrays.sort(r, 0, n);
        java.util.Arrays.sort(g, 0, n);
        java.util.Arrays.sort(b, 0, n);
        int colour = 0xFF000000 | r[n / 2] << 16 | g[n / 2] << 8 | b[n / 2], same = 0;
        for (int q : line) if (q >= 0 && far(p[q], colour) <= SAME) same++;
        int seen = count(p);
        // A round one is the logo's own shape, not a square to take off.
        if (!square(p, seen)) return true;
        if (same < n * 0.85f) return seen < p.length * 7 / 10;

        boolean[] off = new boolean[p.length];
        ArrayDeque<Integer> next = new ArrayDeque<>();
        for (int i = 0; i < SIZE; i++) for (int side = 0; side < 4; side++) take(p, off, next, spot(side, i, 0), colour);
        // The rim of a rounded square is a mix of its colour and nothing: gone with it, from the line inside.
        for (int q : line) if (q >= 0) take(p, off, next, q, colour);
        while (!next.isEmpty()) {
            int q = next.poll(), x = q % SIZE;
            if (x > 0) take(p, off, next, q - 1, colour);
            if (x < SIZE - 1) take(p, off, next, q + 1, colour);
            if (q >= SIZE) take(p, off, next, q - SIZE, colour);
            if (q < p.length - SIZE) take(p, off, next, q + SIZE, colour);
        }
        int left = 0;
        for (int i = 0; i < p.length; i++) if (!off[i] && p[i] >>> 24 > 40) left++;
        // One plain shape, or next to nothing in it: the square was the logo.
        if (left < p.length / 60) return seen < p.length * 7 / 10;
        int[] was = p.clone();
        for (int i = 0; i < p.length; i++) {
            if (off[i]) p[i] = 0;
            else if (by(off, i)) p[i] = unmix(was, i, colour);
        }
        return true;
    }

    /** Whether what shows fills its own box nearly to the corners, rounded or not. */
    private static boolean square(int[] p, int seen) {
        int l = SIZE, t = SIZE, r = 0, b = 0;
        for (int i = 0; i < p.length; i++) {
            if (p[i] >>> 24 <= 40) continue;
            l = Math.min(l, i % SIZE);
            r = Math.max(r, i % SIZE);
            t = Math.min(t, i / SIZE);
            b = Math.max(b, i / SIZE);
        }
        return seen > 0.87f * (r - l + 1) * (b - t + 1);
    }

    private static void take(int[] p, boolean[] off, ArrayDeque<Integer> next, int q, int colour) {
        if (off[q] || (p[q] >>> 24 > 200 && far(p[q], colour) > SAME) || (p[q] >>> 24 > 40 && p[q] >>> 24 <= 200 && far(p[q], colour) > OTHER)) return;
        off[q] = true;
        next.add(q);
    }

    /** Within two pixels of what was taken off. */
    private static boolean by(boolean[] off, int i) {
        int x = i % SIZE, y = i / SIZE;
        for (int b = Math.max(0, y - 2); b <= Math.min(SIZE - 1, y + 2); b++)
            for (int a = Math.max(0, x - 2); a <= Math.min(SIZE - 1, x + 2); a++) if (off[b * SIZE + a]) return true;
        return false;
    }

    /** A soft edge was mixed with the square's colour: that share of it becomes clear. */
    private static int unmix(int[] p, int i, int colour) {
        int v = p[i], x = i % SIZE, y = i / SIZE, most = OTHER;
        // The logo's own colour is the furthest one close by.
        for (int b = Math.max(0, y - 3); b <= Math.min(SIZE - 1, y + 3); b++)
            for (int a = Math.max(0, x - 3); a <= Math.min(SIZE - 1, x + 3); a++)
                if (p[b * SIZE + a] >>> 24 > 200) most = Math.max(most, far(p[b * SIZE + a], colour));
        float a = Math.min(1f, far(v, colour) / (float) most);
        if (a >= 1f) return v;
        int out = Math.round((v >>> 24) * a) << 24;
        for (int s = 0; s <= 16; s += 8) {
            float c = ((v >> s & 255) - (1 - a) * (colour >> s & 255)) / Math.max(a, 0.05f);
            out |= Math.max(0, Math.min(255, Math.round(c))) << s;
        }
        return out;
    }

    /** How much of a picture shows at x, y: all of it in the middle, less and less towards its edges and rounder corners. */
    private static float melt(int x, int y, int l, int t, int r, int b) {
        float soft = 0.2f * Math.min(r - l, b - t), round = 1.6f * soft;
        float dx = Math.max(0, round - Math.min(x - l, r - x)), dy = Math.max(0, round - Math.min(y - t, b - y));
        float k = Math.max(0, Math.min(1, (round - (float) Math.hypot(dx, dy)) / soft));
        return k * k * (3 - 2 * k);
    }

    /** As large as the icon's place allows, with a soft edge behind it that keeps it visible on a bright picture. */
    private static Bitmap finish(int[] p, boolean logo) {
        int l = SIZE, t = SIZE, r = -1, b = -1, grey = 0, n = 0;
        long light = 0;
        for (int i = 0; i < p.length; i++) {
            if (p[i] >>> 24 <= 40) continue;
            int x = i % SIZE, y = i / SIZE;
            l = Math.min(l, x);
            r = Math.max(r, x);
            t = Math.min(t, y);
            b = Math.max(b, y);
            int hi = Math.max(p[i] >> 16 & 255, Math.max(p[i] >> 8 & 255, p[i] & 255));
            if (hi - Math.min(p[i] >> 16 & 255, Math.min(p[i] >> 8 & 255, p[i] & 255)) < 30) grey++;
            light += hi;
            n++;
        }
        Bitmap out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        if (r < l) return out;
        // A black sign on a white square would be lost on a dark picture: it is shown in white.
        if (logo && grey > n * 0.95f && light / n < 70) for (int i = 0; i < p.length; i++) p[i] |= 0xFFFFFF;
        if (!logo) for (int i = 0; i < p.length; i++) p[i] = Math.round((p[i] >>> 24) * melt(i % SIZE, i / SIZE, l, t, r, b)) << 24 | p[i] & 0xFFFFFF;
        Bitmap in = Bitmap.createBitmap(p, SIZE, SIZE, Bitmap.Config.ARGB_8888);
        Canvas k = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        float w = r - l + 1, h = b - t + 1, room = SIZE - 2 * EDGE, s = Math.min(room / w, room / h);
        RectF to = new RectF((SIZE - w * s) / 2, (SIZE - h * s) / 2, (SIZE + w * s) / 2, (SIZE + h * s) / 2);
        Rect from = new Rect(l, t, r + 1, b + 1);
        if (logo) {
            Bitmap shape = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ALPHA_8);
            new Canvas(shape).drawBitmap(in, from, to, paint);
            Paint soft = new Paint(Paint.ANTI_ALIAS_FLAG);
            soft.setColor(0x80000000);
            soft.setMaskFilter(new BlurMaskFilter(8, BlurMaskFilter.Blur.NORMAL));
            k.drawBitmap(shape, 0, 2, soft);
            k.drawBitmap(in, from, to, paint);
            shape.recycle();
        } else {
            k.drawBitmap(in, from, to, paint);
        }
        in.recycle();
        return out;
    }
}
