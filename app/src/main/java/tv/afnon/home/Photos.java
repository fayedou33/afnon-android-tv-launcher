package tv.afnon.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * The pictures behind Home and the screensaver: the user's own (sent from a phone, {@link PhotosActivity}) and, unless
 * it is turned off, free landscapes fetched once a day from picsum.photos (Unsplash photos, free to use, no account).
 * The bundled landscapes show only while there is neither.
 */
final class Photos {
    private Photos() {}

    /** Most of the user's own pictures kept on the TV, and the largest one accepted. */
    static final int MAX_OWN = 80, MAX_BYTES = 12 * 1024 * 1024;
    /** New landscapes a day, and how many are kept. */
    private static final int WEB_A_DAY = 8, WEB_KEEP = 24;
    private static final long DAY_MS = 24 * 3600_000L, RETRY_MS = 3600_000L;
    /** Landscapes picked by eye from picsum.photos' list: no people, no writing. */
    static final int[] WEB_IDS = {
        10, 11, 12, 13, 14, 15, 16, 17, 28, 29, 37, 46, 62, 93, 110, 112,
        116, 128, 141, 165, 176, 179, 184, 185, 191, 196, 198, 199, 206, 213, 215, 218,
        231, 235, 243, 247, 251, 255, 256, 261, 277, 287, 296, 323, 324, 327, 347, 350,
        353, 362, 368, 374, 381, 384, 385, 393, 502, 506, 507, 509, 511, 516, 518, 519,
        523, 542, 544, 547, 557, 558, 563, 564, 566, 568, 569, 573, 574, 575, 583, 599,
        702, 704, 715, 716, 717, 730, 733, 756, 767, 772, 774, 787, 794, 807, 813, 814,
        927, 931, 932, 933, 938, 941, 957, 961, 962, 966, 970, 973, 982, 984, 986, 987,
        988, 990, 993, 994, 1016, 1018, 1019, 1022, 1037, 1039, 1041, 1043, 1045, 1050, 1051,
        1056, 1057, 1061};

    private static boolean fetching;
    private static long lastTry;

    static File ownDir(Context c) { return dir(c, "photos"); }
    static File webDir(Context c) { return dir(c, "photos_web"); }

    private static File dir(Context c, String name) {
        File d = new File(c.getFilesDir(), name);
        d.mkdirs();
        return d;
    }

    private static List<File> jpgs(File dir) {
        File[] f = dir.listFiles((d, n) -> n.endsWith(".jpg"));
        List<File> out = f == null ? new ArrayList<>() : new ArrayList<>(Arrays.asList(f));
        Collections.sort(out);
        return out;
    }

    static List<File> own(Context c) { return jpgs(ownDir(c)); }

    static boolean web(Context c) { return Prefs.of(c).getBoolean("photos_web", true); }

    static void setWeb(Context c, boolean on) { Prefs.of(c).edit().putBoolean("photos_web", on).apply(); }

    /** What the slideshow goes through: file paths, or "asset:" names. */
    static List<String> all(Context c) {
        List<String> out = new ArrayList<>();
        for (File f : own(c)) out.add(f.getPath());
        if (web(c)) for (File f : jpgs(webDir(c))) out.add(f.getPath());
        if (out.isEmpty()) {
            try {
                String[] names = c.getAssets().list("photos");
                if (names != null) for (String n : names) if (n.endsWith(".jpg")) out.add("asset:photos/" + n);
            } catch (IOException ignored) {
                // No pictures: the ground stays plain.
            }
        }
        return out;
    }

    /** The picture no larger than needed for the screen; null if it can't be read. Off the main thread. */
    static Bitmap load(Context c, String path, int w, int h) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            decode(c, path, o);
            if (o.outWidth <= 0 || o.outHeight <= 0) return null;
            o.inSampleSize = 1;
            while (o.outWidth / (o.inSampleSize * 2) >= w && o.outHeight / (o.inSampleSize * 2) >= h) o.inSampleSize *= 2;
            o.inJustDecodeBounds = false;
            return decode(c, path, o);
        } catch (IOException | OutOfMemoryError e) {
            return null;
        }
    }

    private static Bitmap decode(Context c, String path, BitmapFactory.Options o) throws IOException {
        if (!path.startsWith("asset:")) return BitmapFactory.decodeFile(path, o);
        try (InputStream in = c.getAssets().open(path.substring(6))) {
            return BitmapFactory.decodeStream(in, null, o);
        }
    }

    /** Saves a picture whole or not at all: written beside, checked, then renamed. */
    static boolean save(File dir, String name, InputStream in, long length) {
        File part = new File(dir, name + ".part");
        try {
            long done = 0;
            try (OutputStream out = new FileOutputStream(part)) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((length < 0 || done < length)
                        && (n = in.read(buf, 0, length < 0 ? buf.length : (int) Math.min(buf.length, length - done))) > 0) {
                    done += n;
                    if (done > MAX_BYTES) throw new IOException("too large");
                    out.write(buf, 0, n);
                }
            }
            if (length >= 0 && done != length) throw new IOException("cut short");
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(part.getPath(), o);
            if (o.outWidth <= 0) throw new IOException("not a picture");
            if (part.renameTo(new File(dir, name))) return true;
        } catch (IOException ignored) {
            // Falls through to the clean-up.
        }
        part.delete();
        return false;
    }

    /**
     * Once a day, while Home is in front: a few new landscapes, and the oldest make room for them. Without internet it is
     * tried again an hour later and yesterday's stay. Sends nothing but the request for the picture.
     */
    static void refresh(Context context) {
        Context c = context.getApplicationContext();
        if (!web(c) || WEB_IDS.length == 0 || fetching) return;
        SharedPreferences p = Prefs.of(c);
        long now = System.currentTimeMillis(), last = p.getLong("photos_web_at", 0);
        // A TV whose clock was wrong may have saved a time still to come.
        if (last <= now && now - last < DAY_MS) return;
        if (lastTry != 0 && Math.abs(now - lastTry) < RETRY_MS) return;
        lastTry = now;
        fetching = true;
        new Thread(() -> {
            try {
                File dir = webDir(c);
                List<Integer> ids = new ArrayList<>();
                String have = Arrays.toString(dir.list());
                for (int id : WEB_IDS) if (!have.contains("_" + id + ".jpg")) ids.add(id);
                Collections.shuffle(ids, new Random());
                int got = 0;
                for (int id : ids) {
                    if (got == WEB_A_DAY || !web(c)) break;
                    if (!fetch(dir, id)) break;
                    got++;
                }
                if (got > 0) {
                    p.edit().putLong("photos_web_at", now).apply();
                    // Names start with the time they came, so the first are the oldest.
                    List<File> kept = jpgs(dir);
                    for (int i = 0; i < kept.size() - WEB_KEEP; i++) kept.get(i).delete();
                }
            } finally {
                fetching = false;
            }
        }, "afnon-photos").start();
    }

    private static boolean fetch(File dir, int id) {
        HttpURLConnection h = null;
        try {
            h = (HttpURLConnection) new URL("https://picsum.photos/id/" + id + "/1920/1080.jpg").openConnection();
            h.setConnectTimeout(15_000);
            h.setReadTimeout(30_000);
            if (h.getResponseCode() != 200) return false;
            try (InputStream in = h.getInputStream()) {
                return save(dir, System.currentTimeMillis() + "_" + id + ".jpg", in, h.getContentLengthLong());
            }
        } catch (IOException e) {
            return false;
        } finally {
            if (h != null) h.disconnect();
        }
    }
}
