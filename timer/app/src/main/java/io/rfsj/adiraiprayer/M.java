package io.rfsj.adiraiprayer;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.AlarmClock;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class M extends Activity {
    static final String EVT = "io.rfsj.adiraiprayer.EVT";
    static final String DISMISS = "io.rfsj.adiraiprayer.DISMISS";
    static final String MINUTE = "io.rfsj.adiraiprayer.MINUTE";
    static final int NOTE = 100;

    /** One accent colour per prayer (Fajr, Dhuhr/Jumu'ah, Asr, Maghrib, Isha) and Last 1/3. */
    static final int[] COL = {0xFF818CF8, 0xFFFBBF24, 0xFFFB923C, 0xFFF87171, 0xFF38BDF8, 0xFF2DD4BF};

    /** Adirampattinam local iqamah offsets (minutes after azaan): Fajr 30, Dhuhr 20, Asr 20, Maghrib 7, Isha 20. */
    static final int[] IQ_ADI = {30, 20, 20, 7, 20};

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("EEEE, d MMM yyyy", Locale.ENGLISH);

    // Main screen views
    View mainV, confV;
    boolean inConf;
    TextView hdrDate, hdrJumuah;
    LinearLayout heroCard, alertCard, l3Card;
    TextView heroBadge, heroMeta, heroName, heroCountdown, heroSub, heroIqamahPill;
    View heroProgTrack, heroProgFill;
    TextView alertTitle, alertBody, alertAction;
    LinearLayout[] pRows = new LinearLayout[5];
    View[] pBars = new View[5];
    TextView[] pNames = new TextView[5], pTags = new TextView[5], pAzaan = new TextView[5], pIqamah = new TextView[5];
    View tomorrowDivider;
    LinearLayout tomorrowRow;
    TextView tomorrowTime, l3Time, l3Left, footerText;

    // Config screen views & dynamic rows
    View leadRow, dtBox, iqRow, dndbRow, dndaRow, kaBtn;
    TextView ovBadge, dndBadge, batBadge, notifBadge, exactBadge, testStatus;
    EditText[] iqEdits = new EditText[5];
    Runnable pendingAlertClick;

    // ---------- storage ----------
    static SharedPreferences sp(Context c) { return c.getSharedPreferences("p", 0); }

    static boolean on(Context c, String k, boolean def) { return sp(c).getBoolean(k, def); }

    static int val(Context c, String k, int def, int lo, int hi) { return Math.max(lo, Math.min(hi, sp(c).getInt(k, def))); }

    static long pre(Context c) { return val(c, "lead", 20, 1, 180) * 60000L; }

    static int iqDef(int i) { return IQ_ADI[Math.max(0, Math.min(4, i))]; }

    static int iq(Context c, int i) { return val(c, "iq" + i, iqDef(i), 1, 180); }

    static int col(int idx) { return COL[Math.max(0, Math.min(5, idx))]; }

    static YearMonth ym() { return YearMonth.now(P.Z); }

    static List<String> lines(Context c) {
        String s = sp(c).getString("d", "");
        return s.isEmpty() ? new ArrayList<>() : Arrays.asList(s.split("\n"));
    }

    static boolean fresh(Context c) { return sp(c).getString("m", "").equals(ym().toString()); }

    /** Ensures the offline Adirampattinam timetable for this month and next month is cached. */
    static void ensureTimes(Context c) {
        if (!fresh(c)) refresh(c);
    }

    /** Generates and saves this month + next month from the built-in Siddiq Palli timetable. */
    static void refresh(Context c) {
        YearMonth y = ym();
        List<String> l = A.lines(y);
        l.addAll(A.lines(y.plusMonths(1)));
        sp(c).edit()
                .putString("d", String.join("\n", l))
                .putString("m", y.toString())
                .putLong("f", System.currentTimeMillis())
                .apply();
    }

    // ---------- scheduling: one alarm at a time, each firing sets the next ----------
    static void arm(Context c, long at, int kind, String name, long target, int idx) {
        Intent i = new Intent(c, T.class).setAction(EVT)
                .putExtra("k", kind).putExtra("n", name).putExtra("t", target).putExtra("p", idx).putExtra("e", at);
        set(c, at, PendingIntent.getBroadcast(c, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
    }

    static void set(Context c, long at, PendingIntent pi) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
    }

    static void schedule(Context c, long afterKey) {
        ensureTimes(c);
        long now = System.currentTimeMillis();
        boolean dnd = on(c, "dnd", false);
        long b = dnd ? val(c, "dndb", 5, 1, 120) * 60000L : 0;
        long a = dnd ? val(c, "dnda", 35, 1, 120) * 60000L : 0;
        long[] e = P.next(lines(c), afterKey, pre(c), on(c, "l3r", false), b, a);
        if (e != null) {
            arm(c, e[0], (int) e[1], e[2] == 5 ? "Last third" : P.nameAt((int) e[2], e[3]), e[3], (int) e[2]);
        } else {
            arm(c, ym().plusMonths(1).atDay(1).atTime(0, 10).atZone(P.Z).toInstant().toEpochMilli(), 2, "", 0, 0);
        }
    }

    static void minute(Context c, boolean on) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        PendingIntent pi = PendingIntent.getBroadcast(c, 3, new Intent(c, T.class).setAction(MINUTE),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (on) am.setRepeating(AlarmManager.RTC, (System.currentTimeMillis() / 60000 + 1) * 60000, 60000, pi);
        else am.cancel(pi);
    }

    static void after(Context c, long afterKey) {
        schedule(c, afterKey);
        dndOff(c);
        W.all(c);
        keep(c);
    }

    static void after(Context c) { after(c, System.currentTimeMillis() * 8 + 7); }

    // ---------- keep-alive foreground notification ----------
    static void keepChannel(Context c) {
        c.getSystemService(NotificationManager.class)
                .createNotificationChannel(new NotificationChannel("keep", "Keep-alive (hide this one)", NotificationManager.IMPORTANCE_MIN));
    }

    static void keep(Context c) {
        try {
            Intent i = new Intent(c, S.class);
            if (on(c, "ka", false)) c.startForegroundService(i);
            else c.stopService(i);
        } catch (Exception e) {
            sp(c).edit().putString("te", "Keep-alive service blocked by battery settings").apply();
        }
    }

    // ---------- Clock app timer ----------
    static void timer(Context c, String label, int secs, int slot) {
        String err = "";
        try {
            c.startActivity(new Intent(AlarmClock.ACTION_SET_TIMER)
                    .putExtra(AlarmClock.EXTRA_LENGTH, secs)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, label)
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            err = "Could not start Clock app timer";
        }
        sp(c).edit().putString("te", err).putLong("tl", System.currentTimeMillis()).apply();
        if (err.isEmpty() && on(c, "dt", true)) armDismiss(c, slot, System.currentTimeMillis() + secs * 1000L + 2500);
    }

    static void armDismiss(Context c, int slot, long at) {
        set(c, at, PendingIntent.getBroadcast(c, slot, new Intent(c, T.class).setAction(DISMISS),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
    }

    static void dismissTimers(Context c) {
        try {
            c.startActivity(new Intent(AlarmClock.ACTION_DISMISS_TIMER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ignored) {
            // Some Clock apps don't support ACTION_DISMISS_TIMER; silently ignore instead of nagging
        }
    }

    // ---------- countdown / iqamah notification ----------
    static void note(Context c, String title, String text, long when, boolean down, long timeoutMs, int color) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("rem", "Prayer reminders", NotificationManager.IMPORTANCE_LOW));
        Notification.Builder b = new Notification.Builder(c, "rem")
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setColor(color)
                .setColorized(true)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setWhen(when)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(down)
                .setTimeoutAfter(Math.max(1000, timeoutMs))
                .setContentIntent(PendingIntent.getActivity(c, 0, new Intent(c, M.class), PendingIntent.FLAG_IMMUTABLE));
        nm.notify(NOTE, b.build());
    }

    static void cancelNote(Context c) { c.getSystemService(NotificationManager.class).cancel(NOTE); }

    // ---------- Do Not Disturb ----------
    static void dndOn(Context c, long until) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (!on(c, "dnd", false) || !nm.isNotificationPolicyAccessGranted()) return;
        SharedPreferences p = sp(c);
        if (!p.getBoolean("dndon", false)) {
            if (nm.getCurrentInterruptionFilter() != NotificationManager.INTERRUPTION_FILTER_ALL) return;
            p.edit().putBoolean("dndon", true).apply();
        }
        p.edit().putLong("dnduntil", Math.max(p.getLong("dnduntil", 0), until)).apply();
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY);
    }

    static void dndOff(Context c) {
        SharedPreferences p = sp(c);
        if (!p.getBoolean("dndon", false) || System.currentTimeMillis() < p.getLong("dnduntil", 0) - 1000) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm.isNotificationPolicyAccessGranted()) nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL);
        p.edit().putBoolean("dndon", false).apply();
    }

    static String fmt(Context c, String hm) {
        if (!on(c, "h12", true)) return hm;
        int h = Integer.parseInt(hm.substring(0, 2));
        return (h % 12 == 0 ? 12 : h % 12) + hm.substring(2) + (h < 12 ? " AM" : " PM");
    }

    // ---------- lifecycle ----------
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(U.BG);
        getWindow().setNavigationBarColor(U.BG);
        ensureTimes(this);

        mainV = buildMain();
        confV = buildConfig();
        setContentView(mainV);

        after(this);
        draw();
    }

    final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!inConf) draw();
            else updatePermBadges();
            mainV.postDelayed(this, 1000);
        }
    };

    @Override protected void onResume() {
        super.onResume();
        ensureTimes(this);
        mainV.removeCallbacks(tick);
        mainV.post(tick);
    }

    @Override protected void onPause() {
        super.onPause();
        mainV.removeCallbacks(tick);
        if (inConf) after(this);
    }

    @Override public void onBackPressed() {
        if (inConf) showConfig(false);
        else super.onBackPressed();
    }

    void showConfig(boolean open) {
        inConf = open;
        setContentView(open ? confV : mainV);
        if (open) {
            gates();
            updatePermBadges();
        } else {
            after(this);
            draw();
        }
    }

    // ---------- main screen UI ----------
    View buildMain() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(U.BG);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(U.dp(this, 18), U.dp(this, 14), U.dp(this, 18), U.dp(this, 24));

        // 1. Top Header
        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hdrLp = U.rowLp(this, 16);
        hdr.setLayoutParams(hdrLp);

        LinearLayout hdrLeft = new LinearLayout(this);
        hdrLeft.setOrientation(LinearLayout.VERTICAL);

        LinearLayout locRow = new LinearLayout(this);
        locRow.setOrientation(LinearLayout.HORIZONTAL);
        locRow.setGravity(Gravity.CENTER_VERTICAL);
        View dot = new View(this);
        dot.setBackground(U.round(U.ACCENT, 0, U.dp(this, 4)));
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(U.dp(this, 8), U.dp(this, 8));
        dotLp.rightMargin = U.dp(this, 8);
        locRow.addView(dot, dotLp);
        locRow.addView(U.txt(this, "Adirampattinam  •  IST", 13f, U.ACCENT_TXT, true));
        hdrLeft.addView(locRow);

        LinearLayout dateRow = new LinearLayout(this);
        dateRow.setOrientation(LinearLayout.HORIZONTAL);
        dateRow.setGravity(Gravity.CENTER_VERTICAL);
        dateRow.setPadding(0, U.dp(this, 4), 0, 0);
        hdrDate = U.txt(this, "", 19f, U.TXT, true);
        dateRow.addView(hdrDate);
        hdrJumuah = U.pill(this, "Jumu'ah", 0x26FBBF24, 0x66FBBF24, 0xFFFBBF24, 11f);
        LinearLayout.LayoutParams jumLp = new LinearLayout.LayoutParams(-2, -2);
        jumLp.leftMargin = U.dp(this, 8);
        hdrJumuah.setVisibility(View.GONE);
        dateRow.addView(hdrJumuah, jumLp);
        hdrLeft.addView(dateRow);

        hdr.addView(hdrLeft, new LinearLayout.LayoutParams(0, -2, 1));

        ImageView gear = new ImageView(this);
        gear.setImageResource(R.drawable.ic_settings);
        gear.setPadding(U.dp(this, 11), U.dp(this, 11), U.dp(this, 11), U.dp(this, 11));
        gear.setBackground(U.ripple(this, U.CARD, U.STROKE, 14));
        gear.setContentDescription("Settings");
        gear.setOnClickListener(v -> showConfig(true));
        hdr.addView(gear, new LinearLayout.LayoutParams(U.dp(this, 44), U.dp(this, 44)));
        content.addView(hdr);

        // 2. Hero Card
        heroCard = new LinearLayout(this);
        heroCard.setOrientation(LinearLayout.VERTICAL);
        heroCard.setPadding(U.dp(this, 20), U.dp(this, 18), U.dp(this, 20), U.dp(this, 18));
        heroCard.setLayoutParams(U.rowLp(this, 14));

        LinearLayout heroTop = new LinearLayout(this);
        heroTop.setOrientation(LinearLayout.HORIZONTAL);
        heroTop.setGravity(Gravity.CENTER_VERTICAL);
        heroBadge = U.pill(this, "NEXT PRAYER", U.ACCENT_SOFT, 0, U.ACCENT_TXT, 10.5f);
        heroBadge.setLetterSpacing(0.06f);
        heroTop.addView(heroBadge);
        heroTop.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        heroMeta = U.txt(this, "", 12.5f, U.TXT_DIM, false);
        heroTop.addView(heroMeta);
        heroCard.addView(heroTop);

        heroName = U.txt(this, "", 28f, U.TXT, true);
        heroName.setPadding(0, U.dp(this, 10), 0, 0);
        heroCard.addView(heroName);

        LinearLayout cdRow = new LinearLayout(this);
        cdRow.setOrientation(LinearLayout.HORIZONTAL);
        cdRow.setGravity(Gravity.BOTTOM);
        cdRow.setPadding(0, U.dp(this, 2), 0, U.dp(this, 10));
        heroCountdown = U.txt(this, "00:00", 36f, U.TXT, true);
        heroCountdown.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        cdRow.addView(heroCountdown);
        heroSub = U.txt(this, "  until Azaan", 13f, U.TXT_DIM, false);
        heroSub.setPadding(0, 0, 0, U.dp(this, 5));
        cdRow.addView(heroSub);
        heroCard.addView(cdRow);

        heroIqamahPill = U.pill(this, "", U.ACCENT_SOFT, 0x5510B981, U.ACCENT_TXT, 12f);
        heroIqamahPill.setVisibility(View.GONE);
        LinearLayout.LayoutParams iqPillLp = new LinearLayout.LayoutParams(-2, -2);
        iqPillLp.bottomMargin = U.dp(this, 12);
        heroCard.addView(heroIqamahPill, iqPillLp);

        FrameLayout progWrap = new FrameLayout(this);
        heroProgTrack = new View(this);
        heroProgTrack.setBackground(U.round(0x26FFFFFF, 0, U.dp(this, 3)));
        progWrap.addView(heroProgTrack, new FrameLayout.LayoutParams(-1, U.dp(this, 5)));
        heroProgFill = new View(this);
        heroProgFill.setBackground(U.round(U.ACCENT, 0, U.dp(this, 3)));
        progWrap.addView(heroProgFill, new FrameLayout.LayoutParams(0, U.dp(this, 5)));
        heroCard.addView(progWrap);
        content.addView(heroCard);

        // 3. Actionable Permission / Alert Banner (only shown if needed)
        alertCard = new LinearLayout(this);
        alertCard.setOrientation(LinearLayout.HORIZONTAL);
        alertCard.setGravity(Gravity.CENTER_VERTICAL);
        alertCard.setBackground(U.ripple(this, U.WARN_BG, U.WARN_STROKE, 16));
        alertCard.setPadding(U.dp(this, 16), U.dp(this, 12), U.dp(this, 14), U.dp(this, 12));
        alertCard.setLayoutParams(U.rowLp(this, 14));
        alertCard.setVisibility(View.GONE);
        alertCard.setOnClickListener(v -> { if (pendingAlertClick != null) pendingAlertClick.run(); });

        LinearLayout alertTxt = new LinearLayout(this);
        alertTxt.setOrientation(LinearLayout.VERTICAL);
        alertTitle = U.txt(this, "", 13.5f, U.WARN_TXT, true);
        alertBody = U.txt(this, "", 12f, U.TXT_DIM, false);
        alertBody.setPadding(0, U.dp(this, 2), 0, 0);
        alertTxt.addView(alertTitle);
        alertTxt.addView(alertBody);
        alertCard.addView(alertTxt, new LinearLayout.LayoutParams(0, -2, 1));

        alertAction = U.pill(this, "Fix", U.WARN_BG, U.WARN_STROKE, U.WARN_TXT, 11.5f);
        LinearLayout.LayoutParams aaLp = new LinearLayout.LayoutParams(-2, -2);
        aaLp.leftMargin = U.dp(this, 10);
        alertCard.addView(alertAction, aaLp);
        content.addView(alertCard);

        // 4. Today's Timetable Card
        LinearLayout schedCard = U.card(this);
        schedCard.setPadding(U.dp(this, 8), U.dp(this, 14), U.dp(this, 8), U.dp(this, 8));
        schedCard.setLayoutParams(U.rowLp(this, 14));

        LinearLayout schedHdr = new LinearLayout(this);
        schedHdr.setOrientation(LinearLayout.HORIZONTAL);
        schedHdr.setPadding(U.dp(this, 10), 0, U.dp(this, 10), U.dp(this, 10));
        TextView shL = U.txt(this, "TODAY'S TIMETABLE", 11f, U.TXT_MUTED, true);
        shL.setLetterSpacing(0.08f);
        TextView shR = U.txt(this, "AZAAN  •  IQAMAH", 11f, U.TXT_MUTED, true);
        shR.setLetterSpacing(0.08f);
        schedHdr.addView(shL, new LinearLayout.LayoutParams(0, -2, 1));
        schedHdr.addView(shR);
        schedCard.addView(schedHdr);

        for (int i = 0; i < 5; i++) {
            if (i > 0) schedCard.addView(U.divider(this));
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(U.dp(this, 10), U.dp(this, 11), U.dp(this, 12), U.dp(this, 11));

            View bar = new View(this);
            bar.setBackground(U.round(col(i), 0, U.dp(this, 3)));
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(U.dp(this, 4), U.dp(this, 30));
            bLp.rightMargin = U.dp(this, 12);
            r.addView(bar, bLp);

            LinearLayout nameWrap = new LinearLayout(this);
            nameWrap.setOrientation(LinearLayout.HORIZONTAL);
            nameWrap.setGravity(Gravity.CENTER_VERTICAL);
            TextView nm = U.txt(this, P.N[i], 16f, U.TXT, false);
            TextView tag = U.pill(this, "NEXT", U.ACCENT_SOFT, 0, U.ACCENT_TXT, 10f);
            tag.setVisibility(View.GONE);
            LinearLayout.LayoutParams tagLp = new LinearLayout.LayoutParams(-2, -2);
            tagLp.leftMargin = U.dp(this, 8);
            nameWrap.addView(nm);
            nameWrap.addView(tag, tagLp);
            r.addView(nameWrap, new LinearLayout.LayoutParams(0, -2, 1));

            LinearLayout timesCol = new LinearLayout(this);
            timesCol.setOrientation(LinearLayout.VERTICAL);
            timesCol.setGravity(Gravity.END);
            TextView az = U.txt(this, "", 16f, U.TXT, true);
            az.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            TextView iq = U.txt(this, "", 11.5f, U.TXT_MUTED, false);
            iq.setPadding(0, U.dp(this, 2), 0, 0);
            timesCol.addView(az);
            timesCol.addView(iq);
            r.addView(timesCol);

            pRows[i] = r;
            pBars[i] = bar;
            pNames[i] = nm;
            pTags[i] = tag;
            pAzaan[i] = az;
            pIqamah[i] = iq;
            schedCard.addView(r);
        }

        tomorrowDivider = U.divider(this);
        tomorrowDivider.setVisibility(View.GONE);
        schedCard.addView(tomorrowDivider);
        tomorrowRow = new LinearLayout(this);
        tomorrowRow.setOrientation(LinearLayout.HORIZONTAL);
        tomorrowRow.setGravity(Gravity.CENTER_VERTICAL);
        tomorrowRow.setPadding(U.dp(this, 14), U.dp(this, 11), U.dp(this, 12), U.dp(this, 10));
        tomorrowRow.setVisibility(View.GONE);
        TextView tmLbl = U.txt(this, "Tomorrow's Fajr", 13.5f, U.ACCENT_TXT, true);
        tomorrowTime = U.txt(this, "", 14f, U.TXT, true);
        tomorrowTime.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tomorrowRow.addView(tmLbl, new LinearLayout.LayoutParams(0, -2, 1));
        tomorrowRow.addView(tomorrowTime);
        schedCard.addView(tomorrowRow);
        content.addView(schedCard);

        // 5. Last Third of Night Card (optional)
        l3Card = U.card(this);
        l3Card.setOrientation(LinearLayout.HORIZONTAL);
        l3Card.setGravity(Gravity.CENTER_VERTICAL);
        l3Card.setPadding(U.dp(this, 16), U.dp(this, 14), U.dp(this, 16), U.dp(this, 14));
        l3Card.setLayoutParams(U.rowLp(this, 14));
        l3Card.setVisibility(View.GONE);

        View l3Bar = new View(this);
        l3Bar.setBackground(U.round(col(5), 0, U.dp(this, 3)));
        LinearLayout.LayoutParams l3bLp = new LinearLayout.LayoutParams(U.dp(this, 4), U.dp(this, 28));
        l3bLp.rightMargin = U.dp(this, 12);
        l3Card.addView(l3Bar, l3bLp);

        LinearLayout l3LeftCol = new LinearLayout(this);
        l3LeftCol.setOrientation(LinearLayout.VERTICAL);
        l3LeftCol.addView(U.txt(this, "Last 1/3 of Night", 15f, U.TXT, true));
        l3Left = U.txt(this, "", 12f, U.TXT_DIM, false);
        l3LeftCol.addView(l3Left);
        l3Card.addView(l3LeftCol, new LinearLayout.LayoutParams(0, -2, 1));
        l3Time = U.txt(this, "", 16f, col(5), true);
        l3Time.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        l3Card.addView(l3Time);
        content.addView(l3Card);

        // 6. Subtle status footer
        footerText = U.txt(this, "", 12f, U.TXT_MUTED, false);
        footerText.setGravity(Gravity.CENTER);
        footerText.setPadding(U.dp(this, 8), U.dp(this, 4), U.dp(this, 8), U.dp(this, 8));
        footerText.setOnClickListener(v -> showConfig(true));
        content.addView(footerText);

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.addView(content);
        root.addView(sv, new LinearLayout.LayoutParams(-1, -1));

        applyInsets(root);
        return root;
    }

    void draw() {
        List<String> l = lines(this);
        long now = System.currentTimeMillis();
        LocalDate d = Instant.ofEpochMilli(now).atZone(P.Z).toLocalDate();
        String[] r = P.row(l, d);

        hdrDate.setText(d.format(DATE_FMT));
        hdrJumuah.setVisibility(d.getDayOfWeek() == DayOfWeek.FRIDAY ? View.VISIBLE : View.GONE);

        long[] st = P.state(l, now);
        int cur = (int) st[0], nx = (int) st[1];
        long nextMs = st[2], prevMs = st[3];
        boolean afterIshaToday = (P.at(d, r[5]) <= now);

        int accent = col(nx);
        heroCard.setBackground(U.heroBg(this, accent));
        heroBadge.setText(afterIshaToday ? "TOMORROW • FAJR" : "NEXT PRAYER");
        heroBadge.setTextColor(accent);
        heroBadge.setBackground(U.round(U.blend(U.CARD, accent, 0.22f), 0, U.dp(this, 99)));

        String nxHm = P.hm(nextMs);
        String nxIqHm = P.addMinutesHm(nxHm, iq(this, nx));
        heroMeta.setText(fmt(this, nxHm) + "  •  Iqamah " + fmt(this, nxIqHm));
        heroName.setText(P.nameAt(nx, nextMs));
        heroCountdown.setText(P.leftClock(nextMs - now));

        long curStart = P.at(d, r[cur + 1]);
        if (now < P.at(d, r[1])) curStart = P.at(d.minusDays(1), P.row(l, d.minusDays(1))[5]);
        long curIqEnd = curStart + iq(this, cur) * 60000L;
        if (now >= curStart && now < curIqEnd) {
            heroIqamahPill.setVisibility(View.VISIBLE);
            heroIqamahPill.setText(P.nameAt(cur, curStart) + " Iqamah in " + P.left(curIqEnd - now));
        } else {
            heroIqamahPill.setVisibility(View.GONE);
        }

        // Update progress bar
        heroProgFill.setBackground(U.round(accent, 0, U.dp(this, 3)));
        int trackW = heroProgTrack.getWidth();
        if (trackW > 0 && nextMs > prevMs) {
            float frac = Math.max(0.02f, Math.min(1f, (float) (now - prevMs) / (float) (nextMs - prevMs)));
            ViewGroup.LayoutParams lp = heroProgFill.getLayoutParams();
            lp.width = Math.round(trackW * frac);
            heroProgFill.setLayoutParams(lp);
        } else if (trackW == 0) {
            heroProgTrack.post(this::draw);
        }

        // Today's 5 prayers
        for (int i = 0; i < 5; i++) {
            long pMs = P.at(d, r[i + 1]);
            boolean isNext = !afterIshaToday && (i == nx);
            boolean isNowWin = (now >= pMs && now < pMs + iq(this, i) * 60000L);
            boolean passed = pMs <= now && !isNowWin;

            pRows[i].setBackground(isNext ? U.round(U.CARD_HI, U.blend(U.STROKE, col(i), 0.35f), U.dp(this, 14)) : null);
            pRows[i].setAlpha(passed ? 0.48f : 1f);

            pNames[i].setText(P.name(i, d));
            pNames[i].setTextColor(isNext ? U.TXT : (passed ? U.TXT_DIM : U.TXT));
            pNames[i].setTypeface(isNext || isNowWin ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);

            if (isNowWin) {
                pTags[i].setVisibility(View.VISIBLE);
                pTags[i].setText("IQAMAH");
                pTags[i].setTextColor(U.ACCENT_TXT);
                pTags[i].setBackground(U.round(U.ACCENT_SOFT, 0, U.dp(this, 99)));
            } else if (isNext) {
                pTags[i].setVisibility(View.VISIBLE);
                pTags[i].setText("NEXT");
                pTags[i].setTextColor(col(i));
                pTags[i].setBackground(U.round(U.blend(U.CARD, col(i), 0.20f), 0, U.dp(this, 99)));
            } else {
                pTags[i].setVisibility(View.GONE);
            }

            pAzaan[i].setText(fmt(this, r[i + 1]));
            pAzaan[i].setTextColor(isNext ? col(i) : U.TXT);
            pIqamah[i].setText("Iqamah " + fmt(this, P.addMinutesHm(r[i + 1], iq(this, i))));
        }

        // Tomorrow's Fajr after Isha
        tomorrowDivider.setVisibility(afterIshaToday ? View.VISIBLE : View.GONE);
        tomorrowRow.setVisibility(afterIshaToday ? View.VISIBLE : View.GONE);
        if (afterIshaToday) {
            String tFajr = P.row(l, d.plusDays(1))[1];
            tomorrowTime.setText(fmt(this, tFajr) + "  (" + fmt(this, P.addMinutesHm(tFajr, iq(this, 0))) + ")");
        }

        // Last 1/3 of Night
        boolean showL3 = on(this, "l3", false);
        l3Card.setVisibility(showL3 ? View.VISIBLE : View.GONE);
        if (showL3) {
            long q = P.lastThird(l, now);
            l3Time.setText(fmt(this, P.hm(q)));
            l3Left.setText(q > now ? "Starts in " + P.left(q - now) : "Tahajjud window active");
        }

        // Footer summary
        String preTxt = (on(this, "tp", true) || on(this, "np", true)) ? "Pre-Azaan " + val(this, "lead", 20, 1, 180) + "m" : "Alerts off";
        String timerTxt = on(this, "tp", true) ? "Clock Timer On" : "Clock Timer Off";
        String dndTxt = on(this, "dnd", false) ? "DND " + val(this, "dndb", 5, 1, 120) + "m/" + val(this, "dnda", 35, 1, 120) + "m" : "DND Off";
        footerText.setText(preTxt + "  •  " + timerTxt + "  •  " + dndTxt + "\nSiddiq Palli Timetable • Tap to configure");

        updateAlertBanner();
    }

    void updateAlertBanner() {
        boolean needNotif = Build.VERSION.SDK_INT >= 33
                && (on(this, "np", true) || on(this, "ti", true) || on(this, "ka", false))
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED;
        boolean needOverlay = (on(this, "tp", true) || on(this, "ip", false)) && !Settings.canDrawOverlays(this);
        boolean needExact = Build.VERSION.SDK_INT >= 31 && !getSystemService(AlarmManager.class).canScheduleExactAlarms();
        boolean needDnd = on(this, "dnd", false) && !getSystemService(NotificationManager.class).isNotificationPolicyAccessGranted();
        String te = sp(this).getString("te", "");

        if (needNotif) {
            alertCard.setVisibility(View.VISIBLE);
            alertTitle.setText("Notifications disabled");
            alertBody.setText("Allow notifications to see countdown & iqamah alerts");
            alertAction.setText("Allow");
            pendingAlertClick = this::askNotif;
        } else if (needOverlay) {
            alertCard.setVisibility(View.VISIBLE);
            alertTitle.setText("Clock timer needs permission");
            alertBody.setText("Allow 'Display over other apps' so timers can start automatically");
            alertAction.setText("Allow");
            pendingAlertClick = () -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
        } else if (needExact) {
            alertCard.setVisibility(View.VISIBLE);
            alertTitle.setText("Exact alarms restricted");
            alertBody.setText("Allow exact alarms so prayer reminders fire on time");
            alertAction.setText("Allow");
            pendingAlertClick = () -> {
                if (Build.VERSION.SDK_INT >= 31)
                    startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName())));
            };
        } else if (needDnd) {
            alertCard.setVisibility(View.VISIBLE);
            alertTitle.setText("Do Not Disturb access needed");
            alertBody.setText("Grant access to silence your phone around prayer times");
            alertAction.setText("Allow");
            pendingAlertClick = () -> startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
        } else if (!te.isEmpty()) {
            alertCard.setVisibility(View.VISIBLE);
            alertTitle.setText("Reminder notice");
            alertBody.setText(te);
            alertAction.setText("Clear");
            pendingAlertClick = () -> { sp(this).edit().putString("te", "").apply(); updateAlertBanner(); };
        } else {
            alertCard.setVisibility(View.GONE);
            pendingAlertClick = null;
        }
    }

    // ---------- settings screen UI ----------
    View buildConfig() {
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(U.BG);

        // Top Bar
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(U.CARD);
        topBar.setPadding(U.dp(this, 10), U.dp(this, 10), U.dp(this, 16), U.dp(this, 10));

        ImageView backBtn = new ImageView(this);
        backBtn.setImageResource(R.drawable.ic_back);
        backBtn.setPadding(U.dp(this, 10), U.dp(this, 10), U.dp(this, 10), U.dp(this, 10));
        backBtn.setBackground(U.ripple(this, 0, 0, 12));
        backBtn.setContentDescription("Back");
        backBtn.setOnClickListener(v -> showConfig(false));
        topBar.addView(backBtn, new LinearLayout.LayoutParams(U.dp(this, 44), U.dp(this, 44)));

        TextView title = U.txt(this, "Settings", 19f, U.TXT, true);
        title.setPadding(U.dp(this, 8), 0, 0, 0);
        topBar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        topBar.addView(U.pill(this, "Adirai • IST", U.ACCENT_SOFT, 0, U.ACCENT_TXT, 11f));
        outer.addView(topBar);

        View topDiv = new View(this);
        topDiv.setBackgroundColor(U.STROKE);
        outer.addView(topDiv, new LinearLayout.LayoutParams(-1, Math.max(1, U.dp(this, 1))));

        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(U.dp(this, 16), U.dp(this, 4), U.dp(this, 16), U.dp(this, 32));

        // 1. Display
        f.addView(U.sectionLabel(this, "Display"));
        LinearLayout dispCard = U.card(this);
        dispCard.addView(segmentedRow("h12", true, "Time format", "12-hour", "24-hour"));
        dispCard.addView(U.divider(this));
        dispCard.addView(switchRow("l3", false, "Show Last 1/3 of Night", "Display Tahajjud start time on the main screen"));
        f.addView(dispCard);

        // 2. Pre-Azaan Countdown
        f.addView(U.sectionLabel(this, "Pre-Azaan Countdown"));
        LinearLayout preCard = U.card(this);
        leadRow = stepperRow("lead", 20, 1, 180, "Countdown lead time", "Minutes before each azaan");
        preCard.addView(leadRow);
        preCard.addView(U.divider(this));
        preCard.addView(switchRow("tp", true, "Clock app timer", "Starts a countdown timer in your Clock app"));
        preCard.addView(U.divider(this));
        preCard.addView(switchRow("np", true, "Countdown notification", "Live color-coded countdown in notifications"));
        preCard.addView(U.divider(this));
        preCard.addView(switchRow("l3r", false, "Last 1/3 of night reminder", "Also run countdown before the last third"));
        f.addView(preCard);

        // 3. Iqamah
        f.addView(U.sectionLabel(this, "Iqamah (After Azaan)"));
        LinearLayout iqCard = U.card(this);
        iqCard.addView(switchRow("ti", true, "Iqamah stopwatch notification", "Counts up from azaan until iqamah time"));
        iqCard.addView(U.divider(this));
        iqCard.addView(switchRow("ip", false, "Second Clock timer for Iqamah", "Enable if your Clock app doesn't count up after ending"));
        iqCard.addView(U.divider(this));
        iqRow = iqBox();
        iqCard.addView(iqRow);
        f.addView(iqCard);

        // 4. Clock Timers
        f.addView(U.sectionLabel(this, "Clock Timers"));
        LinearLayout clkCard = U.card(this);
        dtBox = switchRow("dt", true, "Auto-dismiss ringing timers", "Silences at azaan and clears once iqamah time ends");
        clkCard.addView(dtBox);
        clkCard.addView(U.divider(this));
        ovBadge = U.pill(this, "", U.ACCENT_SOFT, 0, U.ACCENT_TXT, 11f);
        clkCard.addView(permRow("Display over other apps", "Required to launch Clock timers from background", ovBadge,
                v -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())))));
        f.addView(clkCard);

        // 5. Do Not Disturb
        f.addView(U.sectionLabel(this, "Auto Do Not Disturb"));
        LinearLayout dndCard = U.card(this);
        dndCard.addView(switchRow("dnd", false, "Silence phone around prayers", "Automatically turns DND on and off for each prayer"));
        dndCard.addView(U.divider(this));
        dndbRow = stepperRow("dndb", 5, 1, 120, "Turn on before Azaan", "Minutes before azaan");
        dndCard.addView(dndbRow);
        dndCard.addView(U.divider(this));
        dndaRow = stepperRow("dnda", 35, 1, 120, "Turn off after Azaan", "Minutes after azaan");
        dndCard.addView(dndaRow);
        dndCard.addView(U.divider(this));
        dndBadge = U.pill(this, "", U.ACCENT_SOFT, 0, U.ACCENT_TXT, 11f);
        dndCard.addView(permRow("Do Not Disturb access", "System permission to toggle DND", dndBadge,
                v -> startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))));
        f.addView(dndCard);

        // 6. Home Screen Widget
        f.addView(U.sectionLabel(this, "Home Screen Widget"));
        LinearLayout widCard = U.card(this);
        widCard.addView(switchRow("wcd", true, "Show countdown on widget", "Live countdown under the next prayer"));
        widCard.addView(U.divider(this));
        widCard.addView(switchRow("wl3", false, "Show Last 1/3 on widget", "Appears when widget height has extra room"));
        f.addView(widCard);

        // 7. Reliability & Permissions
        f.addView(U.sectionLabel(this, "Reliability & Background"));
        LinearLayout relCard = U.card(this);
        batBadge = U.pill(this, "", U.ACCENT_SOFT, 0, U.ACCENT_TXT, 11f);
        relCard.addView(permRow("Battery optimization", "Set to Unrestricted so alarms aren't delayed", batBadge,
                v -> startActivity(ignoring()
                        ? new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        : new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName())))));

        if (Build.VERSION.SDK_INT >= 33) {
            relCard.addView(U.divider(this));
            notifBadge = U.pill(this, "", U.ACCENT_SOFT, 0, U.ACCENT_TXT, 11f);
            relCard.addView(permRow("Notifications", "Required for countdown & iqamah alerts", notifBadge, v -> askNotif()));
        }
        if (Build.VERSION.SDK_INT >= 31) {
            relCard.addView(U.divider(this));
            exactBadge = U.pill(this, "", U.ACCENT_SOFT, 0, U.ACCENT_TXT, 11f);
            relCard.addView(permRow("Exact alarms", "Ensures reminders fire at the exact second", exactBadge,
                    v -> startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName())))));
        }

        relCard.addView(U.divider(this));
        relCard.addView(switchRow("ka", false, "Keep-alive notification", "Low-priority service to keep Android from killing alarms"));
        relCard.addView(U.divider(this));
        kaBtn = permRow("Keep-alive notification settings", "Hide or customize the persistent notification channel", null, v -> {
            keepChannel(this);
            startActivity(new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())
                    .putExtra(Settings.EXTRA_CHANNEL_ID, "keep"));
        });
        relCard.addView(kaBtn);
        f.addView(relCard);

        // 8. Test & About
        f.addView(U.sectionLabel(this, "Test & Timetable"));
        LinearLayout testCard = U.card(this);
        testCard.setPadding(U.dp(this, 14), U.dp(this, 14), U.dp(this, 14), U.dp(this, 14));

        TextView btnTestCd = U.actionBtn(this, "Test Countdown (fires in 10s)", true, v -> {
            askNotif();
            long n = System.currentTimeMillis();
            arm(this, n + 10000, 0, "Test", n + 40000, 2);
            testStatus.setVisibility(View.VISIBLE);
            testStatus.setText("Test countdown armed! Go to your home screen now — it will fire in 10 seconds.");
        });
        testCard.addView(btnTestCd, U.rowLp(this, 10));

        TextView btnTestIq = U.actionBtn(this, "Test Iqamah Stopwatch (1 min)", false, v -> {
            askNotif();
            note(this, "Iqamah • Test", "Testing 1 minute stopwatch", System.currentTimeMillis(), false, 60000, col(2));
            testStatus.setVisibility(View.VISIBLE);
            testStatus.setText("Iqamah test notification posted. Check your notification shade.");
        });
        testCard.addView(btnTestIq);

        testStatus = U.txt(this, "", 12f, U.ACCENT_TXT, false);
        testStatus.setPadding(U.dp(this, 4), U.dp(this, 10), U.dp(this, 4), 0);
        testStatus.setVisibility(View.GONE);
        testCard.addView(testStatus);
        f.addView(testCard);

        LinearLayout aboutCard = U.card(this);
        aboutCard.setPadding(U.dp(this, 16), U.dp(this, 14), U.dp(this, 16), U.dp(this, 14));
        LinearLayout.LayoutParams abLp = new LinearLayout.LayoutParams(-1, -2);
        abLp.topMargin = U.dp(this, 12);
        aboutCard.addView(U.txt(this, "Adirampattinam Siddiq Palli Timetable", 14f, U.TXT, true));
        TextView abBody = U.txt(this,
                "100% offline built-in timetable (sheet dated 14-08-1972, 10.21°N 79.25°E, IST). "
                + "Dhuhr is fixed at 12:30 all year; Shafi'i Asr is calculated from solar zenith. "
                + "Default iqamah offsets: Fajr 30m, Dhuhr 20m, Asr 20m, Maghrib 7m, Isha 20m.",
                12.5f, U.TXT_DIM, false);
        abBody.setPadding(0, U.dp(this, 6), 0, 0);
        abBody.setLineSpacing(0, 1.25f);
        aboutCard.addView(abBody);
        f.addView(aboutCard, abLp);

        ScrollView sv = new ScrollView(this);
        sv.addView(f);
        outer.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));

        applyInsets(outer);
        return outer;
    }

    // ---------- config row builders ----------
    LinearLayout switchRow(final String key, boolean def, String title, String subtitle) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(U.dp(this, 16), U.dp(this, 13), U.dp(this, 16), U.dp(this, 13));

        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.addView(U.txt(this, title, 14.5f, U.TXT, false));
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = U.txt(this, subtitle, 12f, U.TXT_DIM, false);
            sub.setPadding(0, U.dp(this, 2), U.dp(this, 12), 0);
            tx.addView(sub);
        }
        r.addView(tx, new LinearLayout.LayoutParams(0, -2, 1));

        Switch sw = new Switch(this);
        U.styleSwitch(sw);
        sw.setChecked(on(this, key, def));
        sw.setOnCheckedChangeListener((v, isOn) -> {
            sp(this).edit().putBoolean(key, isOn).apply();
            if (isOn && (key.equals("np") || key.equals("ti") || key.equals("ka"))) askNotif();
            if (key.equals("ka")) keep(this);
            if (key.equals("dnd") && !isOn) {
                sp(this).edit().putLong("dnduntil", 0).apply();
                dndOff(this);
            }
            gates();
            W.all(this);
        });
        r.setOnClickListener(v -> { if (r.isEnabled()) sw.toggle(); });
        r.addView(sw);
        return r;
    }

    LinearLayout segmentedRow(final String key, boolean def, String label, String onLabel, String offLabel) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(U.dp(this, 16), U.dp(this, 13), U.dp(this, 16), U.dp(this, 13));
        r.addView(U.txt(this, label, 14.5f, U.TXT, false), new LinearLayout.LayoutParams(0, -2, 1));

        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setBackground(U.round(U.BG, U.STROKE, U.dp(this, 10)));
        seg.setPadding(U.dp(this, 3), U.dp(this, 3), U.dp(this, 3), U.dp(this, 3));

        TextView bOn = U.txt(this, onLabel, 12.5f, U.TXT, true);
        TextView bOff = U.txt(this, offLabel, 12.5f, U.TXT_DIM, true);
        for (TextView b : new TextView[]{bOn, bOff}) {
            b.setPadding(U.dp(this, 12), U.dp(this, 6), U.dp(this, 12), U.dp(this, 6));
            seg.addView(b);
        }

        Runnable paint = () -> {
            boolean isOn = on(this, key, def);
            bOn.setBackground(isOn ? U.round(U.ACCENT, 0, U.dp(this, 8)) : null);
            bOn.setTextColor(isOn ? 0xFF06281E : U.TXT_DIM);
            bOff.setBackground(!isOn ? U.round(U.ACCENT, 0, U.dp(this, 8)) : null);
            bOff.setTextColor(!isOn ? 0xFF06281E : U.TXT_DIM);
        };
        paint.run();

        bOn.setOnClickListener(v -> { sp(this).edit().putBoolean(key, true).apply(); paint.run(); W.all(this); });
        bOff.setOnClickListener(v -> { sp(this).edit().putBoolean(key, false).apply(); paint.run(); W.all(this); });
        r.addView(seg);
        return r;
    }

    LinearLayout stepperRow(final String key, int def, int min, int max, String label, String sub) {
        return stepperRow(key, def, min, max, label, sub, null, 0);
    }

    LinearLayout stepperRow(final String key, int def, int min, int max, String label, String sub, EditText[] holder, int holderIdx) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(U.dp(this, 16), U.dp(this, 11), U.dp(this, 14), U.dp(this, 11));

        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.addView(U.txt(this, label, 14.5f, U.TXT, false));
        if (sub != null && !sub.isEmpty()) {
            TextView s = U.txt(this, sub, 12f, U.TXT_DIM, false);
            s.setPadding(0, U.dp(this, 2), 0, 0);
            tx.addView(s);
        }
        r.addView(tx, new LinearLayout.LayoutParams(0, -2, 1));

        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setBackground(U.round(U.BG, U.STROKE, U.dp(this, 12)));

        TextView minus = U.txt(this, "−", 16f, U.TXT, true);
        minus.setGravity(Gravity.CENTER);
        minus.setBackground(U.ripple(this, 0, 0, 10));

        EditText e = new EditText(this);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setTextColor(U.TXT);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        e.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        e.setGravity(Gravity.CENTER);
        e.setBackground(null);
        e.setPadding(U.dp(this, 4), U.dp(this, 6), U.dp(this, 4), U.dp(this, 6));
        e.setText(String.valueOf(val(this, key, def, min, max)));
        if (holder != null) holder[holderIdx] = e;

        TextView plus = U.txt(this, "+", 16f, U.TXT, true);
        plus.setGravity(Gravity.CENTER);
        plus.setBackground(U.ripple(this, 0, 0, 10));

        e.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int n) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int n) {}
            @Override public void afterTextChanged(Editable s) {
                try {
                    int v = Math.max(min, Math.min(max, Integer.parseInt(s.toString().trim())));
                    sp(M.this).edit().putInt(key, v).apply();
                } catch (NumberFormatException ignored) {}
            }
        });

        minus.setOnClickListener(v -> {
            if (!r.isEnabled()) return;
            int cur = val(this, key, def, min, max);
            int next = Math.max(min, cur - 1);
            sp(this).edit().putInt(key, next).apply();
            e.setText(String.valueOf(next));
        });
        plus.setOnClickListener(v -> {
            if (!r.isEnabled()) return;
            int cur = val(this, key, def, min, max);
            int next = Math.min(max, cur + 1);
            sp(this).edit().putInt(key, next).apply();
            e.setText(String.valueOf(next));
        });

        pill.addView(minus, new LinearLayout.LayoutParams(U.dp(this, 34), U.dp(this, 34)));
        pill.addView(e, new LinearLayout.LayoutParams(U.dp(this, 42), -2));
        pill.addView(plus, new LinearLayout.LayoutParams(U.dp(this, 34), U.dp(this, 34)));
        r.addView(pill);
        return r;
    }

    LinearLayout iqBox() {
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < 5; i++) {
            b.addView(stepperRow("iq" + i, iqDef(i), 1, 180, P.N[i] + " iqamah", "Minutes after azaan", iqEdits, i));
        }
        TextView reset = U.txt(this, "Reset to Adirai defaults (30, 20, 20, 7, 20)", 12.5f, U.ACCENT_TXT, true);
        reset.setGravity(Gravity.CENTER);
        reset.setPadding(U.dp(this, 12), U.dp(this, 10), U.dp(this, 12), U.dp(this, 14));
        reset.setBackground(U.ripple(this, 0, 0, 10));
        reset.setOnClickListener(v -> {
            if (!b.isEnabled()) return;
            SharedPreferences.Editor ed = sp(this).edit();
            for (int i = 0; i < 5; i++) {
                ed.putInt("iq" + i, IQ_ADI[i]);
                if (iqEdits[i] != null) iqEdits[i].setText(String.valueOf(IQ_ADI[i]));
            }
            ed.apply();
        });
        b.addView(reset);
        return b;
    }

    LinearLayout permRow(String title, String sub, TextView badge, View.OnClickListener onClick) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(U.dp(this, 16), U.dp(this, 13), U.dp(this, 16), U.dp(this, 13));
        r.setBackground(U.ripple(this, 0, 0, 12));
        r.setOnClickListener(onClick);

        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.addView(U.txt(this, title, 14.5f, U.TXT, false));
        if (sub != null && !sub.isEmpty()) {
            TextView s = U.txt(this, sub, 12f, U.TXT_DIM, false);
            s.setPadding(0, U.dp(this, 2), U.dp(this, 10), 0);
            tx.addView(s);
        }
        r.addView(tx, new LinearLayout.LayoutParams(0, -2, 1));
        if (badge != null) r.addView(badge);
        return r;
    }

    void gates() {
        boolean tp = on(this, "tp", true), np = on(this, "np", true), d = on(this, "dnd", false);
        en(leadRow, tp || np);
        boolean ip = on(this, "ip", false);
        en(dtBox, tp || ip);
        en(iqRow, ip || on(this, "ti", true) || (tp && on(this, "dt", true)));
        en(dndbRow, d);
        en(dndaRow, d);
        en(kaBtn, on(this, "ka", false));
    }

    void updatePermBadges() {
        setBadge(ovBadge, Settings.canDrawOverlays(this), "Allowed", "Tap to allow");
        boolean dndOk = getSystemService(NotificationManager.class).isNotificationPolicyAccessGranted();
        setBadge(dndBadge, dndOk, "Allowed", "Tap to allow");
        setBadge(batBadge, ignoring(), "Unrestricted", "Tap to fix");
        if (notifBadge != null && Build.VERSION.SDK_INT >= 33) {
            setBadge(notifBadge, checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED,
                    "Allowed", "Tap to allow");
        }
        if (exactBadge != null && Build.VERSION.SDK_INT >= 31) {
            setBadge(exactBadge, getSystemService(AlarmManager.class).canScheduleExactAlarms(), "Allowed", "Tap to allow");
        }
    }

    void setBadge(TextView b, boolean ok, String okTxt, String warnTxt) {
        if (b == null) return;
        b.setText(ok ? okTxt : warnTxt);
        b.setTextColor(ok ? U.ACCENT_TXT : U.WARN_TXT);
        b.setBackground(U.round(ok ? U.ACCENT_SOFT : U.WARN_BG, ok ? 0 : U.WARN_STROKE, U.dp(this, 99)));
    }

    static void en(View v, boolean on) {
        v.setEnabled(on);
        v.setAlpha(on ? 1f : 0.38f);
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) en(((ViewGroup) v).getChildAt(i), on);
        }
    }

    boolean ignoring() { return getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName()); }

    void askNotif() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
    }

    void applyInsets(View root) {
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets;
        });
    }
}
