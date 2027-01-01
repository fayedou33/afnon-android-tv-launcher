package tv.afnon.home;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.os.Build;
import android.os.SystemClock;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TreeMap;

/** The last times this app closed, and why, as Android noted it, among the last times the TV started. Stays on the TV. */
final class Health {
    private Health() {}

    private static final int KEEP = 8;
    private static final long HOME_MS = 10_000;

    /** Called once per start of the TV ({@link StockHome#onServiceStart}). */
    static void started(Context c) {
        long at = System.currentTimeMillis() - SystemClock.elapsedRealtime();
        String[] was = Prefs.of(c).getString("tv_starts", "").split(",");
        StringBuilder out = new StringBuilder(String.valueOf(at));
        for (int i = 0; i < was.length && i < KEEP - 1; i++) {
            if (was[i].isEmpty()) continue;
            // The same start, seen twice: an update of the app.
            if (Math.abs(Long.parseLong(was[i]) - at) < 120_000) continue;
            out.append(',').append(was[i]);
        }
        Prefs.of(c).edit().putString("tv_starts", out.toString()).apply();
        // Starting again within a minute and a half of Home: it went down with it.
        long home = Prefs.of(c).getLong("home_at", 0);
        if (at - home > 0 && at - home < 90_000) off(c, home + 1);
    }

    /** Home was pressed (or opened): what goes wrong in the next seconds is told with it. */
    static void home(Context c) { Prefs.of(c).edit().putLong("home_at", System.currentTimeMillis()).apply(); }

    private static boolean afterHome(Context c, long at) {
        long since = at - Prefs.of(c).getLong("home_at", 0);
        return since >= 0 && since < HOME_MS;
    }

    /** The screen went off; kept only right after Home, which should never do that. */
    static void screenOff(Context c) {
        long now = System.currentTimeMillis();
        if (afterHome(c, now)) off(c, now);
    }

    private static void off(Context c, long now) {
        String was = Prefs.of(c).getString("off_after_home", "");
        String[] all = (now + (was.isEmpty() ? "" : "," + was)).split(",");
        // At once: the TV may be losing power.
        Prefs.of(c).edit().putString("off_after_home", String.join(",", java.util.Arrays.copyOf(all, Math.min(all.length, KEEP)))).commit();
    }

    static String[] list(Context c, Text t) {
        TreeMap<Long, String> all = new TreeMap<>(java.util.Collections.reverseOrder());
        for (String s : Prefs.of(c).getString("tv_starts", "").split(",")) if (!s.isEmpty()) all.put(Long.parseLong(s), t.tvStarted());
        for (String s : Prefs.of(c).getString("off_after_home", "").split(",")) if (!s.isEmpty()) all.put(Long.parseLong(s), t.offAfterHome());
        if (Build.VERSION.SDK_INT >= 30) {
            for (ApplicationExitInfo e : c.getSystemService(ActivityManager.class).getHistoricalProcessExitReasons(c.getPackageName(), 0, KEEP)) {
                String why = t.closed(e.getReason(), e.getStatus());
                all.put(e.getTimestamp(), why);
            }
        }
        SimpleDateFormat f = new SimpleDateFormat("dd/MM HH:mm", Locale.ROOT);
        java.util.List<String> out = new java.util.ArrayList<>();
        for (java.util.Map.Entry<Long, String> e : all.entrySet()) if (out.size() < KEEP) out.add(f.format(new Date(e.getKey())) + " · " + e.getValue());
        if (out.isEmpty()) out.add(t.healthNone());
        return out.toArray(new String[0]);
    }
}
