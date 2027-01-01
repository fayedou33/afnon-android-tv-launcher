package tv.afnon.home;

import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.batoulapps.adhan.CalculationMethod;
import com.batoulapps.adhan.Madhab;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;

/**
 * Afnon Settings over the photos: sections down the start side, the section's rows beside them. Only what is needed day to
 * day; prayer times have no settings here, they follow the Muslim World League's method for the TV's city by themselves.
 * Every change is saved at once; the other screens rebuild when they come back to the front.
 *
 * <p>Keys: the arrows only ever move. Up/Down go through the sections or the rows, toward the end side (or OK)
 * goes into the rows, toward the start side goes back to the sections. OK is the only key that changes anything:
 * it opens a list, flips a switch, or starts editing a choice. While editing, ◀▶ move the choice, OK saves it and Back
 * cancels. Back on a row returns to the sections, Back again goes Home.
 */
public class SettingsActivity extends Screen {

    private static final int DISPLAY = 0, REMINDERS = 1, RADIO = 2, NETWORK = 3, DEVICE = 4, SECTIONS = 5;
    private static final int VALUE = 0, SEG = 1, STEP = 2, TOGGLE = 3;
    private static final float ROWS_TOP = 112, ROW_H = 88, ROW_GAP = 10;
    private static final float NAV_TOP = 152, NAV_H = 76, NAV_GAP = 10;

    /** One row: what it shows and what OK (and ◀▶ while editing) do. */
    private abstract class Row {
        final int kind;
        FocusTile tile;
        TextView label, help;
        LinearLayout control;

        Row(int kind) {
            this.kind = kind;
        }

        abstract String label();

        String help() { return ""; }

        /** VALUE rows. */
        String value() { return ""; }

        /** SEG rows: the choices (already in the screen's digits) and the chosen one. */
        String[] segs() { return new String[0]; }

        int selected() { return 0; }

        void select(int i) {}

        /** STEP rows: the saved amount, its range, and how an amount reads. */
        int amount() { return 0; }

        void setAmount(int n) {}

        int lowest() { return 0; }

        int highest() { return 0; }

        String valueOf(int n) { return ""; }

        boolean on() { return false; }

        void set(boolean on) {}

        /** TOGGLE rows: false when flipping it is an action (play the radio), not a saved setting. */
        boolean saves() { return true; }

        /** VALUE rows: OK. */
        void open() {}
    }

    private int section = DISPLAY;
    private boolean onNav = true;
    private int rowIndex;
    private final FocusTile[] nav = new FocusTile[SECTIONS];
    private final TextView[] navLabel = new TextView[SECTIONS];
    private final List<Row> rows = new ArrayList<>();
    private TextView sectionLabel;
    private LinearLayout hints;
    private TextView saved;
    private final Runnable hideSaved = () -> saved.animate().alpha(0).setDuration(Tokens.MOTION_OVERLAY_FADE_MS);
    /** The SEG or STEP row being edited (null: none) and its unsaved choice or amount. */
    private Row editing;
    private int draft;
    /** The voice being previewed in the adhan list. */
    private android.media.MediaPlayer previewPlayer;
    private PrayerDay day;

    @Override
    void build() {
        // A rebuild (back with settings changed elsewhere, or a language change) drops an open chooser with the
        // old root (newRoot forgets it), and its adhan preview.
        stopPreview();
        editing = null;
        newRoot();
        readClockFormat();

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text(displayBold, 52, 0xFFFFFFFF);
        title.setText(t.settings());
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
        head.addView(title, tlp);
        lineHeight(title, 1.1f);
        head.setClipChildren(false);
        place(head, 96, 56, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);

        for (int i = 0; i < SECTIONS; i++) nav[i] = navItem(i);

        sectionLabel = caps(text(ui400, 22, 0xD9FFFFFF));
        sectionLabel.setAllCaps(!t.ar);
        place(sectionLabel, 640, 56, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);

        hints = new LinearLayout(this);
        hints.setOrientation(LinearLayout.HORIZONTAL);
        place(hints, 640, 976, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);

        // ✓ Saved: on the hint line, at the rows' end edge, so the hints never shift when it comes and goes.
        saved = text(ui500, 22, 0xFFFFFFFF);
        saved.setText(t.saved());
        saved.setAlpha(0);
        placeEnd(saved, 1920 - 640 - Tokens.LAYOUT_SETTINGS_ROW_WIDTH, 976,
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);

        setContentView(root);
        showSection();
        if (onNav || rows.isEmpty()) focusNav();
        else focusRow(Math.min(rowIndex, rows.size() - 1));
    }

    @Override
    void onTick() {
        // Nothing moves on this screen; the preview changes only with the settings.
    }

    // ---------------------------------------------------------------- sections

    private String sectionName(int i) {
        switch (i) {
            case REMINDERS: return t.sectionReminders();
            case RADIO: return t.sectionRadio();
            case DISPLAY: return t.sectionDisplay();
            case NETWORK: return t.sectionNetwork(ssid());
            default: return t.sectionDevice();
        }
    }

    private FocusTile navItem(int i) {
        FocusTile b = new FocusTile(this, 14);
        b.setFocusScale(1.04f);
        TextView v = text(ui400, 26, 0xD9FFFFFF);
        v.setText(sectionName(i));
        v.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        v.setPadding(Ui.ipx(24), 0, Ui.ipx(24), 0);
        v.setSingleLine(true);
        b.addView(v, new FrameLayout.LayoutParams(-1, -1));
        navLabel[i] = v;
        b.setLook(f -> styleNav(i));
        placeTile(b, 96, NAV_TOP + i * (NAV_H + NAV_GAP), 424, NAV_H);
        return b;
    }

    /** The open section stays lighter when focus is in its rows; focused, it is white. */
    private void styleNav(int i) {
        boolean focused = nav[i] != null && nav[i].isFocused();
        boolean open = i == section;
        if (nav[i] != null) nav[i].setRest(open ? Ui.GLASS_CHOSEN : 0, 0, 0);
        navLabel[i].setTextColor(focused ? Ui.ON_FOCUS : (open ? 0xFFFFFFFF : 0xD9FFFFFF));
    }

    private void showSection() {
        for (Row r : rows) root.removeView(r.tile);
        rows.clear();
        sectionLabel.setText(sectionName(section));
        if (section == NETWORK) sectionLabel.setText(t.sectionNetwork(null));
        for (int i = 0; i < SECTIONS; i++) styleNav(i);
        rows.addAll(rowsFor(section));
        for (int i = 0; i < rows.size(); i++) addRow(rows.get(i), i);
        refresh();
    }

    private List<Row> rowsFor(int s) {
        Context c = this;
        switch (s) {
            case REMINDERS: return Arrays.asList(
                new Row(VALUE) {
                    // Six choices are too many for a segmented control: a list, like the adhan voices.
                    final int[] minutes = {5, 10, 15, 20, 30, 0};
                    String label() { return t.remind(); }
                    String help() { return t.remindHelp(); }
                    int selected() {
                        int m = Prefs.remindMinutes(c);
                        for (int i = 0; i < minutes.length; i++) if (minutes[i] == m) return i;
                        return 2;
                    }
                    String value() { return digits(t.remindChoices())[selected()]; }
                    void open() {
                        openChooser(t.remind(), digits(t.remindChoices()), selected(),
                            i -> { Prefs.setRemindMinutes(c, minutes[i]); showSaved(); });
                    }
                },
                new Row(TOGGLE) {
                    String label() { return t.remindVoiceRow(); }
                    String help() { return t.remindVoiceHelp(); }
                    boolean on() { return Prefs.remindVoice(c); }
                    void set(boolean on) { Prefs.setRemindVoice(c, on); }
                },
                new Row(TOGGLE) {
                    String label() { return t.adhanRow(); }
                    String help() { return t.adhanHelp(); }
                    boolean on() { return Prefs.adhan(c); }
                    void set(boolean on) { Prefs.setAdhan(c, on); }
                },
                voiceRow(false),
                voiceRow(true));
            case RADIO: return Arrays.asList(
                new Row(TOGGLE) {
                    String label() { return t.station(Radio.station(c)); }
                    String help() { return t.radioRowHelp(Radio.station(c)); }
                    boolean on() { return Radio.on(); }
                    void set(boolean on) { if (on) Radio.start(c); else Radio.stop(); }
                    boolean saves() { return false; }
                },
                new Row(VALUE) {
                    String label() { return t.stationRow(); }
                    String help() { return t.stationGroups()[Radio.station(c).reciter ? 1 : 0]; }
                    String value() { return t.stationChoice(Radio.station(c)); }
                    void open() { chooseStation(SettingsActivity.this::showSaved); }
                },
                new Row(SEG) {
                    String label() { return t.afterAdhanRow(); }
                    String help() { return t.afterAdhanHelp(); }
                    String[] segs() { return t.afterAdhanChoices(); }
                    int selected() { return Prefs.radioResume(c) ? 0 : 1; }
                    void select(int i) { Prefs.setRadioResume(c, i == 0); }
                });
            case DISPLAY: {
                List<Row> list = new ArrayList<>(Arrays.asList(
                new Row(VALUE) {
                    String label() { return t.photos(); }
                    String help() { return t.photosCount(Photos.own(c).size()); }
                    void open() { startSafely(new Intent(c, PhotosActivity.class)); }
                },
                new Row(TOGGLE) {
                    String label() { return t.photosWebRow(); }
                    String help() { return t.photosWebHelp(); }
                    boolean on() { return Photos.web(c); }
                    void set(boolean on) { Photos.setWeb(c, on); }
                },
                new Row(TOGGLE) {
                    String label() { return t.photosMoveRow(); }
                    String help() { return t.photosMoveHelp(); }
                    boolean on() { return Photos.moving(c); }
                    void set(boolean on) { Photos.setMoving(c, on); }
                },
                new Row(VALUE) {
                    String label() { return t.saverRow(); }
                    String help() {
                        int saver = Prefs.saver(c);
                        if (saver == Prefs.SAVER_PRAYER) return t.saverPrayerHelp();
                        if (saver == Prefs.SAVER_DAY) return t.saverDayHelp();
                        if (saver == Prefs.SAVER_PHOTOS) return t.saverPhotosHelp();
                        int[] v = Prefs.saverVerse(c, saver);
                        return t.saverVerseHelp(v[0], v[1]);
                    }
                    String value() { return t.savers()[Prefs.saver(c)]; }
                    void open() {
                        openChooser(t.saverRow(), t.savers(), Prefs.saver(c), i -> {
                            Prefs.setSaver(c, i);
                            // The row under this one is only there with verses.
                            showSection();
                            showSaved();
                            // An order's next list opens once this chooser has closed, as Location's do.
                            if (i == Prefs.SAVER_MUSHAF || i == Prefs.SAVER_REVELATION) root.post(() -> openVerseStart(i));
                        });
                    }
                }));
                if (Prefs.saver(c) != Prefs.SAVER_PRAYER && Prefs.saver(c) != Prefs.SAVER_PHOTOS) list.add(new Row(TOGGLE) {
                    String label() { return t.saverTimeRow(); }
                    String help() { return t.saverTimeHelp(); }
                    boolean on() { return Prefs.saverTime(c); }
                    void set(boolean on) { Prefs.setSaverTime(c, on); }
                });
                list.add(new Row(TOGGLE) {
                    String label() { return t.chaseRow(); }
                    String help() { return t.chaseHelp(); }
                    boolean on() { return Chase.on(c); }
                    void set(boolean on) { Chase.set(c, on); }
                });
                list.add(new Row(TOGGLE) {
                    String label() { return t.soundsRow(); }
                    String help() { return t.soundsHelp(); }
                    boolean on() { return Sounds.on(c); }
                    void set(boolean on) { Sounds.set(c, on); }
                });
                list.add(new Row(TOGGLE) {
                    String label() { return t.favIconsRow(); }
                    String help() { return t.favIconsHelp(); }
                    boolean on() { return Prefs.favIconsOnly(c); }
                    // Home rebuilds with the new tiles when it comes back (Prefs.key).
                    void set(boolean on) { Prefs.setFavIconsOnly(c, on); }
                });
                list.add(new Row(SEG) {
                    final String[] values = {"system", "ar", "en", "id", "fr"};
                    String label() { return t.language(); }
                    String help() { return t.languageHelp(); }
                    String[] segs() { return t.languages(); }
                    int selected() { return Math.max(0, Arrays.asList(values).indexOf(prefs().getString("locale", "fr"))); }
                    void select(int i) { prefs().edit().putString("locale", values[i]).apply(); relaunch(); }
                });
                return list;
            }
            case NETWORK: return Arrays.asList(
                new Row(VALUE) {
                    String label() { return t.networkRow(); }
                    String help() { return t.networkHelp(); }
                    String value() { String s = ssid(); return s == null ? "" : s; }
                    void open() { startSafely(new Intent(Settings.ACTION_WIFI_SETTINGS)); }
                });
            default: return Arrays.asList(
                new Row(VALUE) {
                    String label() { return t.deviceRow(); }
                    String help() { return t.deviceHelp(); }
                    void open() { startSafely(new Intent(Settings.ACTION_SETTINGS)); }
                },
                new Row(TOGGLE) {
                    String label() { return t.overHomeRow(); }
                    String help() { return t.overHomeHelp(); }
                    boolean on() { return StockHome.on(c); }
                    void set(boolean on) { StockHome.set(c, on); }
                },
                new Row(VALUE) {
                    String label() { return t.updateRow(); }
                    String help() { return t.updateHelp(Updates.state(), Updates.failure(), Updates.current(c), Updates.latest()); }
                    String value() { return t.updateValue(Updates.state(), Updates.percent(), Updates.latest()); }
                    void open() { Updates.press(c); refresh(); }
                },
                new Row(VALUE) {
                    String label() { return t.healthRow(); }
                    String help() { return t.healthHelp(); }
                    void open() { openChooser(t.healthRow(), Health.list(c, t), -1, i -> { }); }
                });
        }
    }

    /** The adhan recording for every prayer but Fajr, or for Fajr: a list that plays each voice as focus moves to it. */
    private Row voiceRow(boolean fajr) {
        return new Row(VALUE) {
            String label() { return fajr ? t.fajrVoiceRow() : t.voiceRow(); }
            String help() { return fajr ? t.fajrVoiceHelp() : t.voiceHelp(); }
            String value() { return Adhans.name(t, Prefs.voice(SettingsActivity.this, fajr)); }
            void open() {
                String[] names = new String[Adhans.VOICES.length];
                for (int i = 0; i < names.length; i++) names[i] = Adhans.name(t, Adhans.VOICES[i][0]);
                openChooser(label(), names, Adhans.index(Prefs.voice(SettingsActivity.this, fajr)),
                    i -> { Prefs.setVoice(SettingsActivity.this, fajr, Adhans.VOICES[i][0]); showSaved(); },
                    i -> preview(Adhans.VOICES[i][0]));
            }
        };
    }

    private void preview(String id) {
        Adhans.stop(previewPlayer);
        previewPlayer = Adhans.play(this, id);
    }

    private void stopPreview() {
        Adhans.stop(previewPlayer);
        previewPlayer = null;
    }

    @Override
    protected void onResume() {
        super.onResume();
        // A check or download shows its progress while Device is open.
        Updates.listen(() -> { if (section == DEVICE) refresh(); });
        if (section == DEVICE && day != null) refresh();
    }

    @Override
    protected void onPause() {
        Updates.listen(null);
        stopPreview();
        super.onPause();
    }

    /** As an open list closes (Screen), a choice left half made is let go, as Back does. */
    @Override
    protected void onStop() {
        if (editing != null) stopEditing(false);
        super.onStop();
    }

    private String[] digits(String[] s) {
        String[] out = new String[s.length];
        for (int i = 0; i < s.length; i++) out[i] = t.d(s[i]);
        return out;
    }

    /** Language, digits or night mode changed: every string or colour on the screen changes, so rebuild it where it was. */
    private void relaunch() {
        loadSettings(null);
        build();
    }

    // ---------------------------------------------------------------- rows

    private void addRow(Row r, int i) {
        r.tile = new FocusTile(this, 16);
        r.tile.setFocusScale(Tokens.FOCUS_SCALE_SETTINGS_ROW);
        r.tile.setRest(Ui.GLASS, 0, 0);
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(Ui.ipx(28), 0, Ui.ipx(28), 0);
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        // The lines' tails reach just past this box, and the row's.
        words.setClipChildren(false);
        line.setClipChildren(false);
        r.label = text(ui500, 26, 0xFFFFFFFF);
        r.help = text(ui400, 20, 0xFFFFFFFF);
        r.help.setSingleLine(true);
        words.addView(r.label);
        words.addView(r.help);
        lineHeight(r.label, 1.25f);
        lineHeight(r.help, 1.35f);
        line.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        r.control = new LinearLayout(this);
        r.control.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
        clp.setMarginStart(Ui.ipx(24));
        line.addView(r.control, clp);
        r.tile.addView(line, new FrameLayout.LayoutParams(-1, -1));
        r.tile.setLook(f -> render(r, f));
        placeTile(r.tile, 640, ROWS_TOP + i * (ROW_H + ROW_GAP), Tokens.LAYOUT_SETTINGS_ROW_WIDTH, ROW_H);
    }

    /** Every row, from the saved settings. */
    private void refresh() {
        day = new PrayerDay(this, new Date());
        for (Row r : rows) render(r, r.tile.isFocused());
    }

    private void render(Row r, boolean focused) {
        if (day == null) return;
        int ink = focused ? Ui.ON_FOCUS : 0xFFFFFFFF;
        r.label.setText(r.label());
        r.label.setTextColor(ink);
        String help = r.help();
        r.help.setText(help);
        r.help.setVisibility(help.isEmpty() ? View.GONE : View.VISIBLE);
        r.help.setTextColor(ink);
        r.help.setAlpha(0.75f);
        r.control.removeAllViews();
        boolean edit = r == editing;
        if (edit) {
            // Editing: a ring in the focused row's ink (lapis on the gold row) around the control.
            GradientDrawable ring = round(0, 34);
            ring.setStroke(Ui.ipx(3), Ui.ON_FOCUS);
            r.control.setBackground(ring);
            int pad = Ui.ipx(6);
            r.control.setPadding(pad, pad, pad, pad);
        } else {
            r.control.setBackground(null);
            r.control.setPadding(0, 0, 0, 0);
        }
        switch (r.kind) {
            case VALUE: {
                TextView v = text(ui400, 24, ink);
                v.setText(r.value());
                v.setSingleLine(true);
                r.control.addView(v);
                Chevron ch = new Chevron(this, ink);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.ipx(22), Ui.ipx(22));
                lp.setMarginStart(Ui.ipx(12));
                r.control.addView(ch, lp);
                break;
            }
            case SEG: {
                LinearLayout track = new LinearLayout(this);
                int pad = Ui.ipx(6);
                track.setPadding(pad, pad, pad, pad);
                track.setBackground(round(focused ? 0x1F14202B : 0x26FFFFFF, 30));
                String[] segs = r.segs();
                for (int i = 0; i < segs.length; i++) {
                    boolean chosen = i == (edit ? draft : r.selected());
                    TextView s = text(ui400, 22, chosen ? (focused ? 0xFFFFFFFF : Ui.ON_FOCUS) : (focused ? Ui.ON_FOCUS : 0xD9FFFFFF));
                    s.setText(segs[i]);
                    s.setGravity(Gravity.CENTER);
                    s.setPadding(Ui.ipx(24), 0, Ui.ipx(24), 0);
                    if (chosen) {
                        s.setBackground(round(focused ? Ui.ON_FOCUS : Ui.GLASS_FOCUS, 26));
                    }
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, Ui.ipx(52));
                    if (i > 0) lp.setMarginStart(Ui.ipx(6));
                    track.addView(s, lp);
                }
                r.control.addView(track);
                break;
            }
            case STEP: {
                r.control.addView(stepButton("−"), new LinearLayout.LayoutParams(Ui.ipx(48), Ui.ipx(48)));
                TextView v = text(ui400, 26, ink);
                v.setText(r.valueOf(edit ? draft : r.amount()));
                v.setGravity(Gravity.CENTER);
                v.setMinWidth(Ui.ipx(150));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
                lp.setMarginStart(Ui.ipx(18));
                lp.setMarginEnd(Ui.ipx(18));
                r.control.addView(v, lp);
                r.control.addView(stepButton("+"), new LinearLayout.LayoutParams(Ui.ipx(48), Ui.ipx(48)));
                break;
            }
            default:
                r.control.addView(new Switch(this, r.on(), focused), new LinearLayout.LayoutParams(Ui.ipx(88), Ui.ipx(48)));
        }
    }

    private TextView stepButton(String sign) {
        TextView b = text(ui400, 26, 0xFFFFFFFF);
        b.setText(sign);
        b.setGravity(Gravity.CENTER);
        b.setIncludeFontPadding(false);
        b.setBackground(round(Ui.ON_FOCUS, 24));
        return b;
    }

    private static GradientDrawable round(int color, float radiusDesignPx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(Ui.px(radiusDesignPx));
        return d;
    }

    // ---------------------------------------------------------------- focus and keys

    private void focusNav() {
        onNav = true;
        nav[section].requestFocus();
        List<String> h = new ArrayList<>();
        h.add(t.hintMove());
        h.add(t.hintOpen());
        h.add(t.hintBackHome());
        setHints(hints, h);
    }

    private void focusRow(int i) {
        onNav = false;
        rowIndex = i;
        Row r = rows.get(i);
        r.tile.requestFocus();
        List<String> h = new ArrayList<>();
        h.add(t.hintMove());
        h.add(r.kind == VALUE ? t.hintChoose() : r.kind == TOGGLE ? t.hintSwitch() : t.hintEdit());
        h.add(t.hintBackMenu());
        setHints(hints, h);
        styleNav(section);
    }

    /** OK on a SEG or STEP row: ◀▶ now move an unsaved choice, OK saves it, Back cancels. */
    private void startEditing(Row r) {
        editing = r;
        draft = r.kind == SEG ? r.selected() : r.amount();
        render(r, true);
        List<String> h = new ArrayList<>();
        h.add(t.hintChange());
        h.add(t.hintSave());
        h.add(t.hintBackCancel());
        setHints(hints, h);
    }

    /** Leaves editing; save keeps the draft if it differs from what is saved. */
    private void stopEditing(boolean save) {
        Row r = editing;
        editing = null;
        if (save && draft != (r.kind == SEG ? r.selected() : r.amount())) {
            if (r.kind == SEG) r.select(draft);
            else r.setAmount(draft);
            showSaved();
        }
        // A language or digits change rebuilt the screen and its rows already.
        if (rows.contains(r)) {
            refresh();
            focusRow(rowIndex);
        }
    }

    /** ✓ Saved fades in at the end of the hint line, then out; a new save restarts it. */
    private void showSaved() {
        saved.removeCallbacks(hideSaved);
        saved.animate().alpha(1).setDuration(Tokens.MOTION_OVERLAY_FADE_MS);
        saved.postDelayed(hideSaved, Tokens.MOTION_SAVED_LIFETIME_MS);
    }

    private void navTo(int i) {
        if (i < 0 || i >= SECTIONS || i == section) return;
        section = i;
        showSection();
        focusNav();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getAction() == KeyEvent.ACTION_DOWN || e.getKeyCode() == KeyEvent.KEYCODE_DPAD_CENTER) Sounds.pressed(this);
        int k = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        if (chooser != null) return chooserKey(e);
        if (k == KeyEvent.KEYCODE_BACK) {
            if (!down) {
                if (editing != null) stopEditing(false);
                else if (onNav) finish();
                else focusNav();
            }
            return true;
        }
        boolean ok = k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_NUMPAD_ENTER;
        boolean horizontal = k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT;
        boolean vertical = k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN;
        if (!ok && !horizontal && !vertical) return super.dispatchKeyEvent(e);
        if (!down || (ok && e.getRepeatCount() > 0)) return true;
        // "Toward the end" is Right in English and Left in Arabic; choices and steppers run the same way.
        boolean toEnd = (k == KeyEvent.KEYCODE_DPAD_RIGHT) != rtl;
        int up = k == KeyEvent.KEYCODE_DPAD_UP ? -1 : 1;

        if (onNav) {
            if (vertical) navTo(section + up);
            else if (ok && section == NETWORK) startSafely(new Intent(Settings.ACTION_WIFI_SETTINGS));
            else if ((ok || toEnd) && !rows.isEmpty()) focusRow(0);
            return true;
        }

        if (editing != null) {
            if (ok) stopEditing(true);
            else if (horizontal) {
                Row r = editing;
                int lo = r.kind == SEG ? 0 : r.lowest();
                int hi = r.kind == SEG ? r.segs().length - 1 : r.highest();
                int to = Math.max(lo, Math.min(hi, draft + (toEnd ? 1 : -1)));
                if (to != draft) {
                    draft = to;
                    render(r, true);
                }
            }
            // Up/Down stay on the row being edited.
            return true;
        }

        Row r = rows.get(rowIndex);
        if (ok) Sounds.ok(this);
        if (vertical) {
            int to = rowIndex + up;
            if (to >= 0 && to < rows.size()) focusRow(to);
            return true;
        }
        if (horizontal) {
            if (!toEnd) focusNav();
            return true;
        }
        switch (r.kind) {
            case SEG:
            case STEP:
                startEditing(r);
                return true;
            case TOGGLE:
                r.set(!r.on());
                if (r.saves()) showSaved();
                refresh();
                return true;
            default:
                r.open();
                return true;
        }
    }

    // ---------------------------------------------------------------- list chooser

    /**
     * Screensaver's second step, for the verses in an order: carry on from the last verse shown (Back does too), or
     * start from a surah, listed in that order; its first is the beginning.
     */
    private void openVerseStart(int saver) {
        int n = Mushaf.SURAH_EN.length;
        int[] surahs = new int[n];
        String[] names = new String[n + 1];
        int[] v = Prefs.saverVerse(this, saver);
        names[0] = t.saverResume(v[0], v[1]);
        for (int i = 0; i < n; i++) {
            surahs[i] = saver == Prefs.SAVER_REVELATION ? Mushaf.REVELATION[i] : i + 1;
            names[i + 1] = t.surahChoice(surahs[i]);
        }
        openChooser(t.saverStart(), names, 0, i -> {
            if (i > 0) Prefs.setSaverVerse(this, saver, surahs[i - 1], 1);
            showSaved();
        });
    }

    // The list chooser itself (and Station's two steps) is Screen's, shared with Home's radio card.

    @Override
    LinearLayout hintLine() {
        return hints;
    }

    /** While a list is open the sections and rows step aside; closed, the row it came from takes focus again. */
    @Override
    void onChooser(boolean open) {
        setRowsFocusable(!open);
        if (open) return;
        stopPreview();
        if (respelled()) return;
        refresh();
        focusRow(rowIndex);
    }

    /**
     * A new city in or out of the US changes how English is spelled (Text.us): rebuilds the screen in the new
     * spelling, as for a new language, and shows Saved on it. Arabic and the same country: nothing to do.
     */
    private boolean respelled() {
        if (Screen.loadText(this).us == t.us) return false;
        relaunch();
        showSaved();
        return true;
    }

    private void setRowsFocusable(boolean on) {
        for (FocusTile n : nav) n.setFocusable(on);
        for (Row r : rows) r.tile.setFocusable(on);
    }

    // ---------------------------------------------------------------- small views

    /** The value row's chevron toward the end side (design: M9 5l7 7-7 7); mirrored in Arabic. */
    private static final class Chevron extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        Chevron(Context c, int color) {
            super(c);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setColor(color);
        }

        @Override
        protected void onDraw(Canvas c) {
            float k = getWidth() / 24f;
            p.setStrokeWidth(2.2f * k);
            if (getLayoutDirection() == LAYOUT_DIRECTION_RTL) c.scale(-1, 1, getWidth() / 2f, 0);
            path.reset();
            path.moveTo(9 * k, 5 * k);
            path.lineTo(16 * k, 12 * k);
            path.lineTo(9 * k, 19 * k);
            c.drawPath(path, p);
        }
    }

    /** On: a full track with the knob at the end. Off: a faint one, the knob at the start. Dark on the focused, white row. */
    private static final class Switch extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean on, focused;

        Switch(Context c, boolean on, boolean focused) {
            super(c);
            this.on = on;
            this.focused = focused;
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), r = h / 2;
            p.setColor(on ? (focused ? Ui.ON_FOCUS : 0xFFFFFFFF) : focused ? 0x4014202B : 0x40FFFFFF);
            c.drawRoundRect(0, 0, w, h, r, r, p);
            float knob = h * 18 / 48, inset = h * 6 / 48;
            boolean atEnd = on;
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            float cx = (atEnd != rtl) ? w - inset - knob : inset + knob;
            p.setColor(on ? (focused ? 0xFFFFFFFF : Ui.ON_FOCUS) : focused ? Ui.ON_FOCUS : 0xFFFFFFFF);
            c.drawCircle(cx, r, knob, p);
        }
    }
}
