package tv.afnon.home;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.SystemClock;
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
            if (p.equals(c.getPackageName()) || p.contains("settings") || p.contains("setupwraith") || p.contains("provision")) continue;
            out.add(p + "/" + r.activityInfo.name);
        }
        return out;
    }
}
