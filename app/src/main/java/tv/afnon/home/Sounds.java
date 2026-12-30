package tv.afnon.home;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.SystemClock;

/**
 * A soft tap as the focus moves and a rounder one on OK, over whatever plays, without pausing it. Only for the remote's
 * own presses: a screen that opens or a reminder that takes the focus is silent.
 */
final class Sounds {
    private Sounds() {}

    private static final long PRESS_MS = 250, APART_MS = 45;
    private static SoundPool pool;
    private static int move, ok;
    private static long pressedAt = -PRESS_MS, playedAt;

    static boolean on(Context c) { return Prefs.of(c).getBoolean("sounds", true); }

    static void set(Context c, boolean on) { Prefs.of(c).edit().putBoolean("sounds", on).apply(); }

    /** A key of the remote went down; loads the sounds the first time. */
    static void pressed(Context c) {
        pressedAt = SystemClock.uptimeMillis();
        if (pool != null) return;
        pool = new SoundPool.Builder().setMaxStreams(2).setAudioAttributes(new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
        Context app = c.getApplicationContext();
        move = pool.load(app, R.raw.move, 1);
        ok = pool.load(app, R.raw.ok, 1);
    }

    static void move(Context c) { play(c, move); }

    static void ok(Context c) { play(c, ok); }

    private static void play(Context c, int sound) {
        long now = SystemClock.uptimeMillis();
        if (pool == null || now - pressedAt > PRESS_MS || now - playedAt < APART_MS || !on(c)) return;
        playedAt = now;
        pool.play(sound, 1f, 1f, 1, 0, 1f);
    }
}
