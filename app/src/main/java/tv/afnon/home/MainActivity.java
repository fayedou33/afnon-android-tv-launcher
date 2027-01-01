package tv.afnon.home;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.icu.util.IslamicCalendar;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.text.style.RelativeSizeSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.batoulapps.adhan.CalculationMethod;
import com.batoulapps.adhan.Coordinates;
import com.batoulapps.adhan.Madhab;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Afnon Home: the mihrab arch on the start side, the courtyard (clock, prayer strip, apps) beside it. */
public class MainActivity extends Screen {

    // Focus nodes, in the order of design/FocusMap.dc.html. FAV is the favourites row as a whole: its tiles are
    // favTiles, one per favourite (four to six), all in view at once.
    // Section labels sit 10px above the design (478 / 722) so the focus ring and 1.06 scale never touch them.
    private static final int LABEL_ABOVE_FAV = 468, LABEL_ABOVE_MORE = 712;

    /** The row of small buttons under the favourites, start to end; it shows only while one of them is focused. */
    private static final int ALL = 0, TODAY = 1, RADIO = 2, INPUTS = 3, PHOTOS = 4, SETTINGS = 5, NODES = 6;
    /** The five prayers shown (sunrise is on the day's own screen). */
    private static final int[] PRAYERS = {PrayerDay.FAJR, PrayerDay.DHUHR, PrayerDay.ASR, PrayerDay.MAGHRIB, PrayerDay.ISHA};
    /** Left alone this long, Home shows only the picture and the time; any key brings the rest back. */
    private static final long IDLE_MS = 3 * 60_000L;

    private final View[] nodes = new View[NODES];
    private final TextView[] prayerName = new TextView[5], prayerTime = new TextView[5];
    private final String[] nodeLabel = new String[NODES];

    private TextView clock, date, prayerLine, toolLabel;
    private LinearLayout prayers, tools;
    private boolean idle;
    private long lastKey;
    private PrayerDay day;
    private long lastMinute = -1;
    /** The favourites row: its tiles and app names, and the last focused tile. */
    private final List<FocusTile> favTiles = new ArrayList<>();
    private int lastFav;
    /** Every app, turning beside the favourites. */
    private AppWheel wheel;
    /** The cat and the mouse along the foot of the screen. */
    private Chase chase;
    /** The Wi-Fi at the top: its icon, faint without a network, and its name while it is focused. */
    private FocusTile wifi;
    private Icon wifiIcon;
    private TextView wifiName;
    /** The next prayer among the others: a warm gold that reads on any picture. */
    private static final int NEXT_PRAYER = 0xFFFFD25E;
    /** What Home was built with, so it rebuilds when All apps changes favourites or apps come and go. */
    private String builtApps = "";
    private List<String> favApps;
    private final java.util.Map<String, String> names = new java.util.HashMap<>();
    /** The reminder card (design/Home.dc.html, mode "approach") and the prayer it is for. */
    private LinearLayout card;
    private FocusTile cardOk, cardDay;
    private Date cardFor;
    /** The radio's card, while open. */
    private Icon playIcon;
    private RadioBars cardBars;
    private TextView cardTitle, cardStatus, playLabel;
    private LinearLayout radioCard;
    /** The card's buttons from the start side: Play/Stop, Station, Screen off. */
    private FocusTile cardPlay, cardStation, cardDark;
    /** The Inputs side panel (design/Inputs.dc.html) while open, and its rows top to bottom. */
    private FrameLayout inputsPanel;
    private final List<FocusTile> inputRows = new ArrayList<>();
    private final Radio.Listener onRadio = state -> styleRadio();
    /** Test only (shiftTo): how far Home's clock is moved. */
    private long shift;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        runTest(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        Health.home(this);
        // What was opened over Home goes with the Home key. A prayer's reminder came by itself and waits for its answer, and
        // the Input button brings a panel of its own (runTest).
        if (!intent.getBooleanExtra(Inputs.EXTRA_PANEL, false)) {
            closeRadioCard(false);
            closeInputsPanel(false);
        }
        boolean changed = loadSettings(intent);
        if (changed) build();
        // Home key from anywhere: back to Home with focus on the first favourite. Posted, because the
        // window puts back its previously focused view when it regains focus after onNewIntent.
        wake();
        root.post(this::focusHome);
        runTest(intent);
    }

    /**
     * Checking reminders on the TV without waiting for a prayer: `--es test reminder` shows Home's card now, with
     * the spoken reminder if it is on; `banner`, `call` and `announce` come from the remote buttons service 8 s
     * later, time enough to open another app. `inputs` presses the Inputs button; `inputs-panel` opens Afnon's
     * panel even where the TV has its own inputs screen.
     * `--es station <id>` (ids in Radio.STATIONS) picks a radio station as Settings does, before any test runs.
     */
    private void runTest(Intent i) {
        // Source on a TV without its own inputs screen (RemoteKeys): Afnon's panel. After onNewIntent's focus post.
        if (i != null && i.getBooleanExtra(Inputs.EXTRA_PANEL, false)) {
            i.removeExtra(Inputs.EXTRA_PANEL);
            root.post(() -> showInputsPanel(Inputs.list(this)));
        }
        String station = i == null ? null : i.getStringExtra("station");
        if (station != null) {
            i.removeExtra("station");
            for (int k = 0; k < Radio.STATIONS.length; k++) if (Radio.STATIONS[k].id.equals(station)) Radio.switchTo(this, k);
        }
        String kind = i == null ? null : i.getStringExtra("test");
        if (kind == null) return;
        i.removeExtra("test");
        if ("reminder".equals(kind)) root.post(() -> {
            showReminder();
            if (Prefs.remindVoice(this)) Announce.before(this, day.nextIndex, day.friday);
        });
        else if ("friday".equals(kind) || "ramadan".equals(kind) || "now".equals(kind)) shiftTo(kind);
        else if ("radio".equals(kind)) Radio.toggle(this);
        else if ("inputs".equals(kind)) root.post(() -> { if (nodes[INPUTS] != null) nodes[INPUTS].performClick(); });
        else if ("inputs-panel".equals(kind)) root.post(() -> {
            List<Inputs.Source> sources = Inputs.list(this);
            if (!sources.isEmpty()) showInputsPanel(sources);
        });
        else if (RemoteKeys.watch != null) RemoteKeys.watch.test(kind, 8000);
    }

    /**
     * Test only: Home's clock jumps to the coming Friday at 10:30 (Jumu'ah next) or to 15 Ramadan at 16:30
     * (iftar next) and keeps ticking from there; "now" puts it back. Nothing else in Afnon is shifted.
     */
    private void shiftTo(String kind) {
        Calendar c = Calendar.getInstance();
        if ("friday".equals(kind)) {
            while (c.get(Calendar.DAY_OF_WEEK) != Calendar.FRIDAY) c.add(Calendar.DAY_OF_MONTH, 1);
            c.set(Calendar.HOUR_OF_DAY, 10);
            c.set(Calendar.MINUTE, 30);
        } else if ("ramadan".equals(kind)) {
            IslamicCalendar h = new IslamicCalendar();
            h.setCalculationType(IslamicCalendar.CalculationType.ISLAMIC_UMALQURA);
            if (h.get(IslamicCalendar.MONTH) > IslamicCalendar.RAMADAN) h.add(IslamicCalendar.YEAR, 1);
            h.set(IslamicCalendar.MONTH, IslamicCalendar.RAMADAN);
            h.set(IslamicCalendar.DAY_OF_MONTH, 15);
            c.setTime(h.getTime());
            c.set(Calendar.HOUR_OF_DAY, 16);
            c.set(Calendar.MINUTE, 30);
        }
        shift = "now".equals(kind) ? 0 : c.getTimeInMillis() - System.currentTimeMillis();
        lastMinute = -1;
        day = null;
    }

    private Date now() {
        return new Date(System.currentTimeMillis() + shift);
    }

    @Override
    protected void onResume() {
        RemoteKeys.ensureOn(this);
        if (!builtApps.equals(appsKey())) build();
        lastMinute = -1;
        lastKey = android.os.SystemClock.uptimeMillis();
        super.onResume();
        Reminders.home = this::showReminder;
        Radio.listen(onRadio);
        wake();
        Photos.refresh(this);
    }

    @Override
    protected void onPause() {
        Reminders.home = null;
        Radio.unlisten(onRadio);
        chase.stop();
        super.onPause();
    }

    @Override
    void onTick() {
        render(false);
        if (!idle && card == null && radioCard == null && inputsPanel == null
                && android.os.SystemClock.uptimeMillis() - lastKey > IDLE_MS) setIdle(true);
        if (card != null || radioCard != null || inputsPanel != null || tools.hasFocus() || !Chase.on(this)) chase.stop();
        else chase.tick(android.os.SystemClock.uptimeMillis() - lastKey, idle || t.ar ? null : logos());
        // The prayer the card was about has arrived (the call takes over) or the card outlived its prayer.
        if (card != null && day != null && !day.nextTime.equals(cardFor)) dismissReminder();
    }

    // ---------------------------------------------------------------- layout

    @Override
    boolean photoDim() { return false; }

    @Override
    void build() {
        newRoot();
        card = null;   // a reminder card went with the old root
        tick.removeCallbacks(cardKeys);
        radioCard = null;
        inputsPanel = null;
        idle = false;
        favApps = Apps.slots(this, t);
        builtApps = appsKey();
        names.clear();

        // The picture fills the screen; everything else is text and icons straight on it, with no frames.

        LinearLayout when = new LinearLayout(this);
        when.setOrientation(LinearLayout.VERTICAL);
        clock = onPhoto(getResources().getFont(R.font.alexandria_light), 220);
        clock.setIncludeFontPadding(false);
        clock.setFontFeatureSettings("tnum");
        date = onPhoto(ui400, 34);
        when.addView(clock);
        when.addView(date);
        lineHeight(clock, 1f);
        ((LinearLayout.LayoutParams) date.getLayoutParams()).topMargin = Ui.ipx(14);
        place(when, 96, 72, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);

        buildPrayers();
        buildWifi();
        chase = new Chase(this);
        place(chase.back, 0, Chase.TOP, 1920, Chase.HEIGHT);
        buildFavourites();
        List<String> all = Apps.sorted(this, t);
        wheel = new AppWheel(this, all, i -> appName(all.get(i)), ui400, ui600);
        wheel.setOnFocusChangeListener((v, has) -> { if (has && tools.getAlpha() > 0) showTools(false); });
        place(wheel, 1620, 400, 220, 620);
        place(chase.front, 0, Chase.TOP, 1920, Chase.HEIGHT);
        buildTools();

        setContentView(root);
        lastMinute = -1;
        render(true);
        photos.tick();
        focusHome();
    }

    /** White text on the picture, with a soft edge that keeps it readable over a bright one. */
    private TextView onPhoto(Typeface tf, float size) {
        TextView v = text(tf, size, 0xFFFFFFFF);
        v.setShadowLayer(Ui.px(8), 0, Ui.px(2), 0x80000000);
        return v;
    }

    /** The day's five prayers and, under them, the place and the time left. Information only, never focusable. */
    private void buildPrayers() {
        prayers = new LinearLayout(this);
        prayers.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = new LinearLayout(this);
        for (int i = 0; i < PRAYERS.length; i++) {
            LinearLayout one = new LinearLayout(this);
            one.setOrientation(LinearLayout.VERTICAL);
            one.setGravity(Gravity.CENTER_HORIZONTAL);
            prayerName[i] = onPhoto(ui400, 26);
            prayerTime[i] = onPhoto(ui400, 36);
            prayerTime[i].setFontFeatureSettings("tnum");
            for (TextView v : new TextView[] {prayerName[i], prayerTime[i]}) {
                v.setSingleLine(true);
                one.addView(v, new LinearLayout.LayoutParams(-2, -2));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            if (i > 0) lp.setMarginStart(Ui.ipx(40));
            row.addView(one, lp);
        }
        prayers.setGravity(Gravity.END);
        prayers.addView(row, new LinearLayout.LayoutParams(-2, -2));
        prayerLine = onPhoto(ui400, 26);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.gravity = Gravity.END;
        lp.topMargin = Ui.ipx(18);
        prayers.addView(prayerLine, lp);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        plp.setMarginEnd(Ui.ipx(96));
        plp.topMargin = Ui.ipx(84);
        root.addView(prayers, plp);
    }

    /** The Wi-Fi, a bare icon at the top of the screen; OK opens the TV's network settings. */
    private void buildWifi() {
        wifi = new FocusTile(this, 0).setBare().setFocusScale(1.35f);
        wifiIcon = new Icon(this, Icon.WIFI, 2f);
        wifi.addView(wifiIcon, new FrameLayout.LayoutParams(Ui.ipx(48), Ui.ipx(48), Gravity.CENTER));
        wifi.setContentDescription("Wi-Fi");
        wifiName = onPhoto(ui500, 26);
        wifiName.setGravity(Gravity.CENTER_HORIZONTAL);
        wifiName.setSingleLine(true);
        wifiName.setEllipsize(TextUtils.TruncateAt.END);
        wifiName.setAlpha(0f);
        wifi.setLook(f -> styleWifi());
        wifi.setOnClickListener(v -> startSafely(new Intent(Settings.ACTION_WIFI_SETTINGS)));
        wifi.setOnFocusChangeListener((v, has) -> {
            wifiName.animate().alpha(has ? 1f : 0f).setDuration(200).start();
            if (has && tools.getAlpha() > 0) showTools(false);
        });
        placeTile(wifi, 895, 76, 80, 80);
        place(wifiName, 785, 170, 300, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private void styleWifi() {
        if (wifiIcon == null || wifiName == null) return;
        boolean on = false;
        try {
            android.net.wifi.WifiManager wm = (android.net.wifi.WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
            android.net.wifi.WifiInfo i = wm == null ? null : wm.getConnectionInfo();
            on = i != null && i.getIpAddress() != 0;
        } catch (SecurityException ignored) {
            // Shown as without a network.
        }
        wifiIcon.setColor(on ? 0xFFFFFFFF : 0x66FFFFFF);
        String name = on ? ssid() : null;
        wifiName.setText(name != null ? name : on ? "Wi-Fi" : t.network());
    }

    /** The favourites: each app's own icon and its name, along the bottom from the start side, under the clock. The focused one
     * grows. */
    private void buildFavourites() {
        favTiles.clear();
        lastFav = 0;
        int count = favApps.size();
        // Five large ones, as wide apart as the column of apps leaves room for.
        float size = 180, w = 272, h = 256, x = 96 - (w - size) / 2;
        for (int i = 0; i < count; i++) {
            String pkg = favApps.get(i);
            FocusTile b = new FocusTile(this, 0).setBare().setFocusScale(1.18f);
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
            ImageView icon = new ImageView(this);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            Drawable logo = Logo.ready(this, pkg);
            if (logo != null) icon.setImageDrawable(logo);
            else new Thread(() -> {
                Drawable d = Logo.of(getApplicationContext(), pkg);
                runOnUiThread(() -> icon.setImageDrawable(d));
            }, "app-icon").start();
            col.addView(icon, new LinearLayout.LayoutParams(Ui.ipx(size), Ui.ipx(size)));
            String name = appName(pkg);
            b.setContentDescription(name);
            TextView label = onPhoto(ui400, 26);
            label.setText(name);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setGravity(Gravity.CENTER_HORIZONTAL);
            label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = Ui.ipx(14);
            // Without their names, the focused one still says what it is.
            boolean bare = Prefs.favIconsOnly(this);
            col.addView(label, lp);
            b.addView(col, new FrameLayout.LayoutParams(-1, -1));
            b.setLook(f -> {
                label.setAlpha(f ? 1f : bare ? 0f : 0.9f);
                label.setTypeface(f ? ui600 : ui400);
            });
            b.setOnClickListener(v -> Apps.launch(this, pkg));
            final int index = i;
            b.setOnFocusChangeListener((v, has) -> {
                if (!has) return;
                lastFav = index;
                showTools(false);
            });
            placeTile(b, x + i * w, 728, w, h);
            favTiles.add(b);
        }
    }

    /** All apps, today's prayers, radio, inputs, photos and settings: out of sight until Down is pressed. */
    private void buildTools() {
        for (int i = 0; i < NODES; i++) nodes[i] = null;
        tools = new LinearLayout(this);
        tools.setOrientation(LinearLayout.VERTICAL);
        tools.setGravity(Gravity.CENTER_HORIZONTAL);
        tools.setClipChildren(false);
        LinearLayout row = new LinearLayout(this);
        row.setClipChildren(false);
        tool(row, ALL, Icon.GRID, t.allTitle(), () -> startSafely(new Intent(this, AllAppsActivity.class)));
        tool(row, TODAY, Icon.COMPASS, t.today(), () -> startSafely(new Intent(this, PrayerDayActivity.class)));
        tool(row, RADIO, Icon.RADIO, t.radio(), this::showRadioCard);
        if (!Inputs.list(this).isEmpty() || Inputs.screen(this) != null) tool(row, INPUTS, Icon.INPUT, t.inputs(), () -> {
            Intent screen = Inputs.screen(this);
            if (screen != null) startSafely(screen.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            else showInputsPanel(Inputs.list(this));
        });
        tool(row, PHOTOS, Icon.PHOTO, t.photos(), () -> startSafely(new Intent(this, PhotosActivity.class)));
        tool(row, SETTINGS, Icon.GEAR, t.settings(), () -> startSafely(new Intent(this, SettingsActivity.class)));
        toolLabel = onPhoto(ui500, 28);
        tools.addView(toolLabel);
        tools.addView(row);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = Ui.ipx(48);
        root.addView(tools, lp);
        tools.setAlpha(0f);
    }

    private void tool(LinearLayout row, int n, int kind, String label, Runnable open) {
        FocusTile b = new FocusTile(this, 0).setBare().setFocusScale(1.35f);
        Icon icon = new Icon(this, kind, 1.8f);
        b.addView(icon, new FrameLayout.LayoutParams(Ui.ipx(44), Ui.ipx(44), Gravity.CENTER));
        b.setContentDescription(label);
        b.setLook(f -> icon.setColor(f ? 0xFFFFFFFF : 0xB3FFFFFF));
        b.setOnClickListener(v -> open.run());
        b.setOnFocusChangeListener((v, has) -> {
            if (!has) return;
            toolLabel.setText(label);
            showTools(true);
        });
        nodeLabel[n] = label;
        nodes[n] = b;
        row.addView(b, new LinearLayout.LayoutParams(Ui.ipx(110), Ui.ipx(90)));
    }

    /** The buttons take the favourites' place, and give it back. */
    private void showTools(boolean on) {
        tools.animate().alpha(on ? 1f : 0f).setDuration(200).start();
        for (View f : favTiles) f.animate().alpha(on ? 0f : 1f).setDuration(200).start();
        wheel.animate().alpha(on ? 0f : 1f).setDuration(200).start();
    }

    /** Only the picture and the time, or everything again. */
    private void setIdle(boolean on) {
        idle = on;
        boolean onTools = tools.hasFocus();
        prayers.animate().alpha(on ? 0f : 1f).setDuration(800).start();
        wifi.animate().alpha(on ? 0f : 1f).setDuration(on ? 800 : 200).start();
        for (View f : favTiles) f.animate().alpha(on || onTools ? 0f : 1f).setDuration(on ? 800 : 200).start();
        wheel.animate().alpha(on || onTools ? 0f : 1f).setDuration(on ? 800 : 200).start();
        tools.animate().alpha(!on && onTools ? 1f : 0f).setDuration(on ? 800 : 200).start();
    }

    private void wake() {
        if (chase != null) chase.stop();
        lastKey = android.os.SystemClock.uptimeMillis();
        if (idle) setIdle(false);
    }

    /** Focus on the favourites, where Home starts; on All apps if there are none. */
    private void focusHome() {
        lastFav = 0;
        focusFav(0);
    }

    /** The favourites' logos in their order, for the mouse to hide behind. */
    private Drawable[] logos() {
        Drawable[] out = new Drawable[favApps.size()];
        for (int i = 0; i < out.length; i++) out[i] = Logo.ready(this, favApps.get(i));
        return out;
    }

    private void focusFav(int i) {
        if (favTiles.isEmpty()) nodes[ALL].requestFocus();
        else favTiles.get(Math.max(0, Math.min(favTiles.size() - 1, i))).requestFocus();
    }

    private String appName(String pkg) {
        if (!names.containsKey(pkg)) names.put(pkg, Apps.name(this, t, pkg));
        return names.get(pkg);
    }

    // ---------------------------------------------------------------- live content

    /** Called every second. The day is worked out again once a minute, and at once when a prayer's time comes. */
    private void render(boolean force) {
        Date now = now();
        long minute = now.getTime() / 60000;
        if (!force && minute == lastMinute && day != null && secondsUntil(day.nextTime, now) > 0) return;
        lastMinute = minute;
        day = new PrayerDay(this, now);
        if (secondsUntil(day.nextTime, now) == 0) day = new PrayerDay(this, new Date(now.getTime() + 1000));

        styleWifi();
        readClockFormat();
        clock.setText(time(now, 0.35f));
        // With AM or PM beside it, it keeps clear of the Wi-Fi.
        Screen.fit(clock, 220, 120, Ui.px(680));
        date.setText(longDate(t, now));

        String[] all = t.prayerNames();
        if (day.friday) all[PrayerDay.DHUHR] = t.jumuah();
        for (int i = 0; i < PRAYERS.length; i++) {
            int n = PRAYERS[i];
            boolean next = n == day.nextIndex;
            prayerName[i].setText(all[n]);
            prayerTime[i].setText(time(day.times[n], 0.55f));
            for (TextView v : new TextView[] {prayerName[i], prayerTime[i]}) {
                v.setTypeface(next ? ui600 : ui400);
                v.setTextColor(next ? NEXT_PRAYER : 0xFFFFFFFF);
                v.setAlpha(next ? 1f : 0.85f);
            }
        }
        long left = (secondsUntil(day.nextTime, now) + 59) / 60;
        String name = day.ramadan && day.nextIndex == PrayerDay.MAGHRIB ? t.iftar() : all[day.nextIndex];
        String line = t.city() + t.sep() + name + " " + t.inMinutes(left, duration(left * 60, false)), note = dayNote(now);
        prayerLine.setText(note.isEmpty() ? line : note + "\n" + line);
        prayerLine.setGravity(Gravity.END);
    }

    /**
     * What the line under the prayers says besides: all that the day brings, side by side. Al-Kahf on a Friday; the days to Ramadan, from 1 Rajab;
     * in Ramadan the suhoor, tonight's at night, by day tomorrow's, and none on the last day. Empty when there is nothing.
     */
    private String dayNote(Date now) {
        List<String> notes = new ArrayList<>();
        if (day.daysToRamadan > 0) notes.add(t.ramadanIn(day.daysToRamadan));
        if (day.ramadan) {
            boolean fasting = !now.before(day.times[PrayerDay.FAJR]) && now.before(day.times[PrayerDay.MAGHRIB]);
            String until = time(day.suhoorEnd, 1f).toString();
            if (!fasting) notes.add(t.suhoorEnds(until));
            else if (day.ramadanTomorrow) notes.add(t.suhoorTomorrow(until));
        }
        if (day.kahf) notes.add(0, notes.isEmpty() ? t.kahf() : t.kahfShort());
        return String.join(t.sep(), notes);
    }

    // ---------------------------------------------------------------- focus

    /** Every button and favourite on or off at once, while a card or panel holds the focus. */
    private void setNodesFocusable(boolean on) {
        for (View n : nodes) if (n != null) n.setFocusable(on);
        for (View f : favTiles) f.setFocusable(on);
        wheel.setFocusable(on);
        wifi.setFocusable(on);
    }

    // ---------------------------------------------------------------- radio

    /** Puts the open card in step with the radio. */
    private void styleRadio() {
        if (radioCard == null) return;
        int state = Radio.state();
        cardTitle.setText(t.station(Radio.station(this)));
        cardStatus.setText(t.stationWhere(Radio.station(this)) + t.sep() + t.radioStatus(state));
        cardBars.setLive(state == Radio.PLAYING);
        playLabel.setText(Radio.on() ? t.radioStop() : t.radioPlay());
        playIcon.setKind(Radio.on() ? Icon.STOP : Icon.PLAY);
    }

    /**
     * The radio's card: the station, its state and live bars; Play/Stop (focused), Station and Screen off.
     * Station opens Settings' station list over Home (groups, then stations); playing radio moves to the pick. Back
     * closes the card and the radio carries on. Built like the reminder card, in the lapis of the header.
     */
    private void showRadioCard() {
        if (radioCard != null || card != null || inputsPanel != null) return;
        radioCard = new LinearLayout(this);
        radioCard.setOrientation(LinearLayout.VERTICAL);
        radioCard.setPadding(Ui.ipx(36), Ui.ipx(30), Ui.ipx(36), Ui.ipx(30));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Ui.GLASS_CARD);
        bg.setCornerRadius(Ui.px(24));
        bg.setStroke(Ui.ipx(2), 0x40FFFFFF);
        radioCard.setBackground(bg);
        radioCard.setClipChildren(false);
        radioCard.setClipToPadding(false);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        cardBars = new RadioBars(this, 5);
        cardBars.setColor(0xFFFFFFFF);
        top.addView(cardBars, new LinearLayout.LayoutParams(Ui.ipx(72), Ui.ipx(64)));
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        TextView label = caps(text(ui400, 20, 0xD9FFFFFF));
        label.setText(t.radio());
        cardTitle = text(displayBold, 48, 0xFFFFFFFF);
        cardTitle.setText(t.station(Radio.station(this)));
        cardStatus = text(ui400, 24, 0xFFFFFFFF);
        words.addView(label);
        words.addView(cardTitle);
        words.addView(cardStatus);
        lineHeight(cardTitle, 1.15f);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(0, -2, 1);
        wlp.setMarginStart(Ui.ipx(28));
        top.addView(words, wlp);
        radioCard.addView(top);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setClipChildren(false);
        playIcon = new Icon(this, Icon.PLAY, 2f);
        playLabel = text(ui400, 24, 0xFFFFFFFF);
        cardPlay = radioButton(playIcon, playLabel, t.radioPlay());
        cardPlay.setOnClickListener(v -> Radio.toggle(this));
        cardStation = radioButton(new Icon(this, Icon.RADIO, 2f), text(ui400, 24, 0xFFFFFFFF), t.stationRow());
        cardStation.setOnClickListener(v -> chooseStation(this::styleRadio));
        cardDark = radioButton(new Icon(this, Icon.MOON, 2f), text(ui400, 24, 0xFFFFFFFF), t.screenOff());
        cardDark.setOnClickListener(v -> {
            closeRadioCard(true);
            ScreenOffActivity.start(this);
        });
        float r = FocusTile.REACH;
        buttons.addView(cardPlay, new LinearLayout.LayoutParams(-2, Ui.ipx(68 + 2 * r)));
        for (FocusTile b : new FocusTile[] {cardStation, cardDark}) {
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-2, Ui.ipx(68 + 2 * r));
            blp.setMarginStart(Ui.ipx(16 - 2 * r));
            buttons.addView(b, blp);
        }
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-2, -2);
        blp.topMargin = Ui.ipx(28 - r);
        blp.setMarginStart(-Ui.ipx(r));
        radioCard.addView(buttons, blp);

        TextView note = text(ui400, 20, 0xD9FFFFFF);
        note.setText(t.radioNote());
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(-1, -2);
        nlp.topMargin = Ui.ipx(20 - r);
        radioCard.addView(note, nlp);

        // Hangs from the header, end-aligned with the Settings button, over the dates and the prayer strip.
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Ui.ipx(720), -2, Gravity.TOP | Gravity.END);
        lp.setMarginEnd(Ui.ipx(1920 - (Tokens.COURT_X + Tokens.COURT_W)));
        lp.topMargin = Ui.ipx(56 + 72 + 24);
        root.addView(radioCard, lp);
        setNodesFocusable(false);
        styleRadio();
        cardPlay.requestFocus();
    }

    /** The station list over the card: the card's buttons step aside, then Station takes focus back. */
    @Override
    void onChooser(boolean open) {
        if (radioCard == null) return;
        for (View b : new View[] {cardPlay, cardStation, cardDark}) b.setFocusable(!open);
        if (!open) cardStation.requestFocus();
    }

    /** A 68px pill on the card with an icon: lapis at rest, gold when focused. */
    private FocusTile radioButton(Icon icon, TextView v, String label) {
        FocusTile b = new FocusTile(this, 34);
        b.setRest(Ui.GLASS, 0x40FFFFFF, 2);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.ipx(28), 0, Ui.ipx(32), 0);
        v.setText(label);
        row.addView(icon, new LinearLayout.LayoutParams(Ui.ipx(26), Ui.ipx(26)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMarginStart(Ui.ipx(12));
        row.addView(v, lp);
        b.addView(row, new FrameLayout.LayoutParams(-2, -1));
        b.setLook(f -> {
            int c = f ? Ui.ON_FOCUS : 0xFFFFFFFF;
            v.setTextColor(c);
            icon.setColor(c);
        });
        return b;
    }

    private void closeRadioCard(boolean focusPill) {
        if (radioCard == null) return;
        if (chooser != null) closeChooser();
        root.removeView(radioCard);
        radioCard = null;
        setNodesFocusable(true);
        if (focusPill) nodes[RADIO].requestFocus();
    }

    // ---------------------------------------------------------------- inputs

    /**
     * design/Inputs.dc.html: a 600px panel on the end side over a scrim, one row per source with its badge, name
     * and whether something is plugged in. OK switches to it, Back closes; the first row takes focus.
     */
    private void showInputsPanel(List<Inputs.Source> sources) {
        // The button can outlive the sources it was made for (none listed now): nothing to show.
        if (inputsPanel != null || card != null || sources.isEmpty()) return;
        closeRadioCard(false);
        inputsPanel = new FrameLayout(this);
        inputsPanel.setBackgroundColor(0x40000000);
        inputsPanel.setClipChildren(false);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPaddingRelative(Ui.ipx(56), Ui.ipx(56), Ui.ipx(48), Ui.ipx(56));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Ui.GLASS_CARD);
        bg.setStroke(Ui.ipx(2), 0x40FFFFFF);
        panel.setBackground(bg);
        panel.setClipChildren(false);
        panel.setClipToPadding(false);

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        Icon mihrab = new Icon(this, Icon.MIHRAB, 1.4f);
        mihrab.setColor(0xFFFFFFFF);
        head.addView(mihrab, new LinearLayout.LayoutParams(Ui.ipx(56), Ui.ipx(56)));
        TextView title = text(displayBold, 56, 0xFFFFFFFF);
        title.setText(t.inputs());
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
        tlp.setMarginStart(Ui.ipx(18));
        head.addView(title, tlp);
        lineHeight(title, 1.1f);
        panel.addView(head);

        // The rows scroll if a TV lists more than fit; moving focus to a row brings it into view.
        float r = FocusTile.REACH;
        LinearLayout rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setClipChildren(false);
        inputRows.clear();
        for (Inputs.Source s : sources) {
            FocusTile row = inputRow(s);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Ui.ipx(104 + 2 * r));
            if (!inputRows.isEmpty()) lp.topMargin = Ui.ipx(14 - 2 * r);
            rows.addView(row, lp);
            inputRows.add(row);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setClipChildren(false);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(rows);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, 0, 1);
        slp.topMargin = Ui.ipx(32 - r);
        slp.setMarginStart(-Ui.ipx(r));
        slp.setMarginEnd(-Ui.ipx(r));
        panel.addView(scroll, slp);

        LinearLayout panelHints = new LinearLayout(this);
        List<String> h = new ArrayList<>();
        h.add(t.hintOk(t.inputSwitch()));
        h.add(t.hintClose());
        setHints(panelHints, h);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-2, -2);
        hlp.topMargin = Ui.ipx(24);
        panel.addView(panelHints, hlp);

        inputsPanel.addView(panel, new FrameLayout.LayoutParams(Ui.ipx(600), -1, Gravity.END));
        root.addView(inputsPanel, new FrameLayout.LayoutParams(-1, -1));
        setNodesFocusable(false);
        inputRows.get(0).requestFocus();
    }

    /**
     * One source: a badge (H1, AV…), its name over Connected / Not connected, and a dot that is filled when on.
     * Where the TV doesn't report it, just the badge and the name.
     */
    private FocusTile inputRow(Inputs.Source s) {
        FocusTile b = new FocusTile(this, Tokens.RADIUS_ROW);
        b.setRest(0, 0, 0).setFocusScale(Tokens.FOCUS_SCALE_ROW);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.ipx(24), 0, Ui.ipx(24), 0);

        TextView badge = text(ui600, 16, 0xFFFFFFFF);
        badge.setText(s.badge);
        badge.setGravity(Gravity.CENTER);
        badge.setSingleLine(true);
        badge.setTextDirection(View.TEXT_DIRECTION_LTR);
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor(0x4D000000);
        badgeBg.setCornerRadius(Ui.px(Tokens.RADIUS_BADGE));
        badge.setBackground(badgeBg);
        row.addView(badge, new LinearLayout.LayoutParams(Ui.ipx(60), Ui.ipx(44)));

        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        boolean known = s.connected != null, on = !known || s.connected;
        int rest = on ? 0xFFFFFFFF : 0xD9FFFFFF;
        TextView name = text(ui500, 30, rest);
        name.setText(s.tuner ? t.inputChannels() : s.name);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        TextView status = text(ui400, 20, rest);
        status.setText(on ? t.inputOn() : t.inputOff());
        status.setAlpha(0.8f);
        words.addView(name);
        if (known) words.addView(status);
        lineHeight(name, 1.2f);
        if (known) ((LinearLayout.LayoutParams) status.getLayoutParams()).topMargin += Ui.ipx(4);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(0, -2, 1);
        wlp.setMarginStart(Ui.ipx(20));
        wlp.setMarginEnd(Ui.ipx(20));
        row.addView(words, wlp);

        View dot = new View(this);
        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dot.setBackground(dotBg);
        if (known) row.addView(dot, new LinearLayout.LayoutParams(Ui.ipx(14), Ui.ipx(14)));

        b.addView(row, new FrameLayout.LayoutParams(-1, -1));
        b.setLook(f -> {
            int fg = f ? Ui.ON_FOCUS : rest;
            name.setTextColor(fg);
            status.setTextColor(fg);
            badge.setTextColor(f ? 0xFFFFFFFF : 0xFFFFFFFF);
            badgeBg.setStroke(f ? 0 : Ui.ipx(1), 0x40FFFFFF);
            if (on) {
                dotBg.setColor(f ? Ui.ON_FOCUS : 0xFFFFFFFF);
                dotBg.setStroke(0, 0);
            } else {
                dotBg.setColor(0);
                dotBg.setStroke(Ui.ipx(2), f ? Ui.ON_FOCUS : 0xD9FFFFFF);
            }
        });
        b.setOnClickListener(v -> {
            closeInputsPanel(true);
            startSafely(new Intent(s.open).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        });
        return b;
    }

    private void closeInputsPanel(boolean focusButton) {
        if (inputsPanel == null) return;
        root.removeView(inputsPanel);
        inputsPanel = null;
        inputRows.clear();
        setNodesFocusable(true);
        if (focusButton && nodes[INPUTS] != null) nodes[INPUTS].requestFocus();
    }

    // ---------------------------------------------------------------- reminder card

    /** The reminder's pause is over: its buttons can be focused, and Got it is. */
    private final Runnable cardKeys = () -> {
        ready = true;
        cardOk.setFocusable(true);
        cardDay.setFocusable(true);
        cardOk.requestFocus();
    };

    /**
     * "Asr in 13 minutes" at the bottom end, over the apps; after a short pause ({@link #stray}) it takes focus until Got
     * it, Today's prayers or Back.
     */
    private void showReminder() {
        if (card != null) dismissReminder();
        closeRadioCard(false);
        closeInputsPanel(false);
        Date now = new Date();
        day = new PrayerDay(this, now);
        cardFor = day.nextTime;
        readClockFormat();

        card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(Ui.ipx(36), Ui.ipx(32), Ui.ipx(36), Ui.ipx(32));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Ui.GLASS_CARD);
        bg.setCornerRadius(Ui.px(24));
        card.setBackground(bg);
        card.setClipChildren(false);
        card.setClipToPadding(false);

        String[] names = t.prayerNames();
        if (day.friday) names[PrayerDay.DHUHR] = t.jumuah();
        TextView label = caps(text(ui400, 20, 0xD9FFFFFF));
        label.setText(t.apLabel());
        TextView title = text(displayBold, 52, 0xFFFFFFFF);
        title.setText(t.apTitle(names[day.nextIndex], Reminders.minutesLeft(day, now), duration(secondsUntil(day.nextTime, now), false)));
        TextView sub = text(ui400, 24, 0xD9FFFFFF);
        sub.setText(t.apSub(time(day.nextTime, 1f)));
        card.addView(label);
        card.addView(title);
        card.addView(sub);
        lineHeight(title, 1.15f);
        ((LinearLayout.LayoutParams) sub.getLayoutParams()).topMargin += Ui.ipx(6);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setClipChildren(false);
        cardOk = cardButton(t.apOk());
        cardOk.setOnClickListener(v -> dismissReminder());
        cardDay = cardButton(t.dayTitle());
        cardDay.setOnClickListener(v -> {
            dismissReminder();
            startSafely(new Intent(this, PrayerDayActivity.class));
        });
        float r = FocusTile.REACH;
        buttons.addView(cardOk, new LinearLayout.LayoutParams(-2, Ui.ipx(68 + 2 * r)));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, Ui.ipx(68 + 2 * r));
        dlp.setMarginStart(Ui.ipx(16 - 2 * r));
        buttons.addView(cardDay, dlp);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-2, -2);
        blp.topMargin = Ui.ipx(24 - r);
        blp.setMarginStart(-Ui.ipx(r));
        card.addView(buttons, blp);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Ui.ipx(680), -2, Gravity.BOTTOM | Gravity.END);
        lp.setMarginEnd(Ui.ipx(96));
        lp.bottomMargin = Ui.ipx(56);
        // Its buttons are off before the tiles are, or the focus would go to the first of them.
        ready = false;
        cardOk.setFocusable(false);
        cardDay.setFocusable(false);
        tick.postDelayed(cardKeys, Tokens.MOTION_KEY_PAUSE_MS);
        root.addView(card, lp);
        setNodesFocusable(false);
        wake();
    }

    /** A 68px pill on the card: see-through, white when focused. */
    private FocusTile cardButton(String label) {
        FocusTile b = new FocusTile(this, 34);
        b.setRest(Ui.GLASS, 0, 0);
        TextView v = text(ui400, 24, 0xFFFFFFFF);
        v.setText(label);
        v.setGravity(Gravity.CENTER);
        v.setPadding(Ui.ipx(32), 0, Ui.ipx(32), 0);
        b.addView(v, new FrameLayout.LayoutParams(-2, -1));
        b.setLook(f -> v.setTextColor(f ? Ui.ON_FOCUS : 0xFFFFFFFF));
        return b;
    }

    private void dismissReminder() {
        if (card == null) return;
        tick.removeCallbacks(cardKeys);
        root.removeView(card);
        card = null;
        setNodesFocusable(true);
        focusFav(lastFav);
    }

    /** The key that brought Home back from idle, until it is let go. */
    private int wakeKey;

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getAction() == KeyEvent.ACTION_DOWN || e.getKeyCode() == KeyEvent.KEYCODE_DPAD_CENTER) Sounds.pressed(this);
        int k = e.getKeyCode();
        // The first key only brings the apps back: nothing opens unseen.
        if (idle && e.getAction() == KeyEvent.ACTION_DOWN) wakeKey = k;
        wake();
        if (wakeKey == k && k != KeyEvent.KEYCODE_TV_INPUT) {
            if (e.getAction() == KeyEvent.ACTION_UP) wakeKey = 0;
            return true;
        }
        wakeKey = 0;
        // Source, where the firmware leaves it to the app in front (CVTE) and nothing else opens the source menu.
        if (k == KeyEvent.KEYCODE_TV_INPUT) {
            Intent source = FirmwareKeys.sourceMenu(this);
            if (source != null) {
                if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) {
                    try {
                        startActivity(source.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    } catch (RuntimeException ignored) {
                        // Not exported or gone after all; the key just does nothing.
                    }
                }
                return true;
            }
        }
        // The station list (from the radio card): Back steps back, Up/Down move through it.
        if (chooser != null) return chooserKey(e);
        if (inputsPanel != null) {
            if (k == KeyEvent.KEYCODE_BACK) {
                if (e.getAction() == KeyEvent.ACTION_UP) closeInputsPanel(true);
                return true;
            }
            if (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN) {
                int i = inputRows.indexOf(getCurrentFocus());
                int to = i < 0 ? 0 : i + (k == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : -1);
                if (e.getAction() == KeyEvent.ACTION_DOWN && to >= 0 && to < inputRows.size()) inputRows.get(to).requestFocus();
                return true;
            }
            if (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT) return true;
            return super.dispatchKeyEvent(e);
        }
        if (radioCard != null) {
            if (k == KeyEvent.KEYCODE_BACK) {
                if (e.getAction() == KeyEvent.ACTION_UP) closeRadioCard(true);
                return true;
            }
            if (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT) {
                // Play, Station, Screen off from the start side; toward the end is Left in Arabic.
                boolean toEnd = (k == KeyEvent.KEYCODE_DPAD_RIGHT) != rtl;
                if (e.getAction() == KeyEvent.ACTION_DOWN) {
                    View[] row = {cardPlay, cardStation, cardDark};
                    int i = java.util.Arrays.asList(row).indexOf(getCurrentFocus());
                    row[i < 0 ? 0 : Math.max(0, Math.min(row.length - 1, i + (toEnd ? 1 : -1)))].requestFocus();
                }
                return true;
            }
            if (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN) return true;
            return super.dispatchKeyEvent(e);
        }
        if (card != null) {
            if (stray(e)) return true;
            if (k == KeyEvent.KEYCODE_BACK) {
                if (e.getAction() == KeyEvent.ACTION_UP) dismissReminder();
                return true;
            }
            if (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT) {
                // Got it sits at the start; toward the end is Today's prayers (Left in Arabic).
                boolean toEnd = (k == KeyEvent.KEYCODE_DPAD_RIGHT) != rtl;
                if (e.getAction() == KeyEvent.ACTION_DOWN) (toEnd ? cardDay : cardOk).requestFocus();
                return true;
            }
            if (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN) return true;
            return super.dispatchKeyEvent(e);
        }
        if (k == KeyEvent.KEYCODE_BACK) {
            // Back on Home returns to the favourites and never leaves Home.
            if (e.getAction() == KeyEvent.ACTION_UP) focusFav(lastFav);
            return true;
        }
        if (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT
                || k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) move(k);
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    /** Left and Right along the row in front, past its end into the column of all apps, where Up and Down turn it; Down to
     * the buttons and Up to the Wi-Fi. Mirrored in Arabic. */
    private void move(int key) {
        View f = getCurrentFocus();
        int step = key == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : key == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 0;
        if (rtl) step = -step;
        int fav = favTiles.indexOf(f);
        if (fav >= 0) {
            if (step > 0 && fav == favTiles.size() - 1 && !wheel.isEmpty()) wheel.requestFocus();
            else if (step != 0) focusFav(fav + step);
            else if (key == KeyEvent.KEYCODE_DPAD_DOWN) nodes[ALL].requestFocus();
            else if (key == KeyEvent.KEYCODE_DPAD_UP) wifi.requestFocus();
            return;
        }
        if (f == wheel && f != null) {
            if (step < 0) focusFav(favTiles.size() - 1);
            else if (key == KeyEvent.KEYCODE_DPAD_DOWN) wheel.turn(1);
            else if (key == KeyEvent.KEYCODE_DPAD_UP && !wheel.turn(-1)) wifi.requestFocus();
            return;
        }
        if (f == wifi && f != null) {
            if (key == KeyEvent.KEYCODE_DPAD_DOWN) focusFav(lastFav);
            return;
        }
        int at = java.util.Arrays.asList(nodes).indexOf(f);
        if (f == null || at < 0 || key == KeyEvent.KEYCODE_DPAD_UP) {
            focusFav(lastFav);
            return;
        }
        if (step == 0) return;
        // A TV without inputs has a gap in the list.
        for (at += step; at >= 0 && at < NODES; at += step) if (nodes[at] != null) {
            nodes[at].requestFocus();
            return;
        }
    }

    // ---------------------------------------------------------------- apps

    private String appsKey() {
        return Apps.favourites(this) + "|" + Apps.installed(this).size();
    }
}
