package tv.afnon.home;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;

import java.util.HashSet;
import java.util.Set;

/**
 * On a TV whose own home screen keeps the Home button whatever the setting says: as that screen comes to the front,
 * this Home opens over it. Only the other launchers' home screen itself counts, so their search, profiles and settings
 * still open. Settings → Device turns it off, which gives the TV's own home back.
 */
final class StockHome {
    private StockHome() {}

    private static final long LIST_MS = 60_000, AGAIN_MS = 1500;
    /** Every other home screen on the TV, as package/class. */
    private static Set<String> homes = new HashSet<>();
    private static long listedAt = -LIST_MS, openedAt = -AGAIN_MS;

    static boolean on(Context c) { return Prefs.of(c).getBoolean("over_stock_home", true); }

    static void set(Context c, boolean on) { Prefs.of(c).edit().putBoolean("over_stock_home", on).apply(); }

    static void onWindowChanged(Context c, AccessibilityEvent e) {
        if (e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || e.getPackageName() == null || e.getClassName() == null) return;
        if (c.getPackageName().contentEquals(e.getPackageName()) || !on(c)) return;
        long now = SystemClock.elapsedRealtime();
        if (now - listedAt >= LIST_MS) {
            homes = homes(c);
            listedAt = now;
        }
        if (!homes.contains(e.getPackageName() + "/" + e.getClassName())) return;
        // Once at a time: a TV that insists is not fought over and over.
        if (now - openedAt < AGAIN_MS) return;
        openedAt = now;
        open(c);
    }

    private static boolean setUp(Context c) {
        return Settings.Global.getInt(c.getContentResolver(), Settings.Global.DEVICE_PROVISIONED, 0) == 1;
    }

    /**
     * Once after each start of the TV and each update (which closes this app): if Home is not this app's, it opens by
     * itself, instead of whatever the TV shows. Any other restart of the service leaves the screen alone.
     */
    static void onServiceStart(Context c) {
        String now;
        try {
            now = Settings.Global.getInt(c.getContentResolver(), Settings.Global.BOOT_COUNT, 0) + "/"
                    + c.getPackageManager().getPackageInfo(c.getPackageName(), 0).lastUpdateTime;
        } catch (PackageManager.NameNotFoundException e) {
            return;
        }
        if (now.equals(Prefs.of(c).getString("home_opened_for", null))) return;
        Prefs.of(c).edit().putString("home_opened_for", now).apply();
        Health.started(c);
        if (!on(c) || !setUp(c)) return;
        ResolveInfo home = c.getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
        if (home != null && c.getPackageName().equals(home.activityInfo.packageName)) return;
        new Handler(Looper.getMainLooper()).postDelayed(() -> open(c), 1500);
    }

    private static void open(Context c) {
        try {
            c.startActivity(new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
        } catch (RuntimeException ignored) {
            // Refused by this firmware: the TV's own home stays.
        }
    }

    static Set<String> homes(Context c) {
        Set<String> out = new HashSet<>();
        for (ResolveInfo r : c.getPackageManager().queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)) {
            String p = r.activityInfo.packageName;
            // Android's stand-in while the TV starts, and the first setup, are not home screens to cover.
            if (p.equals(c.getPackageName()) || p.contains("settings") || p.contains("provision")) continue;
            // Except Google TV's RecoveryActivity: with the stock launcher off it takes Home, and shows only black.
            if (p.contains("setupwraith") && !(r.activityInfo.name.endsWith(".RecoveryActivity") && setUp(c))) continue;
            out.add(p + "/" + r.activityInfo.name);
        }
        return out;
    }
}
