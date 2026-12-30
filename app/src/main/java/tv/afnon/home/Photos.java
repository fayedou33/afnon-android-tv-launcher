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
 * Thirty landscapes come with the app.
 */
final class Photos {
    private Photos() {}

    /** Most of the user's own pictures kept on the TV, and the largest one accepted. */
    static final int MAX_OWN = 80, MAX_BYTES = 12 * 1024 * 1024;
    /** The largest video accepted, and what must stay free on the TV after it. */
    static final long MAX_VIDEO = 250L * 1024 * 1024, KEEP_FREE = 500L * 1024 * 1024;
    /** New landscapes a day, and how many are kept. */
    private static final int WEB_A_DAY = 12, WEB_KEEP = 36;
    private static final long DAY_MS = 24 * 3600_000L, RETRY_MS = 3600_000L;
    /** Landscapes picked by eye from picsum.photos' list: true colours (no sepia, no black and white), no people, no writing. */
    static final int[] WEB_IDS = {
        13, 15, 16, 17, 28, 29, 46, 93, 128, 191, 199, 206, 213,
        218, 231, 235, 256, 287, 296, 323, 324, 327, 350, 353, 374, 381, 384, 385, 502,
        507, 509, 519, 542, 558, 563, 566, 573, 574, 575, 599, 702, 704, 715, 716, 717,
        730, 733, 756, 772, 774, 787, 813, 927, 931, 932, 933, 938, 941, 961, 962, 970,
        973, 986, 988, 1018, 1019, 1022, 1039, 1041, 1043, 1045, 1050, 1051, 1056, 1057};

    private static boolean fetching;
    private static long lastTry;

    static File ownDir(Context c) { return dir(c, "photos"); }
    static File webDir(Context c) { return dir(c, "photos_web"); }

    private static File dir(Context c, String name) {
        File d = new File(c.getFilesDir(), name);
        d.mkdirs();
        return d;
    }

    static boolean video(String path) { return path.endsWith(".mp4"); }

    private static List<File> jpgs(File dir) {
        File[] f = dir.listFiles((d, n) -> n.endsWith(".jpg") || video(n));
        List<File> out = f == null ? new ArrayList<>() : new ArrayList<>(Arrays.asList(f));
        Collections.sort(out);
        return out;
    }

    static List<File> own(Context c) { return jpgs(ownDir(c)); }

    static boolean web(Context c) { return Prefs.of(c).getBoolean("photos_web", true); }

    /** Whether the pictures move slowly while they are up; off for a TV that finds it heavy. */
    static boolean moving(Context c) { return Prefs.of(c).getBoolean("photos_move", true); }

    static void setMoving(Context c, boolean on) { Prefs.of(c).edit().putBoolean("photos_move", on).apply(); }

    static void setWeb(Context c, boolean on) { Prefs.of(c).edit().putBoolean("photos_web", on).apply(); }

    /** Whether a fetched picture is still on the list; one taken off it is no longer shown, and goes at the next fetch. */
    private static boolean listed(File f) {
        for (int id : WEB_IDS) if (f.getName().endsWith("_" + id + ".jpg")) return true;
        return false;
    }

    /** What the slideshow goes through: file paths, or "asset:" names. */
    static List<String> all(Context c) {
        List<String> out = new ArrayList<>();
        for (File f : own(c)) out.add(f.getPath());
        if (web(c)) for (File f : jpgs(webDir(c))) if (listed(f)) out.add(f.getPath());
        // The bundled landscapes join the fetched ones; without either, or anyone's own, they are all there is.
        if (web(c) || out.isEmpty()) for (String n : bundled(c)) out.add("asset:photos/" + n);
        return out;
    }

    private static List<String> bundled(Context c) {
        List<String> out = new ArrayList<>();
        try {
            String[] names = c.getAssets().list("photos");
            if (names != null) for (String n : names) if (n.endsWith(".jpg")) out.add(n);
        } catch (IOException ignored) {
            // No pictures: the ground stays plain.
        }
        return out;
    }

    /** What is still to be shown before any picture comes again, in no order; and the last one shown. */
    private static final List<String> bag = new ArrayList<>();
    private static String shown = "";
    private static int played, sincePlayed = 1;
    /** Videos this TV could not play: passed over until the app starts again. */
    private static final List<String> broken = new ArrayList<>();

    static synchronized void cannotPlay(String path) { broken.add(path); }

    /** The next picture: each once, at random, before any is seen again. Null if there is none. */
    static synchronized String next(Context c) {
        List<String> all = all(c);
        all.removeAll(broken);
        bag.retainAll(all);
        if (bag.isEmpty()) {
            bag.addAll(all);
            if (bag.size() > 1) bag.remove(shown);
            Collections.shuffle(bag);
        }
        if (bag.isEmpty()) return null;
        shown = bag.remove(bag.size() - 1);
        // One's own videos come every other time, however many pictures there are.
        if (!video(shown) && sincePlayed++ > 0) {
            List<String> videos = new ArrayList<>();
            for (String p : all) if (video(p)) videos.add(p);
            if (!videos.isEmpty()) {
                bag.add(0, shown);
                shown = videos.get(played++ % videos.size());
                bag.remove(shown);
            }
        }
        if (video(shown)) sincePlayed = 0;
        return shown;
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
        boolean video = video(name);
        long most = video ? MAX_VIDEO : MAX_BYTES;
        File part = new File(dir, name + ".part");
        try {
            long done = 0;
            try (OutputStream out = new FileOutputStream(part)) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((length < 0 || done < length)
                        && (n = in.read(buf, 0, length < 0 ? buf.length : (int) Math.min(buf.length, length - done))) > 0) {
                    done += n;
                    if (done > most) throw new IOException("too large");
                    out.write(buf, 0, n);
                }
            }
            if (length >= 0 && done != length) throw new IOException("cut short");
            if (video) {
                // MP4 and iPhone's MOV both begin with their size and "ftyp".
                byte[] head = new byte[8];
                try (java.io.DataInputStream first = new java.io.DataInputStream(new java.io.FileInputStream(part))) { first.readFully(head); }
                if (!"ftyp".equals(new String(head, 4, 4, java.nio.charset.StandardCharsets.US_ASCII))) throw new IOException("not a video");
            } else {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(part.getPath(), o);
                if (o.outWidth <= 0) throw new IOException("not a picture");
            }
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
                for (File f : jpgs(dir)) if (!listed(f)) f.delete();
                List<Integer> ids = new ArrayList<>();
                String have = Arrays.toString(dir.list());
                List<String> here = bundled(c);
                for (int id : WEB_IDS) if (!have.contains("_" + id + ".jpg") && !here.contains(id + ".jpg")) ids.add(id);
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
