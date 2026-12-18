package io.rfsj.adiraiprayer;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class M extends Activity {
    static final String EVT = "io.rfsj.adiraiprayer.EVT";
    static final String EVT_RING = "io.rfsj.adiraiprayer.EVT_RING";
    static final String STOP = "io.rfsj.adiraiprayer.STOP";
    static final String SNOOZE = "io.rfsj.adiraiprayer.SNOOZE";
    static final String OVD = "io.rfsj.adiraiprayer.OVD";
    static final String TEST = "io.rfsj.adiraiprayer.TEST";
    static final String MINUTE = "io.rfsj.adiraiprayer.MINUTE";
    static final long STALE = 15 * 60000L;
    static final int RING_SLOTS = 12;
    static final int WATCHDOG_JOB = 77;
    static final int PICK_SOUND = 7;
    static final int NOTE = 100;
    static final int ALERT = 101;

    /** One accent colour per prayer (Fajr, Dhuhr/Jumu'ah, Asr, Maghrib, Isha) and Last 1/3. */
    static final int[] COL = {0xFF818CF8, 0xFFFBBF24, 0xFFFB923C, 0xFFF87171, 0xFF38BDF8, 0xFF2DD4BF};

    /** Adirampattinam local iqamah offsets (minutes after azaan): Fajr 30, Dhuhr 20, Asr 20, Maghrib 7, Isha 20. */
    static final int[] IQ_ADI = {30, 20, 20, 7, 20};

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("EEEE, d MMM yyyy", Locale.ENGLISH);

    // Main screen views
    View mainV, confV, menuV;
    ScrollView cfgSv;
    U.FitScroll mainSv;
    final java.util.Set<String> openSecs = new java.util.HashSet<>();
    boolean inConf, inMenu;
    int confSub;
    ImageView hdrMode;
    TextView hdrLoc, hdrDate, hdrJumuah;
    LinearLayout heroCard, alertCard, schedCard, l3Row;
    View l3Divider, tomorrowDivider;
    TextView heroBadge, heroMeta, heroName, heroCountdown, heroSub, heroIqamahPill;
    View heroProgTrack, heroProgFill;
    TextView alertTitle, alertBody, alertAction, schedTitle;
    LinearLayout[] pRows = new LinearLayout[5];
    final View[] stateBar = new View[6];
    final View[] muteBtn = new View[6];
    TextView[] pNames = new TextView[5], pTags = new TextView[5], pAzaan = new TextView[5], pIqamah = new TextView[5];
    final U.Grow[] pBox = new U.Grow[5];
    U.Grow exFill;
    TextView termT, termSt;
    int openK = -1, homeK = -1, pendingK = -1;
    float expP, expP0, expPivot;
    boolean expDrag, swiping, dragging;
    VelocityTracker vt;
    float dragX, dragY;
    BitmapDrawable pvSnap;
    int pvW, pvDir;
    ValueAnimator expAnim, homeAnim;
    LinearLayout tomorrowRow;
    TextView tomorrowTime, l3Time, l3Left;

    // Reminder card on the main screen
    View riChipsRow, azSoundRow, riSoundRow, iqSoundRow; // the sound rows live in Settings
    boolean setupAfterNotif, awaitingBattery;
    TextView[] riChips = new TextView[4];
    static final int[] RI_PRESETS = {5, 10, 15};
    int paintedChips;

    // Config screen views & dynamic rows
    View leadRow, dndbRow, dndaRow, cumRow, kaBtn;
    TextView dndBadge, batBadge, notifBadge, exactBadge, ovBadge, fsiBadge, kaBadge, testStatus;
    EditText[] iqEdits = new EditText[5];
    Runnable pendingAlertClick;

    // ---------- storage ----------
    static SharedPreferences sp(Context c) { return c.getSharedPreferences("p", 0); }

    static boolean on(Context c, String k, boolean def) { return sp(c).getBoolean(k, def); }

    static int val(Context c, String k, int def, int lo, int hi) { return Math.max(lo, Math.min(hi, sp(c).getInt(k, def))); }

    static long pre(Context c) { return val(c, "lead", 20, 1, 180) * 60000L; }

    static int iqDef(int i) { return IQ_ADI[Math.max(0, Math.min(4, i))]; }

    static int iq(Context c, int i) { return val(c, "iq" + i, iqDef(i), 1, 180); }

    static int[] iqAll(Context c) {
        int[] a = new int[5];
        for (int i = 0; i < 5; i++) a[i] = iq(c, i);
        return a;
    }

    /** True when alerts for prayer `i` (0..4) are enabled. */
    static boolean prayerOn(Context c, int i) { return (sp(c).getInt("pm", 31) >> i & 1) == 1; }

    /** True when prayer `i` (0..4) has been temporarily muted via Home long-press. */
    static boolean muted(Context c, int i) {
        return i >= 0 && i < 5 && sp(c).getLong("mu" + i, 0) > System.currentTimeMillis();
    }

    /** Minutes of warning before iqamah, or 0 when that reminder is switched off. */
    static int beforeIq(Context c) { return on(c, "ri", true) ? val(c, "rim", 5, 1, 60) : 0; }

    static int col(int idx) { return U.ink(COL[Math.max(0, Math.min(5, idx))]); }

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

    static Context app(Context c) {
        Context a = c.getApplicationContext();
        return a != null ? a : c;
    }

    static int ringReq(long fireAt, int kind, int idx) {
        long mins = fireAt / 60000L;
        int slotInWeek = (int) ((mins % 10080L + 10080L) % 10080L);
        return 1000 + slotInWeek * 18 + (idx % 6) * 3 + (kind == 5 ? 2 : kind == 4 ? 1 : 0);
    }

    private static void cancelReq(Context c, AlarmManager am, int req) {
        PendingIntent pi = PendingIntent.getBroadcast(c, req, new Intent(c, T.class).setAction(EVT_RING),
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (pi != null) {
            am.cancel(pi);
            pi.cancel();
        }
    }

    static boolean isArmed(Context c) {
        c = app(c);
        return isSlotArmed(c, sp(c).getLong("nra", 0), sp(c).getInt("nrq", -1));
    }

    private static boolean isSlotArmed(Context c, long at, int req) {
        long now = System.currentTimeMillis();
        if (at <= now - STALE || req < 0) return false;
        PendingIntent pi = PendingIntent.getBroadcast(c, req, new Intent(c, T.class).setAction(EVT_RING),
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (pi == null) return false;
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
            AlarmManager.AlarmClockInfo next = am.getNextAlarmClock();
            if (next == null || next.getTriggerTime() > at + 2000) return false;
        }
        return true;
    }

    static void scheduleRing(Context c) { scheduleRing(c, false); }

    // ---------- scheduling: 12 deterministic AlarmClock slots + silent maintenance + watchdog ----------
    static void scheduleRing(Context c, boolean force) {
        c = app(c);
        ensureTimes(c);
        long now = System.currentTimeMillis();
        long rk = sp(c).getLong("rk", now * 8 + 7);
        int pm = sp(c).getInt("pm", 31);
        int azMask = on(c, "az", true) ? pm : 0;
        int iqMask = on(c, "iqa", false) ? pm : 0;
        boolean l3r = on(c, "l3r", false);
        int biq = beforeIq(c);
        int beforeMask = biq > 0 ? pm : 0;
        int[] iqs = iqAll(c);
        List<String> l = lines(c);
        List<long[]> events = P.upcomingRings(l, rk, azMask, l3r, iqMask, iqs, biq, beforeMask, RING_SLOTS);
        while (!events.isEmpty() && events.get(0)[0] < now - STALE) {
            long[] skipped = events.get(0);
            rk = P.key(skipped[0], (int) skipped[1]);
            events = P.upcomingRings(l, rk, azMask, l3r, iqMask, iqs, biq, beforeMask, RING_SLOTS);
        }
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (!on(c, "req_mig", false)) {
            for (int r = 100; r < 100 + RING_SLOTS; r++) cancelReq(c, am, r);
            sp(c).edit().putBoolean("req_mig", true).commit();
            force = true;
        }
        String sig = azMask + "," + l3r + "," + iqMask + "," + biq + "," + beforeMask + "," + Arrays.toString(iqs);
        if (!sig.equals(sp(c).getString("sig", ""))) force = true;

        int[] reqs = new int[events.size()];
        Set<Integer> keepSet = new HashSet<>();
        StringBuilder reqList = new StringBuilder();
        for (int slot = 0; slot < events.size(); slot++) {
            long[] e = events.get(slot);
            int r = ringReq(e[0], (int) e[1], (int) e[2]);
            reqs[slot] = r;
            keepSet.add(r);
            if (slot > 0) reqList.append(',');
            reqList.append(r);
        }
        if (!events.isEmpty() && !isSlotArmed(c, events.get(0)[0], reqs[0])) force = true;

        String prevReqs = sp(c).getString("reqs", "");
        if (!prevReqs.isEmpty()) {
            for (String s : prevReqs.split(",")) {
                if (s.isEmpty()) continue;
                try {
                    int r = Integer.parseInt(s);
                    if (!keepSet.contains(r)) cancelReq(c, am, r);
                } catch (NumberFormatException ignored) {}
            }
        }

        boolean exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
        for (int slot = 0; slot < events.size(); slot++) {
            int req = reqs[slot];
            PendingIntent existing = force ? null : PendingIntent.getBroadcast(c, req,
                    new Intent(c, T.class).setAction(EVT_RING), PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
            if (existing == null) {
                long[] e = events.get(slot);
                String name = e[2] == 5 ? "Last third" : P.nameAt((int) e[2], e[3]);
                Intent i = new Intent(c, T.class).setAction(EVT_RING)
                        .putExtra("k", (int) e[1]).putExtra("n", name).putExtra("t", e[3]).putExtra("p", (int) e[2]).putExtra("e", e[0]);
                PendingIntent pi = PendingIntent.getBroadcast(c, req, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                long at = Math.max(e[0], now + 200 + slot * 50L);
                if (exact) am.setAlarmClock(new AlarmManager.AlarmClockInfo(at, open(c)), pi);
                else set(c, at, pi);
            }
        }
        SharedPreferences.Editor ed = sp(c).edit()
                .putLong("rk", rk)
                .putString("reqs", reqList.toString())
                .putString("sig", sig);
        if (!events.isEmpty()) {
            long[] first = events.get(0);
            String name = first[2] == 5 ? "Last third" : P.nameAt((int) first[2], first[3]);
            String label = first[1] == 5 ? name + " Iqamah now"
                    : first[1] == 4 ? name + " Iqamah"
                    : (first[2] == 5 ? name : name + " Azaan");
            ed.putLong("nra", first[0]).putString("nrn", label).putInt("nrq", reqs[0]).commit();
        } else {
            ed.remove("nra").remove("nrn").remove("nrq").commit();
        }
    }

    static void ensureWatchdog(Context c) {
        c = app(c);
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js != null && js.getPendingJob(WATCHDOG_JOB) == null) {
            JobInfo job = new JobInfo.Builder(WATCHDOG_JOB, new ComponentName(c, J.class))
                    .setPeriodic(30 * 60_000L)
                    .setPersisted(true)
                    .build();
            js.schedule(job);
        }
    }

    static void watchdog(Context c) {
        c = app(c);
        ensureTimes(c);
        ensureWatchdog(c);
        long now = System.currentTimeMillis();
        long nra = sp(c).getLong("nra", 0);
        if (nra <= 0 || (nra <= now - 90_000L && !L.running)) {
            schedule(c, now * 8 + 7);
        } else if (nra > now && !isArmed(c)) {
            scheduleRing(c, true);
            scheduleSilent(c);
        }
    }

    static void scheduleSilent(Context c) {
        ensureTimes(c);
        long now = System.currentTimeMillis();
        long sk = sp(c).getLong("sk", now * 8 + 7);
        boolean dnd = on(c, "dnd", false);
        long b = dnd ? val(c, "dndb", 5, 1, 120) * 60000L : 0;
        long a = dnd ? val(c, "dnda", 35, 1, 120) * 60000L : 0;
        int pm = sp(c).getInt("pm", 31);
        int azMask = on(c, "az", true) ? pm : 0;
        int iqMask = on(c, "iqa", false) ? pm : 0;
        long[] e = P.nextSilent(lines(c), sk, pre(c), on(c, "l3r", false), azMask, iqMask, b, a, iqAll(c));
        long at;
        Intent i = new Intent(c, T.class).setAction(EVT);
        if (e != null) {
            at = e[0];
            String name = e[2] == 5 ? "Last third" : P.nameAt((int) e[2], e[3]);
            i.putExtra("k", (int) e[1]).putExtra("n", name).putExtra("t", e[3]).putExtra("p", (int) e[2]).putExtra("e", at);
        } else {
            at = ym().plusMonths(1).atDay(1).atTime(0, 10).atZone(P.Z).toInstant().toEpochMilli();
            i.putExtra("k", 2).putExtra("n", "").putExtra("t", 0L).putExtra("p", 0).putExtra("e", at);
        }
        PendingIntent pi = PendingIntent.getBroadcast(c, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        set(c, Math.max(at, now + 200), pi);
    }

    static void set(Context c, long at, PendingIntent pi) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
    }

    static void minute(Context c, boolean on) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        PendingIntent pi = PendingIntent.getBroadcast(c, 3, new Intent(c, T.class).setAction(MINUTE),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (on) am.setRepeating(AlarmManager.RTC, (System.currentTimeMillis() / 60000 + 1) * 60000, 60000, pi);
        else am.cancel(pi);
    }

    static void schedule(Context c, long afterKey) {
        c = app(c);
        sp(c).edit().putLong("rk", afterKey).putLong("sk", afterKey).commit();
        scheduleRing(c, true);
        scheduleSilent(c);
        ensureWatchdog(c);
    }

    static void after(Context c) {
        c = app(c);
        schedule(c, System.currentTimeMillis() * 8 + 7);
        dndOff(c);
        W.all(c);
        keep(c);
    }

    static void afterSilent(Context c, long silentKey) {
        c = app(c);
        sp(c).edit().putLong("sk", silentKey).commit();
        scheduleSilent(c);
        watchdog(c);
        dndOff(c);
        W.all(c);
    }

    // ---------- keep-alive foreground notification ----------
    static void keepChannel(Context c) {
        c.getSystemService(NotificationManager.class)
                .createNotificationChannel(new NotificationChannel("keep", "Keep-alive (hide this one)", NotificationManager.IMPORTANCE_MIN));
    }

    static boolean isKeepHidden(Context c) {
        NotificationChannel ch = c.getSystemService(NotificationManager.class).getNotificationChannel("keep");
        return ch != null && ch.getImportance() == NotificationManager.IMPORTANCE_NONE;
    }

    static boolean areAlertsEnabled(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (!nm.areNotificationsEnabled()) return false;
        NotificationChannel rc = nm.getNotificationChannel("ringing_nv");
        return rc == null || rc.getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    static void keep(Context c) {
        try {
            Intent i = new Intent(c, S.class);
            if (on(c, "ka", false)) c.startForegroundService(i);
            else c.stopService(i);
        } catch (Exception ignored) {
            // Android 12+ may defer starting keep-alive from background unless battery is unrestricted
        }
    }

    // ---------- built-in countdown notification (silent, ticks by itself) ----------
    static void note(Context c, String title, String text, long when, long timeoutMs, int color) {
        note(c, title, text, when, timeoutMs, color, false, false);
    }

    /** up = counts the time since `when` instead of down to it; overlay = also shows a floating countdown and Dismiss action. */
    static void note(Context c, String title, String text, long when, long timeoutMs, int color, boolean up, boolean overlay) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("rem", "Prayer countdown", NotificationManager.IMPORTANCE_LOW));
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
                .setChronometerCountDown(!up)
                .setTimeoutAfter(Math.max(1000, timeoutMs))
                .setContentIntent(open(c));
        if (overlay || up) {
            b.addAction(new Notification.Action.Builder((Icon) null, "Dismiss", PendingIntent.getBroadcast(c, 6,
                    new Intent(c, T.class).setAction(OVD), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build());
        }
        nm.notify(NOTE, b.build());
        if (overlay && !up) O.show(c, when, color, title);
    }

    static void cancelNote(Context c) { c.getSystemService(NotificationManager.class).cancel(NOTE); O.hide(); }

    static PendingIntent open(Context c) {
        return PendingIntent.getActivity(c, 0, new Intent(c, M.class), PendingIntent.FLAG_IMMUTABLE);
    }

    // ---------- built-in reminder alarm ----------
    /** Sound choice of one reminder ("azr", "rir", "iqar"): true = alarm, false = single sound. */
    static boolean rings(Context c, String key) { return on(c, key, on(c, "ring", true)); }

    /** Custom alarm tone picked by the user, or the device's default alarm alert. */
    static Uri alarmSound(Context c) {
        String s = sp(c).getString("snd", null);
        return s == null ? Settings.System.DEFAULT_ALARM_ALERT_URI : Uri.parse(s);
    }

    /** Rings with the alarm sound until stopped (30 s at most, and never past maxRingMs), or sounds once. */
    static void alert(Context c, String title, String text, int color, boolean ring, long maxRingMs) {
        // keep the phone awake until the sound service has started
        c.getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "adirai:alert").acquire(10000);
        try {
            c.startForegroundService(new Intent(c, L.class).putExtra("t", title).putExtra("x", text).putExtra("c", color)
                    .putExtra("r", ring).putExtra("m", maxRingMs));
        } catch (Exception e) {
            alertNote(c, title, text, color, ring, maxRingMs);
        }
    }

    /** Silences the alert and rings it again after the snooze time, unless that would be past its own end. */
    static void snooze(Context c, Intent i) {
        long now = System.currentTimeMillis(), at = now + val(c, "snz", 5, 1, 60) * 60000L;
        long left = i.getLongExtra("s", now) + i.getLongExtra("m", 30000) - at;
        boolean ring = i.getBooleanExtra("r", true);
        stopAlert(c);
        O.release();
        if (left < 10000) return;
        PendingIntent pi = PendingIntent.getBroadcast(c, 7, new Intent(c, T.class).setAction(SNOOZE)
                .putExtra("t", i.getStringExtra("t")).putExtra("x", i.getStringExtra("x"))
                .putExtra("c", i.getIntExtra("c", 0)).putExtra("r", ring).putExtra("m", left),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setAlarmClock(new AlarmManager.AlarmClockInfo(at, open(c)), pi);
        else set(c, at, pi);
    }

    static PendingIntent stopIntent(Context c) {
        return PendingIntent.getBroadcast(c, 5, new Intent(c, T.class).setAction(STOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Backup when the sound service cannot start: a plain notification that carries its own sound (no vibration) + full-screen page. */
    static void alertNote(Context c, String title, String text, int color, boolean ring, long maxRingMs) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.deleteNotificationChannel("alarm");
        nm.deleteNotificationChannel("beep");
        // A channel's sound cannot be changed once created, so each picked sound gets its own channel.
        Uri snd = ring ? alarmSound(c) : Settings.System.DEFAULT_NOTIFICATION_URI;
        if (snd == null) snd = Settings.System.DEFAULT_RINGTONE_URI;
        Uri defAlarm = Settings.System.DEFAULT_ALARM_ALERT_URI;
        String id = !ring ? "beep_nv" : (defAlarm != null && defAlarm.equals(snd)) ? "alarm_nv" : "alarm_nv_" + snd.hashCode();
        if (ring) for (NotificationChannel old : nm.getNotificationChannels())
            if (old.getId().startsWith("alarm_nv") && !old.getId().equals(id)) nm.deleteNotificationChannel(old.getId());
        NotificationChannel ch = new NotificationChannel(id, ring ? "Prayer alarm (sound only)" : "Prayer alert (single sound)",
                NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(snd,
                new AudioAttributes.Builder()
                        .setUsage(ring ? AudioAttributes.USAGE_ALARM : AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build());
        ch.enableVibration(false);
        ch.setVibrationPattern(null);
        ch.setBypassDnd(true);
        nm.createNotificationChannel(ch);

        Intent page = new Intent(c, K.class)
                .putExtra("t", title).putExtra("x", text).putExtra("c", color).putExtra("r", ring).putExtra("w", false)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
        int reqCode = (int) (System.currentTimeMillis() & 0x7FFF);
        PendingIntent full = PendingIntent.getActivity(c, reqCode, page, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = stopIntent(c);
        Notification.Builder b = new Notification.Builder(c, id)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setColor(color)
                .setCategory(ring ? Notification.CATEGORY_ALARM : Notification.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setDeleteIntent(stop)
                .setTimeoutAfter(Math.max(1000, Math.min(ring ? 30_000 : 10 * 60_000, maxRingMs)))
                .setContentIntent(full)
                .setFullScreenIntent(full, true);
        b.addAction(new Notification.Action.Builder((Icon) null, ring ? "Stop" : "Dismiss", stop).build());
        Notification n = b.build();
        if (ring) n.flags |= Notification.FLAG_INSISTENT;
        nm.cancel(ALERT); // so a new reminder always sounds and triggers full-screen again
        nm.notify(ALERT, n);
        if (Settings.canDrawOverlays(c)) {
            try { c.startActivity(page); } catch (Exception ignored) {}
        }
    }

    static void stopAlert(Context c) {
        c.stopService(new Intent(c, L.class));
        c.getSystemService(NotificationManager.class).cancel(ALERT);
        K.closeCurrent();
    }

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
        try {
            U.sync(this);
            ensureTimes(this);

            mainV = U.term ? buildTerm() : buildMain();
            confV = buildConfig();
            setContentView(mainV);
            U.bars(getWindow());

            watchdog(this);
            after(this);
            draw();

            if (!on(this, "setup", false)) firstRunSetup();
        } catch (Throwable t) {
            TextView err = new TextView(this);
            err.setText("Startup error:\n" + android.util.Log.getStackTraceString(t));
            err.setPadding(32, 64, 32, 32);
            err.setTextColor(0xFFFFFFFF);
            err.setBackgroundColor(0xFF111111);
            setContentView(err);
        }
    }

    void themeChanged(boolean config) {
        U.sync(this);
        U.bars(getWindow());
        final int y = cfgSv != null ? cfgSv.getScrollY() : 0;
        paintedChips = 0;
        openK = homeK = pendingK = -1;
        expP = 0f;
        stopSwipeAnim();
        ui.removeCallbacks(tick);
        mainV = U.term ? buildTerm() : buildMain();
        confV = buildConfig();
        inConf = config;
        inMenu = false;
        setContentView(config ? confV : mainV);
        if (config) {
            gates();
            updatePermBadges();
            confV.post(() -> { if (cfgSv != null) cfgSv.scrollTo(0, y); });
        } else {
            draw();
        }
        ui.post(tick);
        W.all(this);
    }

    void toast(String t) { Toast.makeText(this, t, Toast.LENGTH_SHORT).show(); }

    // ---------- first-run setup: make sure the phone does not stop reminders ----------
    void firstRunSetup() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            setupAfterNotif = true;
            askNotif(); // continues in onRequestPermissionsResult
        } else {
            askBattery();
        }
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (setupAfterNotif) {
            setupAfterNotif = false;
            askBattery();
        }
    }

    void askBattery() {
        sp(this).edit().putBoolean("setup", true).apply();
        if (ignoring()) {
            keepOn();
            askAutoStart();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Don't miss prayer reminders")
                .setMessage("Your phone may stop reminders to save battery, especially after you clear recent apps.\n\n"
                        + "Tap Continue, then choose Allow to remove the battery restriction for this app. "
                        + "A small keep-alive notification will also be switched on.")
                .setCancelable(false)
                .setPositiveButton("Continue", (d, w) -> {
                    keepOn();
                    awaitingBattery = true;
                    requestBattery();
                })
                .setNegativeButton("Later", null) // the warning stays on the main screen
                .show();
    }

    void keepOn() {
        sp(this).edit().putBoolean("ka", true).apply();
        keep(this);
        confV = buildConfig(); // so its switch shows the new state
    }

    void requestBattery() {
        try {
            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            openAppSettings();
        }
    }

    /** Auto-start screens of phone makers that kill apps when guard service is off: {maker, package, activity}. */
    private static final String[][] AUTOSTART = {
        {"xiaomi", "com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"},
        {"redmi", "com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"},
        {"poco", "com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"},
        {"oppo", "com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity"},
        {"oppo", "com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"},
        {"realme", "com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity"},
        {"realme", "com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"},
        {"oneplus", "com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity"},
        {"oneplus", "com.oneplus.security", "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity"},
        {"vivo", "com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"},
        {"vivo", "com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"},
        {"iqoo", "com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"},
        {"iqoo", "com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"},
        {"huawei", "com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"},
        {"honor", "com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"},
        {"infinix", "com.transsion.phonemaster", "com.cyin.himgr.autostart.AutoStartActivity"},
        {"tecno", "com.transsion.phonemaster", "com.cyin.himgr.autostart.AutoStartActivity"},
        {"samsung", "", ""}
    };

    static String[] maker() {
        for (String[] m : AUTOSTART) if (m[0].equalsIgnoreCase(Build.MANUFACTURER) || m[0].equalsIgnoreCase(Build.BRAND)) return m;
        return null;
    }

    void askAutoStart() {
        if (maker() == null) return;
        boolean isVivo = "vivo".equalsIgnoreCase(Build.MANUFACTURER) || "iqoo".equalsIgnoreCase(Build.MANUFACTURER)
                || "vivo".equalsIgnoreCase(Build.BRAND) || "iqoo".equalsIgnoreCase(Build.BRAND);
        String msg = isVivo
                ? "On Vivo / iQOO phones, regular Battery Unrestricted is NOT enough. Set all 3:\n\n"
                  + "1. Phone Settings → Battery → Background power consumption → Adirai Prayer → choose \"High background power consumption\" (do NOT leave on Smart control).\n"
                  + "2. Autostart → turn ON for Adirai Prayer.\n"
                  + "3. Open Recent apps, tap the arrow above Adirai Prayer, and Lock it."
                : "Open the settings and turn on Auto-start (or Allow background activity) for Adirai Prayer. "
                  + "In Battery, choose Unrestricted or No restrictions.\n\n"
                  + "So the alarm can appear on a locked screen, also allow \"Display pop-up windows while running in the background\" "
                  + "and \"Lock screen display\" if you see them under App permissions.\n\n"
                  + "Also lock the app in your recent apps screen if your phone offers it.";
        new AlertDialog.Builder(this)
                .setTitle("One more step for your " + Build.MANUFACTURER + " phone")
                .setMessage(msg)
                .setPositiveButton("Open settings", (d, w) -> openAutoStart())
                .setNegativeButton("Later", null)
                .show();
    }

    void openAutoStart() {
        for (String[] m : AUTOSTART) {
            if (!m[0].equalsIgnoreCase(Build.MANUFACTURER) && !m[0].equalsIgnoreCase(Build.BRAND)) continue;
            if (!m[1].isEmpty()) {
                try {
                    startActivity(new Intent().setComponent(new ComponentName(m[1], m[2])));
                    return;
                } catch (Exception ignored) {}
            }
        }
        openAppSettings();
    }

    void openAppSettings() {
        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
    }

    final Handler ui = new Handler(Looper.getMainLooper());
    final Runnable tick = new Runnable() {
        @Override public void run() {
            if (mainV == null) return;
            if (!inConf) draw();
            else updatePermBadges();
            ui.postDelayed(this, 1000);
        }
    };

    @Override protected void onResume() {
        super.onResume();
        O.front(true);
        if (mainV == null) return;
        ensureTimes(this);
        if (U.isDark(this) != U.DARK) themeChanged(inConf);
        watchdog(this);
        ui.removeCallbacks(tick);
        ui.post(tick);
        if (awaitingBattery) { // back from the system battery prompt
            awaitingBattery = false;
            askAutoStart();
        }
    }

    @Override protected void onPause() {
        super.onPause();
        O.front(false);
        homeShut(false);
        stopSwipeAnim();
        ui.removeCallbacks(tick);
        if (mainV == null) return;
        if (inConf) after(this);
    }

    @Override protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (inConf) showConfig(false);
        else if (inMenu) showMenu(false);
        else if (expP > 0f && !swiping) finishExp(expP, false);
        else if (homeK >= 0 && expP == 0f) homeShut(true);
        else super.onBackPressed();
    }

    void openConf(int sub) {
        if (sub != confSub || confV == null) { confSub = sub; confV = buildConfig(); }
        showConfig(true);
    }

    void showConfig(boolean open) {
        inConf = open;
        stopSwipeAnim();
        setContentView(open ? confV : mainV);
        if (open) {
            gates();
            updatePermBadges();
        } else {
            after(this);
            draw();
        }
    }

    View cur() { return inMenu ? menuV : mainV; }

    void showMenu(boolean open) {
        stopSwipeAnim();
        inMenu = open;
        if (open) {
            int w = mainV.getWidth() > 0 ? mainV.getWidth() : getResources().getDisplayMetrics().widthPixels;
            menuV = buildMenu();
            setContentView(menuV, new ViewGroup.LayoutParams(w + panelW(), -1));
        } else {
            setContentView(mainV);
            after(this);
            draw();
        }
    }

    int panelW() {
        int w = mainV != null && mainV.getWidth() > 0 ? mainV.getWidth() : getResources().getDisplayMetrics().widthPixels;
        return Math.max(U.dp(this, 160), Math.min(U.dp(this, 240), Math.round(w * 0.46f)));
    }

    View buildMenu() {
        int w = mainV.getWidth() > 0 ? mainV.getWidth() : getResources().getDisplayMetrics().widthPixels;
        int h = mainV.getHeight() > 0 ? mainV.getHeight() : getResources().getDisplayMetrics().heightPixels;
        draw();
        ImageView home = new ImageView(this);
        home.setImageDrawable(snapOf(mainV, w, h));
        home.setColorFilter(0x40000000);
        home.setOnClickListener(v -> closeMenu());
        FrameLayout f = new FrameLayout(this);
        f.addView(buildPanel(), new FrameLayout.LayoutParams(panelW(), -1));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, h);
        lp.leftMargin = panelW();
        f.addView(home, lp);
        return f;
    }

    View buildPanel() {
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(U.BG);
        LinearLayout topBar = new LinearLayout(this);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(U.CARD);
        topBar.setPadding(U.dp(this, 10), U.dp(this, 10), U.dp(this, 16), U.dp(this, 10));
        ImageView backBtn = new ImageView(this);
        backBtn.setImageResource(R.drawable.ic_back);
        backBtn.setColorFilter(U.TXT);
        backBtn.setPadding(U.dp(this, 10), U.dp(this, 10), U.dp(this, 10), U.dp(this, 10));
        backBtn.setBackground(U.ripple(this, 0, 0, 12));
        backBtn.setContentDescription("Back");
        backBtn.setOnClickListener(v -> { U.tap(v); showMenu(false); });
        topBar.addView(backBtn, new LinearLayout.LayoutParams(U.dp(this, 44), U.dp(this, 44)));
        TextView title = U.txt(this, "Menu", 19f, U.TXT, true);
        title.setPadding(U.dp(this, 8), 0, 0, 0);
        topBar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        outer.addView(topBar);
        View div = new View(this);
        div.setBackgroundColor(U.STROKE);
        outer.addView(div, new LinearLayout.LayoutParams(-1, Math.max(1, U.dp(this, 1))));

        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(U.dp(this, 16), U.dp(this, 12), U.dp(this, 16), U.dp(this, 32));
        LinearLayout card = U.card(this);

        TextView settings = U.txt(this, "Settings", 16f, U.TXT, false);
        settings.setPadding(U.dp(this, 16), U.dp(this, 16), U.dp(this, 16), U.dp(this, 16));
        settings.setBackground(U.ripple(this, 0, 0, 12));
        settings.setOnClickListener(v -> { U.tap(v); inMenu = false; openConf(0); });
        card.addView(settings);
        card.addView(U.divider(this));

        TextView rem = U.txt(this, "Reminders", 16f, U.TXT, false);
        rem.setPadding(U.dp(this, 16), U.dp(this, 16), U.dp(this, 16), U.dp(this, 16));
        rem.setBackground(U.ripple(this, 0, 0, 12));
        rem.setOnClickListener(v -> {
            U.tap(v);
            showMenu(false);
            mainV.post(() -> {
                if (!U.term && mainSv != null) { expBegin(); settleExp(true); }
                else { openSecs.add("Reminders"); openConf(0); }
            });
        });
        card.addView(rem);

        String[] mn = {"Widget", "Tools"};
        for (int i = 0; i < mn.length; i++) {
            final int sub = i + 1;
            card.addView(U.divider(this));
            TextView t = U.txt(this, mn[i], 16f, U.TXT, false);
            t.setPadding(U.dp(this, 16), U.dp(this, 16), U.dp(this, 16), U.dp(this, 16));
            t.setBackground(U.ripple(this, 0, 0, 12));
            t.setOnClickListener(v -> { U.tap(v); inMenu = false; openConf(sub); });
            card.addView(t);
        }
        f.addView(card);
        outer.addView(f);
        applyInsets(outer);
        return outer;
    }

    @Override public boolean dispatchTouchEvent(MotionEvent ev) {
        return drag(ev);
    }

    boolean drag(MotionEvent ev) {
        if (inConf || cur() == null || swiping) return super.dispatchTouchEvent(ev);
        int a = ev.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            dragX = ev.getX();
            dragY = ev.getY();
            dragging = false;
            if (vt != null) vt.recycle();
            vt = VelocityTracker.obtain();
        }
        if (vt == null) return super.dispatchTouchEvent(ev);
        vt.addMovement(ev);
        float dx = ev.getX() - dragX, dy = ev.getY() - dragY;
        if (expDrag) {
            float p = Math.max(0f, Math.min(1f, expP0 - dy / (mainSv.getHeight() * 0.35f)));
            if (a == MotionEvent.ACTION_MOVE) applyExp(p);
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                vt.computeCurrentVelocity(1000);
                float vy = vt.getYVelocity();
                boolean open = a == MotionEvent.ACTION_UP && (Math.abs(vy) > 800 && Math.abs(p - expP0) > 0.05f ? vy < 0 : p > 0.5f);
                vt.recycle();
                vt = null;
                finishExp(p, open);
            }
            return true;
        }
        if (!dragging) {
            int slop = ViewConfiguration.get(this).getScaledTouchSlop();
            if (a == MotionEvent.ACTION_MOVE && Math.abs(dx) > slop && Math.abs(dx) > 2 * Math.abs(dy)
                    && (inMenu ? dx < 0 : dx > 0 && expP == 0f)) {
                dragging = true;
                MotionEvent c = MotionEvent.obtain(ev);
                c.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(c);
                c.recycle();
                dragX = ev.getX();
                dx = 0;
                if (inMenu) peekClose();
                else peekMenu();
            } else if (a == MotionEvent.ACTION_MOVE && !inMenu && Math.abs(dy) > 2 * slop && Math.abs(dy) > 2 * Math.abs(dx)
                    && expStart(ev, dy < 0)) {
                return true;
            } else {
                if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                    vt.recycle();
                    vt = null;
                }
                return super.dispatchTouchEvent(ev);
            }
        }
        if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
            vt.computeCurrentVelocity(1000);
            float vx = vt.getXVelocity();
            vt.recycle();
            vt = null;
            boolean done = a == MotionEvent.ACTION_UP && -pvDir * dx > 0
                    && (Math.abs(dx) > pvW * 0.35f || Math.abs(vx) > 700);
            if (done) goMenu();
            else glide(0f, 160, this::endPeek);
        } else {
            place(inMenu ? Math.max(-pvW, Math.min(0f, dx)) : Math.max(0f, Math.min(pvW, dx)));
        }
        return true;
    }

    void stopSwipeAnim() {
        swiping = false;
        dragging = false;
        expDrag = false;
        if (expAnim != null) { expAnim.cancel(); expAnim = null; }
        if (homeAnim != null) { homeAnim.cancel(); homeAnim = null; }
        if (vt != null) { vt.recycle(); vt = null; }
        if (cur() != null) cur().animate().cancel();
        endPeek();
    }

    void place(float t) {
        cur().setTranslationX(t);
        moveSnap();
    }

    void moveSnap() {
        if (pvSnap == null) return;
        View v = cur();
        int w = pvW, l = v.getLeft() + Math.round(v.getTranslationX()) + pvDir * w;
        int h = ((View) v.getParent()).getHeight();
        pvSnap.setBounds(l, 0, l + w, h);
        ((ViewGroup) v.getParent()).invalidate();
    }

    BitmapDrawable snapOf(View v, int w, int h) {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        return new BitmapDrawable(getResources(), b);
    }

    void peekMenu() {
        ViewGroup host = (ViewGroup) mainV.getParent();
        int w = pvW = panelW(), h = host.getHeight();
        View m = buildPanel();
        m.setPadding(mainV.getPaddingLeft(), mainV.getPaddingTop(), mainV.getPaddingRight(), mainV.getPaddingBottom());
        pvSnap = snapOf(m, w, h);
        pvDir = -1;
        host.getOverlay().add(pvSnap);
        place(0f);
    }

    void peekClose() {
        pvW = panelW();
        pvDir = 1;
    }

    void closeMenu() {
        if (swiping) return;
        peekClose();
        goMenu();
    }

    void goMenu() {
        if ((pvSnap == null && !inMenu) || swiping) return;
        final boolean toMenu = !inMenu;
        final float w = pvW;
        glide(-pvDir * w, Math.max(0L, (long) (220 * (w - Math.abs(cur().getTranslationX())) / w)), () -> {
            endPeek();
            showMenu(toMenu);
        });
    }

    void glide(float x, long ms, Runnable done) {
        swiping = true;
        cur().animate().translationX(x).setDuration(ms)
                .setInterpolator(new DecelerateInterpolator())
                .setUpdateListener(a -> moveSnap())
                .withEndAction(() -> {
                    swiping = false;
                    done.run();
                }).start();
    }

    void endPeek() {
        View v = cur();
        if (v != null) v.setTranslationX(0f);
        if (pvSnap == null) return;
        if (v != null && v.getParent() instanceof ViewGroup) ((ViewGroup) v.getParent()).getOverlay().remove(pvSnap);
        pvSnap.getBitmap().recycle();
        pvSnap = null;
    }

    static int[] at(View v, View anc) {
        int x = 0, y = 0;
        while (v != null && v != anc) {
            x += v.getLeft();
            y += v.getTop();
            v = v.getParent() instanceof View ? (View) v.getParent() : null;
        }
        return new int[]{x, y};
    }

    boolean expStart(MotionEvent ev, boolean up) {
        if (U.term || mainSv == null || (expP == 0f ? !up : up || expP < 1f || mainSv.getScrollY() > expPivot + 1)) return false;
        if (expP == 0f && homeK < 0 && (mainSv.canScrollVertically(1) || mainSv.canScrollVertically(-1))) return false;
        MotionEvent c = MotionEvent.obtain(ev);
        c.setAction(MotionEvent.ACTION_CANCEL);
        super.dispatchTouchEvent(c);
        c.recycle();
        dragY = ev.getY();
        expP0 = expP;
        if (expP == 0f) expBegin();
        expDrag = true;
        return true;
    }

    void expBegin() {
        if (homeAnim != null) homeAnim.end();
        U.Fit fit = mainSv.fit;
        View content = fit.getChildAt(0);
        int w = schedCard.getWidth() - schedCard.getPaddingLeft() - schedCard.getPaddingRight(), sum = 0;
        for (int k = 0; k < 5; k++) {
            fillPills(k);
            pBox[k].setVisibility(View.VISIBLE);
            pBox[k].extra = 0;
            sum += pBox[k].full(w);
        }
        if (homeK >= 0) sum -= pBox[homeK].getHeight();
        int vh0 = mainSv.getHeight() - mainSv.getPaddingTop() - mainSv.getPaddingBottom();
        int spare = vh0 - U.dp(this, 14) - (schedCard.getHeight() + sum);
        if (spare > 0) {
            for (U.Grow g : pBox) { g.extra = spare / 5; g.full(w); }
            sum += spare / 5 * 5;
        }
        int top = at(schedCard, content)[1];
        int vh = mainSv.getHeight() - mainSv.getPaddingTop() - mainSv.getPaddingBottom();
        expPivot = top;
        exFill.getChildAt(0).getLayoutParams().height = Math.max(1, top + vh - (content.getHeight() + sum));
        exFill.setVisibility(View.VISIBLE);
        fit.free = true;
        fit.requestLayout();
    }

    void applyExp(float p) {
        expP = p;
        for (int k = 0; k < 5; k++) {
            U.Grow g = pBox[k];
            if (k != homeK) {
                g.setP(p);
                U.Flow fl = (U.Flow) g.getChildAt(0);
                for (int i = 0; i < fl.getChildCount(); i++) {
                    float q = Math.max(0f, Math.min(1f, p * 1.5f - 0.12f * Math.min(i, 6)));
                    fl.getChildAt(i).setTranslationX(-(1 - q) * U.dp(this, 24));
                }
            } else {
                g.setP(1f);
                g.getChildAt(0).setAlpha(1f);
            }
        }
        exFill.setP(p);
        mainSv.scrollTo(0, Math.round(p * expPivot));
    }

    void finishExp(float p, boolean open) {
        expDrag = false;
        swiping = true;
        expAnim = ValueAnimator.ofFloat(p, open ? 1f : 0f);
        expAnim.setDuration(open ? 150 : 120);
        expAnim.setInterpolator(new DecelerateInterpolator());
        expAnim.addUpdateListener(a -> applyExp((float) a.getAnimatedValue()));
        expAnim.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) {
                expAnim = null;
                swiping = false;
                settleExp(open);
            }
        });
        expAnim.start();
    }

    void settleExp(boolean open) {
        expDrag = false;
        applyExp(open ? 1f : 0f);
        if (homeK >= 0) homeK = -1;
        int then = pendingK;
        pendingK = -1;
        if (open) {
            if (then >= 0) openK = then;
            mainSv.post(() -> { if (expP == 1f) mainSv.scrollTo(0, Math.round(expPivot)); });
            return;
        }
        openK = -1;
        for (U.Grow g : pBox) g.setVisibility(View.GONE);
        exFill.setVisibility(View.GONE);
        mainSv.fit.free = false;
        mainSv.requestLayout();
        mainSv.scrollTo(0, 0);
    }

    void homeOpen(int k) {
        homeShut(false);
        homeK = k;
        fillPills(k);
        U.Grow g = pBox[k];
        g.extra = 0;
        g.setP(0f);
        g.setVisibility(View.VISIBLE);
        mainSv.fit.free = true;
        mainSv.fit.requestLayout();
        homeSlide(g, 0f, 1f, () -> g.requestRectangleOnScreen(new android.graphics.Rect(0, 0, g.getWidth(), g.getHeight())));
    }

    void homeShut(boolean animate) {
        if (homeAnim != null) homeAnim.end();
        if (homeK < 0 || expP != 0f) return;
        final int k = homeK;
        U.Grow g = pBox[k];
        Runnable done = () -> {
            homeK = -1;
            g.setVisibility(View.GONE);
            fillPills(k);
            mainSv.fit.free = false;
            mainSv.fit.requestLayout();
        };
        if (animate) homeSlide(g, 1f, 0f, done);
        else done.run();
    }

    void homeSlide(final U.Grow g, float from, float to, final Runnable end) {
        homeAnim = ValueAnimator.ofFloat(from, to);
        homeAnim.setDuration(to > from ? 170 : 140);
        homeAnim.setInterpolator(new DecelerateInterpolator());
        homeAnim.addUpdateListener(a -> g.setP((float) a.getAnimatedValue()));
        homeAnim.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) { homeAnim = null; end.run(); }
        });
        homeAnim.start();
    }

    void toggleMuteOnce(int i) {
        long now = System.currentTimeMillis();
        LocalDate d = Instant.ofEpochMilli(now).atZone(P.Z).toLocalDate();
        if (muted(this, i)) {
            sp(this).edit().remove("mu" + i).apply();
            toast(P.name(i, d) + " unmuted");
        } else {
            long pAt = P.at(d, P.row(lines(this), d)[i + 1]);
            long until = pAt + iq(this, i) * 60000L + 60_000L;
            if (until <= now) {
                LocalDate tom = d.plusDays(1);
                until = P.at(tom, P.row(lines(this), tom)[i + 1]) + iq(this, i) * 60000L + 60_000L;
            }
            sp(this).edit().putLong("mu" + i, until).apply();
            toast(P.name(i, d) + " muted for next prayer");
        }
        if (homeK == i || expP > 0f) fillPills(i);
        draw();
    }

    U.Grow pillBox(final int i) {
        U.Grow g = new U.Grow(this);
        U.Flow fl = new U.Flow(this);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2);
        lp.leftMargin = U.dp(this, 26);
        lp.rightMargin = U.dp(this, 12);
        lp.bottomMargin = U.dp(this, 10);
        g.addView(fl, lp);
        g.setVisibility(View.GONE);
        return g;
    }

    void fillPills(final int i) {
        if (pBox[i] == null) return;
        U.Flow fl = (U.Flow) pBox[i].getChildAt(0);
        fl.removeAllViews();
        boolean mu = muted(this, i), pOn = prayerOn(this, i);
        boolean az = on(this, "az", true), ri = on(this, "ri", true), iqa = on(this, "iqa", false);

        TextView muPill = U.pill(this, mu ? "Muted once \u2713" : "Mute once",
                mu ? U.WARN_BG : U.CARD_HI, mu ? U.WARN_STROKE : U.STROKE, mu ? U.WARN_TXT : U.TXT_DIM, 11.5f);
        muPill.setOnClickListener(v -> { U.tap(v); toggleMuteOnce(i); });
        fl.addView(muPill);

        TextView enPill = U.pill(this, pOn ? "Prayer: On" : "Prayer: Off",
                pOn ? U.ACCENT_SOFT : U.CARD_HI, pOn ? 0 : U.STROKE, pOn ? U.ACCENT_TXT : U.TXT_MUTED, 11.5f);
        enPill.setOnClickListener(v -> {
            U.tap(v);
            int pm = (sp(this).getInt("pm", 31) ^ (1 << i)) & 31;
            sp(this).edit().putInt("pm", pm).apply();
            after(this);
            fillPills(i);
            draw();
        });
        fl.addView(enPill);

        if (az) {
            TextView azPill = U.pill(this, "Azaan: " + (rings(this, "azr") ? "Alarm" : "Single"),
                    U.CARD_HI, U.STROKE, U.TXT_DIM, 11.5f);
            azPill.setOnClickListener(v -> { U.tap(v); openSecs.add("Reminder Sound"); openConf(0); });
            fl.addView(azPill);
        }
        if (ri) {
            TextView biPill = U.pill(this, "-" + beforeIq(this) + "m Iqamah",
                    U.CARD_HI, U.STROKE, U.TXT_DIM, 11.5f);
            biPill.setOnClickListener(v -> { U.tap(v); openSecs.add("Reminders"); openConf(0); });
            fl.addView(biPill);
        }
        if (iqa) {
            TextView iqNow = U.pill(this, "At Iqamah", U.CARD_HI, U.STROKE, U.TXT_DIM, 11.5f);
            iqNow.setOnClickListener(v -> { U.tap(v); openSecs.add("Iqamah (After Azaan)"); openConf(0); });
            fl.addView(iqNow);
        }

        TextView iqPill = U.pill(this, "Iqamah +" + iq(this, i) + "m", U.CARD_HI, U.STROKE, U.TXT_DIM, 11.5f);
        iqPill.setOnClickListener(v -> { U.tap(v); openSecs.add("Iqamah (After Azaan)"); openConf(0); });
        fl.addView(iqPill);
    }

    // ---------- main screen UI ----------
    View buildMain() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(U.BG);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(U.dp(this, 18), U.dp(this, 14), U.dp(this, 18), U.dp(this, 24));

        // 1. Top Header (exact staging layout, Adirampattinam only)
        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setLayoutParams(U.rowLp(this, 16));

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
        hdrLoc = U.txt(this, "Adirampattinam  \u2022  IST", 13f, U.ACCENT_TXT, true);
        hdrLoc.setSingleLine(true);
        hdrLoc.setEllipsize(android.text.TextUtils.TruncateAt.END);
        locRow.addView(hdrLoc);
        hdrLeft.addView(locRow);

        LinearLayout dateRow = new LinearLayout(this);
        dateRow.setOrientation(LinearLayout.HORIZONTAL);
        dateRow.setGravity(Gravity.CENTER_VERTICAL);
        dateRow.setPadding(0, U.dp(this, 4), 0, 0);
        hdrDate = U.txt(this, "", 19f, U.TXT, true);
        hdrDate.setSingleLine(true);
        hdrDate.setEllipsize(android.text.TextUtils.TruncateAt.END);
        dateRow.addView(hdrDate);
        hdrJumuah = U.pill(this, "Jumu'ah", 0x26FBBF24, 0x66FBBF24, U.ink(0xFFFBBF24), 11f);
        LinearLayout.LayoutParams jumLp = new LinearLayout.LayoutParams(-2, -2);
        jumLp.leftMargin = U.dp(this, 8);
        hdrJumuah.setVisibility(View.GONE);
        dateRow.addView(hdrJumuah, jumLp);
        hdrLeft.addView(dateRow);

        hdr.addView(hdrLeft, new LinearLayout.LayoutParams(0, -2, 1));

        ImageView mode = hdrMode = new ImageView(this);
        final boolean follow = on(this, "sys", false);
        mode.setImageResource(follow ? R.drawable.ic_auto : U.light ? R.drawable.ic_moon : R.drawable.ic_sun);
        mode.setColorFilter(U.TXT);
        mode.setPadding(U.dp(this, 11), U.dp(this, 11), U.dp(this, 11), U.dp(this, 11));
        mode.setBackground(U.ripple(this, U.CARD, U.STROKE, 14));
        mode.setContentDescription(follow ? "Following system theme. Tap to pick manually, hold to stop following"
                : (U.light ? "Switch to dark mode" : "Switch to light mode") + ". Hold to follow system");
        mode.setOnClickListener(v -> {
            U.tap(v);
            sp(this).edit().putBoolean("lm", !U.light).putBoolean("sys", false).apply();
            if (!on(this, "hm", false)) { sp(this).edit().putBoolean("hm", true).apply(); toast("Hold to follow system"); }
            U.reveal(this, v, () -> themeChanged(false));
        });
        mode.setOnLongClickListener(v -> {
            sp(this).edit().putBoolean("sys", !follow).putBoolean("lm", U.light).apply();
            U.reveal(this, v, () -> themeChanged(false));
            return true;
        });
        LinearLayout.LayoutParams modeLp = new LinearLayout.LayoutParams(U.dp(this, 44), U.dp(this, 44));
        modeLp.rightMargin = U.dp(this, 8);
        hdr.addView(mode, modeLp);

        ImageView gear = new ImageView(this);
        gear.setImageResource(R.drawable.ic_settings);
        gear.setColorFilter(U.TXT);
        gear.setPadding(U.dp(this, 11), U.dp(this, 11), U.dp(this, 11), U.dp(this, 11));
        gear.setBackground(U.ripple(this, U.CARD, U.STROKE, 14));
        gear.setContentDescription("Settings");
        gear.setOnClickListener(v -> { U.tap(v); openConf(0); });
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
        LinearLayout.LayoutParams iqPillLp = new LinearLayout.LayoutParams(-2, -2);
        iqPillLp.bottomMargin = U.dp(this, 12);
        heroCard.addView(heroIqamahPill, iqPillLp);

        FrameLayout progWrap = new FrameLayout(this);
        heroProgTrack = new View(this);
        heroProgTrack.setBackground(U.round(U.light ? 0x26000000 : 0x26FFFFFF, 0, U.dp(this, 3)));
        progWrap.addView(heroProgTrack, new FrameLayout.LayoutParams(-1, U.dp(this, 3)));
        heroProgFill = new View(this);
        heroProgFill.setBackground(U.round(U.ACCENT, 0, U.dp(this, 3)));
        progWrap.addView(heroProgFill, new FrameLayout.LayoutParams(0, U.dp(this, 3)));
        heroCard.addView(progWrap);
        content.addView(heroCard);

        // 3. Actionable Permission / Alert Banner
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
        schedCard = U.card(this);
        schedCard.setClipChildren(false);
        schedCard.setPadding(U.dp(this, 8), U.dp(this, 14), U.dp(this, 8), U.dp(this, 8));
        schedCard.setLayoutParams(U.rowLp(this, 14));

        LinearLayout schedHdr = new LinearLayout(this);
        schedHdr.setOrientation(LinearLayout.HORIZONTAL);
        schedHdr.setPadding(U.dp(this, 10), 0, U.dp(this, 12), U.dp(this, 10));
        schedTitle = U.txt(this, "TODAY'S TIMETABLE", 11f, U.TXT_MUTED, true);
        schedTitle.setLetterSpacing(0.08f);
        TextView shR = U.txt(this, "AZAAN", 11f, U.TXT_MUTED, true);
        shR.setLetterSpacing(0.08f);
        schedHdr.addView(schedTitle, new LinearLayout.LayoutParams(0, -2, 1));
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
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(U.dp(this, 6), U.dp(this, 30));
            bLp.rightMargin = U.dp(this, 10);
            r.addView(stateBar[i] = bar, bLp);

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
            az.setGravity(Gravity.END);
            iq.setGravity(Gravity.END);
            timesCol.addView(az);
            timesCol.addView(iq);
            az.setMinWidth((int) Math.ceil(az.getPaint().measureText("00:00 AM")));
            r.addView(muteBtn[i] = muteButton(i));
            r.addView(timesCol);

            final int k = i;
            LinearLayout blk = new LinearLayout(this);
            blk.setOrientation(LinearLayout.VERTICAL);
            blk.setClipChildren(false);
            blk.addView(r);
            blk.addView(pBox[i] = pillBox(i));
            blk.setOnClickListener(v -> {
                U.tap(v);
                if (expP == 0f && !swiping) homeOpen(k);
                else if (expP == 1f) openK = openK == k ? -1 : k;
            });
            blk.setOnLongClickListener(v -> { U.tick(v); toggleMuteOnce(k); return true; });
            pRows[i] = blk;
            pNames[i] = nm;
            pTags[i] = tag;
            pAzaan[i] = az;
            pIqamah[i] = iq;
            schedCard.addView(blk);
        }

        tomorrowDivider = U.divider(this);
        tomorrowDivider.setVisibility(View.GONE);
        schedCard.addView(tomorrowDivider);
        tomorrowRow = new LinearLayout(this);
        tomorrowRow.setOrientation(LinearLayout.HORIZONTAL);
        tomorrowRow.setGravity(Gravity.CENTER_VERTICAL);
        tomorrowRow.setPadding(U.dp(this, 10), U.dp(this, 11), U.dp(this, 12), U.dp(this, 11));
        tomorrowRow.setVisibility(View.GONE);
        TextView tmLbl = U.txt(this, "Tomorrow's Fajr", 14.5f, U.ACCENT_TXT, true);
        tomorrowTime = U.txt(this, "", 14.5f, U.TXT, true);
        tomorrowTime.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tomorrowRow.addView(tmLbl, new LinearLayout.LayoutParams(0, -2, 1));
        tomorrowRow.addView(tomorrowTime);
        schedCard.addView(tomorrowRow);

        l3Divider = U.divider(this);
        l3Divider.setVisibility(View.GONE);
        schedCard.addView(l3Divider);
        l3Row = new LinearLayout(this);
        l3Row.setOrientation(LinearLayout.HORIZONTAL);
        l3Row.setGravity(Gravity.CENTER_VERTICAL);
        l3Row.setPadding(U.dp(this, 10), U.dp(this, 11), U.dp(this, 12), U.dp(this, 11));
        l3Row.setVisibility(View.GONE);

        View l3Bar = new View(this);
        l3Bar.setBackground(U.round(col(5), 0, U.dp(this, 3)));
        LinearLayout.LayoutParams l3bLp = new LinearLayout.LayoutParams(U.dp(this, 6), U.dp(this, 30));
        l3bLp.rightMargin = U.dp(this, 10);
        l3Row.addView(stateBar[5] = l3Bar, l3bLp);
        l3Row.addView(U.txt(this, "Last 1/3 of Night", 16f, U.TXT, false), new LinearLayout.LayoutParams(0, -2, 1));

        LinearLayout l3Col = new LinearLayout(this);
        l3Col.setOrientation(LinearLayout.VERTICAL);
        l3Col.setGravity(Gravity.END);
        l3Time = U.txt(this, "", 16f, col(5), true);
        l3Time.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        l3Left = U.txt(this, "", 11.5f, U.TXT_MUTED, false);
        l3Left.setPadding(0, U.dp(this, 2), 0, 0);
        l3Time.setGravity(Gravity.END);
        l3Left.setGravity(Gravity.END);
        l3Col.addView(l3Time);
        l3Col.addView(l3Left);
        l3Row.addView(muteBtn[5] = muteButton(5));
        l3Row.addView(l3Col);
        l3Row.setOnClickListener(v -> { U.tap(v); openConf(0); });
        schedCard.addView(l3Row);
        content.addView(schedCard);

        exFill = new U.Grow(this);
        exFill.addView(new View(this), new FrameLayout.LayoutParams(-1, 1));
        exFill.setVisibility(View.GONE);
        content.addView(exFill);

        mainSv = new U.FitScroll(this);
        mainSv.fit.stretch = this::stretchHome;
        mainSv.fit.addView(content);
        root.addView(mainSv, new LinearLayout.LayoutParams(-1, -1));

        applyInsets(root);
        return root;
    }

    void stretchHome(int spare) {
        int n = l3Row.getVisibility() == View.VISIBLE ? 6 : 5;
        int row = spare * 3 / 4 / (n * 2);
        for (int k = 0; k < 6; k++) {
            View r = k < 5 ? pRows[k].getChildAt(0) : l3Row;
            int v = U.dp(this, 11) + (k < n ? row : 0);
            r.setPadding(r.getPaddingLeft(), v, r.getPaddingRight(), v);
        }
        int hero = U.dp(this, 18) + (spare - row * n * 2) / 2;
        heroCard.setPadding(heroCard.getPaddingLeft(), hero, heroCard.getPaddingRight(), hero);
    }

    View muteButton(final int k) {
        final android.graphics.Paint pt = new android.graphics.Paint(1);
        View v = new View(this) {
            @Override protected void onDraw(Canvas c) {
                float u = U.dp(M.this, 16) / 16f;
                c.translate((getWidth() - 16 * u) / 2f, (getHeight() - 16 * u) / 2f);
                c.scale(u, u);
                pt.setColor(U.TXT);
                pt.setStyle(android.graphics.Paint.Style.FILL);
                android.graphics.Path s = new android.graphics.Path();
                s.moveTo(1, 5.5f); s.lineTo(4, 5.5f); s.lineTo(8, 2); s.lineTo(8, 14); s.lineTo(4, 10.5f); s.lineTo(1, 10.5f);
                s.close();
                c.drawPath(s, pt);
                pt.setStyle(android.graphics.Paint.Style.STROKE);
                pt.setStrokeWidth(1.5f);
                c.drawLine(10, 5.5f, 15, 10.5f, pt);
                c.drawLine(15, 5.5f, 10, 10.5f, pt);
            }
        };
        v.setLayoutParams(new LinearLayout.LayoutParams(U.dp(this, 40), U.dp(this, 30)));
        v.setContentDescription("Unmute");
        v.setVisibility(View.GONE);
        if (k < 5) v.setOnClickListener(x -> { U.tap(x); toggleMuteOnce(k); });
        return v;
    }

    void l3Show(boolean v) {
        l3Row.setVisibility(v ? View.VISIBLE : View.GONE);
        l3Divider.setVisibility(v ? View.VISIBLE : View.GONE);
    }

    // ---------- Terminal app style ----------
    View buildTerm() {
        termT = new TextView(this);
        termT.setTextColor(U.TXT);
        termT.setTextSize(22);
        termT.setTypeface(Typeface.MONOSPACE);
        termSt = new TextView(this);
        termSt.setTextColor(U.TXT_MUTED);
        termSt.setTextSize(12);
        termSt.setPadding(0, 48, 0, 0);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.addView(termT);
        c.addView(termSt);
        TextView cf = new TextView(this);
        cf.setText("config");
        cf.setTextColor(U.TXT_MUTED);
        cf.setTextSize(16);
        cf.setPadding(48, 120, 96, 48);
        cf.setOnClickListener(v -> openConf(0));
        FrameLayout m = new FrameLayout(this);
        m.setBackgroundColor(U.BG);
        m.addView(c, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        m.addView(cf, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START));
        return m;
    }

    String termLine(boolean next, String name, String hm, long target, long now) {
        String l = String.format(Locale.ROOT, "%s%-8s%8s", next ? "> " : "  ", name, fmt(this, hm));
        return l + "\n" + (next ? String.format(Locale.ROOT, "%" + l.length() + "s", "(" + P.left(target - now) + ")") + "\n" : "");
    }

    void drawTerm() {
        List<String> l = lines(this);
        long now = System.currentTimeMillis();
        LocalDate d = Instant.ofEpochMilli(now).atZone(P.Z).toLocalDate();
        String[] r = P.row(l, d);
        StringBuilder b = new StringBuilder();
        if (r != null) {
            int nx = 5;
            for (int i = 4; i >= 0; i--) if (P.at(d, r[i + 1]) > now) nx = i;
            LocalDate td = d;
            String[] tr = r, n = P.row(l, d.plusDays(1));
            if (nx == 5 && n != null) { td = d.plusDays(1); tr = n; nx = 0; }
            for (int i = 0; i < 5; i++) b.append(termLine(i == nx, P.name(i, td), tr[i + 1], P.at(td, tr[i + 1]), now));
            long q = P.lastThird(l, now);
            if (q != 0 && on(this, "l3", false)) b.append('\n').append(termLine(false, "Last 1/3", P.hm(q), q, now));
        } else b.append("no times for today");
        termT.setText(b.toString().replaceAll("\\s+$", ""));
        String te = sp(this).getString("te", "");
        termSt.setText(te);
        termSt.setVisibility(te.isEmpty() ? View.GONE : View.VISIBLE);
    }

    void draw() {
        U.sync(this);
        if (U.term) { drawTerm(); return; }
        List<String> l = lines(this);
        long now = System.currentTimeMillis();
        LocalDate d = Instant.ofEpochMilli(now).atZone(P.Z).toLocalDate();
        String[] r = P.row(l, d);

        hdrLoc.setText("Adirampattinam  \u2022  IST");
        hdrDate.setSingleLine(true);
        hdrDate.setText(d.format(DATE_FMT));
        hdrJumuah.setVisibility(d.getDayOfWeek() == DayOfWeek.FRIDAY ? View.VISIBLE : View.GONE);

        P.Phase ph = P.phase(l, now, iqAll(this));
        int nx = ph.nextIdx;
        boolean afterIshaToday = (P.at(d, r[5]) <= now);
        String[] tom = P.row(l, d.plusDays(1));
        boolean roll = afterIshaToday && !ph.iqamah && tom != null;
        LocalDate td = roll ? d.plusDays(1) : d;
        String[] tr = roll ? tom : r;
        schedTitle.setText(roll ? "TOMORROW'S TIMETABLE" : "TODAY'S TIMETABLE");

        int accent = col(ph.idx);
        heroCard.setBackground(U.heroBg(this, accent));
        heroBadge.setText(ph.iqamah ? "NEXT IQAMAH" : afterIshaToday ? "TOMORROW \u2022 FAJR" : "NEXT PRAYER");
        heroBadge.setTextColor(accent);
        heroBadge.setBackground(U.round(U.blend(U.CARD, accent, 0.22f), 0, U.dp(this, 99)));

        String azTxt = fmt(this, P.hm(ph.azaan)), iqTxt = fmt(this, P.hm(ph.iqamahAt));
        heroName.setText(P.nameAt(ph.idx, ph.azaan) + (ph.iqamah ? " Iqamah" : ""));
        heroMeta.setText(ph.iqamah ? "Azaan was " + azTxt : "Azaan " + azTxt);
        heroCountdown.setText(P.leftClock(ph.target() - now + 999));
        heroSub.setText(ph.iqamah ? "  until Iqamah" : "  until Azaan");
        heroIqamahPill.setVisibility(View.VISIBLE);
        heroIqamahPill.setText(ph.iqamah
                ? "Next Azaan  \u2022  " + P.nameAt(ph.nextIdx, ph.nextAzaan) + " "
                        + fmt(this, P.hm(ph.nextAzaan)) + "  \u2022  in " + P.left(ph.nextAzaan - now)
                : "Iqamah at " + iqTxt);
        heroIqamahPill.setTextColor(accent);
        heroIqamahPill.setBackground(U.round(U.blend(U.CARD, accent, 0.20f), U.blend(0x33000000, accent, 0.35f), U.dp(this, 99)));

        heroProgFill.setBackground(U.round(accent, 0, U.dp(this, 3)));
        int trackW = heroProgTrack.getWidth();
        if (trackW > 0 && ph.target() > ph.from) {
            float frac = Math.max(0.02f, Math.min(1f, (float) (now - ph.from) / (float) (ph.target() - ph.from)));
            ViewGroup.LayoutParams lp = heroProgFill.getLayoutParams();
            lp.width = Math.round(trackW * frac);
            heroProgFill.setLayoutParams(lp);
        } else if (trackW == 0) {
            heroProgTrack.post(this::draw);
        }

        boolean anyAlertOn = on(this, "az", true) || beforeIq(this) > 0 || on(this, "iqa", false);
        boolean showIq = on(this, "tiq", false);
        for (int i = 0; i < 5; i++) {
            long pMs = P.at(td, tr[i + 1]);
            boolean isNext = (!afterIshaToday || roll) && (i == nx);
            boolean isNowWin = !roll && (now >= pMs && now < pMs + iq(this, i) * 60000L);
            boolean passed = !roll && pMs <= now && !isNowWin;
            boolean mu = muted(this, i), pOn = prayerOn(this, i);
            boolean active = anyAlertOn && pOn && !mu;

            boolean focus = ph.iqamah ? isNowWin : isNext;
            pRows[i].setBackground(focus ? U.round(U.CARD_HI, U.blend(U.STROKE, col(i), 0.35f), U.dp(this, 14)) : null);
            pRows[i].setAlpha(passed ? 0.55f : 1f);
            stateBar[i].setBackground(active
                    ? U.round(col(i), 0, U.dp(this, 3))
                    : U.round(0, col(i), U.dp(this, 3)));
            muteBtn[i].setVisibility(mu ? View.VISIBLE : View.GONE);

            pNames[i].setText(P.name(i, td));
            pNames[i].setTextColor(U.TXT);
            pNames[i].setTypeface(U.font(isNext || isNowWin));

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

            pAzaan[i].setText(fmt(this, tr[i + 1]));
            pAzaan[i].setTextColor(isNext ? col(i) : U.TXT);
            pIqamah[i].setText("Iqamah " + fmt(this, P.addMinutesHm(tr[i + 1], iq(this, i))));
            pIqamah[i].setVisibility(showIq ? View.VISIBLE : View.GONE);
        }

        boolean showTomTeaser = afterIshaToday && !roll && tom != null;
        tomorrowDivider.setVisibility(showTomTeaser ? View.VISIBLE : View.GONE);
        tomorrowRow.setVisibility(showTomTeaser ? View.VISIBLE : View.GONE);
        if (showTomTeaser) {
            String tFajr = tom[1];
            tomorrowTime.setText(fmt(this, tFajr) + "  \u2022  Iqamah " + fmt(this, P.addMinutesHm(tFajr, iq(this, 0))));
        }

        boolean showL3 = on(this, "l3", false);
        l3Show(showL3);
        if (showL3) {
            long q = P.lastThird(l, now);
            stateBar[5].setBackground(on(this, "l3r", false)
                    ? U.round(col(5), 0, U.dp(this, 3))
                    : U.round(0, col(5), U.dp(this, 3)));
            l3Time.setText(fmt(this, P.hm(q)));
            l3Time.setTextColor(col(5));
            l3Left.setText(q > now ? "Starts in " + P.left(q - now) : "Window active");
            l3Left.setVisibility(View.VISIBLE);
        }

        updateAlertBanner();
    }

    void updateAlertBanner() {
        boolean remOn = on(this, "az", true) || on(this, "ri", true);
        boolean needNotif = Build.VERSION.SDK_INT >= 33
                && (remOn || on(this, "np", true) || on(this, "ti", true) || on(this, "ka", false))
                && (checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED
                    || !getSystemService(NotificationManager.class).areNotificationsEnabled());
        boolean ringMuted = !needNotif && remOn && !areAlertsEnabled(this);
        boolean needExact = Build.VERSION.SDK_INT >= 31 && !getSystemService(AlarmManager.class).canScheduleExactAlarms();
        boolean needFsi = Build.VERSION.SDK_INT >= 34 && remOn
                && !getSystemService(NotificationManager.class).canUseFullScreenIntent();
        boolean needOverlay = remOn && !Settings.canDrawOverlays(this);
        boolean needBattery = remOn && !ignoring();
        boolean needDnd = on(this, "dnd", false) && !getSystemService(NotificationManager.class).isNotificationPolicyAccessGranted();
        String te = sp(this).getString("te", "");

        if (needNotif) {
            alertCard.setVisibility(View.VISIBLE);
            alertTitle.setText("Notifications disabled");
            alertBody.setText("Allow notifications so reminders can sound");
            alertAction.setText("Allow");
            pendingAlertClick = () -> {
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED)
                    askNotif();
                else openAppSettings();
            };
        } else if (ringMuted) {
            alertCard.setVisibility(View.VISIBLE);
            alertTitle.setText("Alarm sound channel muted");
            alertBody.setText("Turn ON 'Prayer reminder (sound only)' notifications so alarms ring cleanly");
            alertAction.setText("Fix");
            pendingAlertClick = () -> startActivity(new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())
                    .putExtra(Settings.EXTRA_CHANNEL_ID, "ringing_nv"));
        } else if (needExact) {
            alertCard.setVisibility(View.VISIBLE);
            alertTitle.setText("Exact alarms restricted");
            alertBody.setText("Allow exact alarms so prayer reminders fire on time");
            alertAction.setText("Allow");
            pendingAlertClick = () -> {
                if (Build.VERSION.SDK_INT >= 31)
                    startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName())));
            };
        } else if (needFsi) {
            alertCard.setVisibility(View.VISIBLE);
            alertTitle.setText("Lock-screen alarm blocked");
            alertBody.setText("Allow full-screen notifications so the alarm screen shows on lock screen");
            alertAction.setText("Allow");
            pendingAlertClick = () -> {
                if (Build.VERSION.SDK_INT >= 34)
                    startActivity(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + getPackageName())));
            };
        } else if (needOverlay) {
            alertCard.setVisibility(View.VISIBLE);
            alertTitle.setText("Alarm screen over other apps");
            alertBody.setText("Allow 'Display over other apps' so the alarm screen shows while using other apps");
            alertAction.setText("Allow");
            pendingAlertClick = () -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
        } else if (needBattery) {
            alertCard.setVisibility(View.VISIBLE);
            alertTitle.setText("Reminders may be missed");
            alertBody.setText("Remove the battery restriction so alarms still come after clearing apps");
            alertAction.setText("Fix");
            pendingAlertClick = () -> {
                keepOn();
                awaitingBattery = true;
                requestBattery();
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
        azSoundRow = riSoundRow = iqSoundRow = cumRow = leadRow = dndbRow = dndaRow = kaBtn = null;
        dndBadge = batBadge = notifBadge = exactBadge = ovBadge = fsiBadge = kaBadge = testStatus = null;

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
        backBtn.setColorFilter(U.TXT);
        backBtn.setPadding(U.dp(this, 10), U.dp(this, 10), U.dp(this, 10), U.dp(this, 10));
        backBtn.setBackground(U.ripple(this, 0, 0, 12));
        backBtn.setContentDescription("Back");
        backBtn.setOnClickListener(v -> { U.tap(v); showConfig(false); });
        topBar.addView(backBtn, new LinearLayout.LayoutParams(U.dp(this, 44), U.dp(this, 44)));

        TextView title = U.txt(this, confSub == 1 ? "Widget" : confSub == 2 ? "Tools" : "Settings", 19f, U.TXT, true);
        title.setPadding(U.dp(this, 8), 0, 0, 0);
        topBar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        topBar.addView(U.pill(this, "Adirai \u2022 IST", U.ACCENT_SOFT, 0, U.ACCENT_TXT, 11f));
        outer.addView(topBar);

        View topDiv = new View(this);
        topDiv.setBackgroundColor(U.STROKE);
        outer.addView(topDiv, new LinearLayout.LayoutParams(-1, Math.max(1, U.dp(this, 1))));

        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(U.dp(this, 20), U.dp(this, 6), U.dp(this, 20), U.dp(this, 36));

        if (confSub == 0) {
        // 0. Appearance
        f.addView(U.sectionLabel(this, "Appearance"));
        LinearLayout appCard = U.card(this);
        appCard.addView(switchRow("sys", false, "Follow system", "Match the phone\u2019s light or dark mode"));
        appCard.addView(U.divider(this));
        appCard.addView(switchRow("hc", false, "High contrast", "Stronger outlines and text in your current theme"));
        appCard.addView(U.divider(this));
        appCard.addView(switchRow("hap", true, "Haptics", "Small taps when you press buttons and flip switches"));
        appCard.addView(U.divider(this));
        appCard.addView(themeRow("athm", "Dark mode theme"));
        appCard.addView(U.divider(this));
        appCard.addView(themeRow("lthm", "Light mode theme"));
        f.addView(appCard);

        // 1. Display
        f.addView(U.sectionLabel(this, "Display"));
        LinearLayout dispCard = U.card(this);
        dispCard.addView(segmentedRow("h12", true, "Time format", "12-hour", "24-hour"));
        dispCard.addView(U.divider(this));
        dispCard.addView(switchRow("tiq", false, "Show Iqamah in timetable", "Add iqamah times under each azaan"));
        dispCard.addView(U.divider(this));
        dispCard.addView(switchRow("l3", false, "Show Last 1/3 of Night", "Display Tahajjud start time on the main screen"));
        f.addView(dispCard);

        // 1b. Reminders (keeps our proven Adirai switches & chips accessible in Settings)
        f.addView(U.sectionLabel(this, "Reminders"));
        LinearLayout remCard = U.card(this);
        remCard.addView(switchRow("az", true, "At Azaan", "Rings when each prayer begins"));
        remCard.addView(U.divider(this));
        remCard.addView(switchRow("ri", true, "Before Iqamah", "Reminds you before jama'ah"));
        riChipsRow = riChipRow();
        remCard.addView(riChipsRow);
        f.addView(remCard);
        paintChips();

        // 2. Reminder sound
        f.addView(U.sectionLabel(this, "Reminder Sound"));
        LinearLayout sndCard = U.card(this);
        azSoundRow = segmentedRow("azr", rings(this, "azr"), "At Azaan time", "Alarm", "Single");
        sndCard.addView(azSoundRow);
        sndCard.addView(U.divider(this));
        riSoundRow = segmentedRow("rir", rings(this, "rir"), "Before Iqamah", "Alarm", "Single");
        sndCard.addView(riSoundRow);
        sndCard.addView(U.divider(this));
        iqSoundRow = segmentedRow("iqar", rings(this, "iqar"), "At Iqamah time", "Alarm", "Single");
        sndCard.addView(iqSoundRow);
        TextView sndHint = U.txt(this, "Alarm rings on the alarm volume until you tap Stop (30 seconds at most). "
                + "Single plays one notification sound. Turn each reminder on or off on the main screen or under Iqamah.", 12f, U.TXT_DIM, false);
        sndHint.setPadding(U.dp(this, 16), 0, U.dp(this, 16), U.dp(this, 13));
        sndCard.addView(sndHint);
        sndCard.addView(U.divider(this));
        sndCard.addView(soundPickRow());
        f.addView(sndCard);

        // 2b. Alarm screen
        f.addView(U.sectionLabel(this, "Alarm Screen"));
        LinearLayout snzCard = U.card(this);
        snzCard.addView(stepperRow("snz", 5, 1, 60, "Snooze time", "Minutes before the alarm rings again"));
        snzCard.addView(U.divider(this));
        snzCard.addView(switchRow("asn", false, "Auto-snooze", "If nobody acts, the alarm snoozes itself when it stops, until the iqamah"));
        f.addView(snzCard);

        // 2c. Overlay
        f.addView(U.sectionLabel(this, "Overlay"));
        LinearLayout ovCard = U.card(this);
        ovCard.addView(switchRow("ov", false, "Floating countdown overlay", "Shows a click-through countdown over other apps"));
        ovCard.addView(U.divider(this));
        TextView ovEdit = U.pill(this, "\u270E Edit", U.ACCENT_SOFT, 0, U.ACCENT_TXT, 12f);
        ovCard.addView(permRow("Overlay position and size", "Drag, pinch and snap on a preview", ovEdit,
                v -> startActivity(new Intent(this, V.class))));
        ovCard.addView(U.divider(this));
        ovCard.addView(switchRow("cu", false, "Post-iqamah count-up", "Counts up elapsed time since azaan after iqamah starts"));
        ovCard.addView(U.divider(this));
        cumRow = stepperRow("cum", 25, 5, 90, "Count-up duration", "Minutes after iqamah to keep counting");
        ovCard.addView(cumRow);
        f.addView(ovCard);

        // 3. Pre-Azaan Countdown
        f.addView(U.sectionLabel(this, "Pre-Azaan Countdown"));
        LinearLayout preCard = U.card(this);
        preCard.addView(switchRow("np", true, "Countdown notification", "Live color-coded countdown in notifications"));
        preCard.addView(U.divider(this));
        leadRow = stepperRow("lead", 20, 1, 180, "Countdown lead time", "Minutes before each azaan");
        preCard.addView(leadRow);
        preCard.addView(U.divider(this));
        preCard.addView(switchRow("l3r", false, "Last 1/3 of night reminder", "Countdown and reminder for the last third"));
        f.addView(preCard);

        // 4. Iqamah
        f.addView(U.sectionLabel(this, "Iqamah (After Azaan)"));
        LinearLayout iqCard = U.card(this);
        iqCard.addView(switchRow("ti", true, "Iqamah countdown notification", "Counts down from azaan to iqamah"));
        iqCard.addView(U.divider(this));
        iqCard.addView(switchRow("iqa", false, "At Iqamah time", "Alerts when jama'ah begins"));
        iqCard.addView(U.divider(this));
        iqCard.addView(iqBox());
        f.addView(iqCard);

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
        }

        if (confSub == 1) {
        // 6. Home Screen Widget
        f.addView(U.sectionLabel(this, "Home Screen Widget"));
        LinearLayout widCard = U.card(this);
        widCard.addView(themeRow("wthm", "Widget theme"));
        widCard.addView(U.divider(this));
        widCard.addView(switchRow("wtbg", false, "Transparent background", "Show the widget directly over your wallpaper"));
        widCard.addView(U.divider(this));
        widCard.addView(switchRow("wcd", true, "Show countdown on widget", "Live countdown under the next prayer"));
        widCard.addView(U.divider(this));
        widCard.addView(switchRow("wl3", false, "Show Last 1/3 on widget", "Appears when widget height has extra room"));
        f.addView(widCard);
        }

        if (confSub == 0) {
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
            relCard.addView(permRow("Notifications", "Required for reminders and countdowns", notifBadge, v -> askNotif()));
        }
        if (Build.VERSION.SDK_INT >= 31) {
            relCard.addView(U.divider(this));
            exactBadge = U.pill(this, "", U.ACCENT_SOFT, 0, U.ACCENT_TXT, 11f);
            relCard.addView(permRow("Exact alarms", "Ensures reminders fire at the exact second", exactBadge,
                    v -> startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName())))));
        }
        if (Build.VERSION.SDK_INT >= 34) {
            relCard.addView(U.divider(this));
            fsiBadge = U.pill(this, "", U.ACCENT_SOFT, 0, U.ACCENT_TXT, 11f);
            relCard.addView(permRow("Full-screen alarm", "Shows the alarm screen on your lock screen", fsiBadge,
                    v -> startActivity(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + getPackageName())))));
        }

        relCard.addView(U.divider(this));
        ovBadge = U.pill(this, "", U.ACCENT_SOFT, 0, U.ACCENT_TXT, 11f);
        relCard.addView(permRow("Display over other apps", "Shows the alarm screen while you are in other apps", ovBadge,
                v -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())))));

        relCard.addView(U.divider(this));
        relCard.addView(permRow("Auto-start / background power", "Allow Autostart and High background power so alarms never stop", null,
                v -> openAutoStart()));

        relCard.addView(U.divider(this));
        relCard.addView(switchRow("ka", false, "Background alarm guard",
                "Keeps your phone from freezing alarms. Leave ON and hide its icon below for zero notifications."));
        relCard.addView(U.divider(this));
        kaBadge = U.pill(this, "", U.ACCENT_SOFT, 0, U.ACCENT_TXT, 11f);
        kaBtn = permRow("Hide guard notification icon",
                "Turn OFF only 'Keep-alive' in Android settings — alarms stay protected with zero status icon", kaBadge, v -> {
            keepChannel(this);
            startActivity(new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())
                    .putExtra(Settings.EXTRA_CHANNEL_ID, "keep"));
        });
        relCard.addView(kaBtn);
        f.addView(relCard);
        }

        if (confSub == 2) {
        // 8. Test & About
        f.addView(U.sectionLabel(this, "Test & Timetable"));
        LinearLayout testCard = U.card(this);
        testCard.setPadding(U.dp(this, 14), U.dp(this, 14), U.dp(this, 14), U.dp(this, 14));

        TextView btnTestCd = U.actionBtn(this, "Test Reminder (sounds in 10s)", true, v -> {
            askNotif();
            long at = System.currentTimeMillis() + 10000;
            note(this, "Test countdown", "Reminder sounds when this reaches zero", at, 10000, col(2));
            PendingIntent pi = PendingIntent.getBroadcast(this, 4, new Intent(this, T.class).setAction(TEST),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            AlarmManager am = getSystemService(AlarmManager.class);
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms())
                am.setAlarmClock(new AlarmManager.AlarmClockInfo(at, open(this)), pi);
            else set(this, at, pi);
            testStatus.setVisibility(View.VISIBLE);
            testStatus.setText("Test armed. Lock your phone or open another app; it will show & sound in 10 seconds.");
        });
        testCard.addView(btnTestCd);

        long nra = sp(this).getLong("nra", 0);
        String nrn = sp(this).getString("nrn", "");
        TextView nextAlarmTxt = U.txt(this,
                nra > System.currentTimeMillis() && !nrn.isEmpty()
                        ? "Next armed AlarmClock: " + nrn + " at " + fmt(this, P.hm(nra))
                        : "Next armed AlarmClock: scheduling active",
                12f, U.TXT_DIM, false);
        nextAlarmTxt.setPadding(U.dp(this, 4), U.dp(this, 10), U.dp(this, 4), 0);
        testCard.addView(nextAlarmTxt);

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
        }

        if (confSub == 0) collapsible(f);
        ScrollView sv = new ScrollView(this);
        cfgSv = sv;
        sv.addView(f);
        outer.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));

        applyInsets(outer);
        return outer;
    }

    void collapsible(LinearLayout f) {
        for (int i = 0; i < f.getChildCount(); i++) {
            final View h = f.getChildAt(i);
            if (!(h instanceof TextView) || !(h.getTag() instanceof String)) continue;
            final String ttl = (String) h.getTag();
            final List<View> body = new ArrayList<>();
            for (int j = i + 1; j < f.getChildCount(); j++) {
                View b = f.getChildAt(j);
                if (b instanceof TextView && b.getTag() instanceof String) break;
                body.add(b);
            }
            final Runnable paint = () -> {
                boolean o = openSecs.contains(ttl);
                ((TextView) h).setText((o ? "\u25BE  " : "\u25B8  ") + ttl.toUpperCase(Locale.ROOT));
                for (View b : body) b.setVisibility(o ? View.VISIBLE : View.GONE);
            };
            paint.run();
            h.setOnClickListener(v -> {
                U.tap(v);
                if (!openSecs.remove(ttl)) openSecs.add(ttl);
                paint.run();
            });
        }
    }

    // ---------- config row builders ----------
    View themeRow(final String key, String label) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setPadding(U.dp(this, 18), U.dp(this, 14), U.dp(this, 18), U.dp(this, 14));
        r.addView(U.txt(this, label, 14.5f, U.TXT, false));
        final U.Flow fl = new U.Flow(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = U.dp(this, 10);
        r.addView(fl, lp);
        final boolean lt = key.equals("lthm");
        final int lo = lt ? -1 : 0;
        final int def = key.equals("lthm") ? -1 : 0;
        final int cur = val(this, key, def, lo, U.PAL.length - 1);
        final int[] shown = {0};
        new Runnable() {
            @Override public void run() {
                fl.removeAllViews();
                fl.addView(themePill(key, cur, cur));
                int n = 0;
                if (lt && cur != -1 && shown[0] > 0) { fl.addView(themePill(key, -1, cur)); n++; }
                for (int j = 0; j < U.ORDER.length && n < shown[0]; j++) {
                    if (U.ORDER[j] != cur) { fl.addView(themePill(key, U.ORDER[j], cur)); n++; }
                }
                if (shown[0] < U.PAL.length - 1 - lo) {
                    TextView more = U.txt(M.this, "More \u203A", 12.5f, U.TXT_DIM, true);
                    more.setPadding(U.dp(M.this, 12), U.dp(M.this, 7), U.dp(M.this, 12), U.dp(M.this, 7));
                    more.setBackground(U.round(0, U.STROKE, U.dp(M.this, 99)));
                    more.setOnClickListener(v -> { U.tap(v); shown[0] += 3; run(); });
                    fl.addView(more);
                }
            }
        }.run();
        return r;
    }

    TextView themePill(final String key, final int i, int cur) {
        boolean sel = i == cur;
        TextView p = U.txt(this, i < 0 ? "Auto" : U.THEME[i], 12.5f, sel ? U.ACCENT_ON : U.TXT_DIM, true);
        p.setPadding(U.dp(this, 12), U.dp(this, 7), U.dp(this, 12), U.dp(this, 7));
        p.setBackground(U.round(sel ? U.ACCENT : U.SEG_BG, sel ? 0 : U.STROKE, U.dp(this, 99)));
        p.setOnClickListener(v -> {
            U.tap(v);
            sp(this).edit().putInt(key, i).apply();
            if (key.equals("wthm")) { W.all(this); themeChanged(true); }
            else U.reveal(this, v, () -> themeChanged(true));
        });
        return p;
    }

    LinearLayout switchRow(final String key, boolean def, String title, String subtitle) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(U.dp(this, 18), U.dp(this, 14), U.dp(this, 18), U.dp(this, 14));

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
            U.tog(v, isOn);
            sp(this).edit().putBoolean(key, isOn).apply();
            if (key.equals("sys") || key.equals("hc")) { v.post(() -> U.reveal(this, v, () -> themeChanged(true))); return; }
            if (key.equals("hap")) { U.hap = isOn; return; }
            if (isOn && (key.equals("az") || key.equals("ri") || key.equals("np") || key.equals("ti") || key.equals("ka") || key.equals("iqa"))) askNotif();
            if (key.equals("ka")) keep(this);
            if (key.equals("dnd") && !isOn) {
                sp(this).edit().putLong("dnduntil", 0).apply();
                dndOff(this);
            }
            gates();
            if (inConf) W.all(this);
            else { after(this); draw(); }
        });
        r.setOnClickListener(v -> { if (r.isEnabled()) sw.toggle(); });
        r.addView(sw);
        return r;
    }

    /** "5 min  10 min  15 min  Custom" segmented bar under the Before Iqamah switch. */
    LinearLayout riChipRow() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(U.dp(this, 16), U.dp(this, 2), U.dp(this, 16), U.dp(this, 16));

        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setBackground(U.round(U.SEG_BG, U.STROKE, U.dp(this, 13)));
        r.setPadding(U.dp(this, 4), U.dp(this, 4), U.dp(this, 4), U.dp(this, 4));
        for (int i = 0; i < riChips.length; i++) {
            final int k = i;
            TextView chip = U.tnum(U.txt(this, "", 12.5f, U.TXT_DIM, true));
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(0, U.dp(this, 8), 0, U.dp(this, 8));
            chip.setOnClickListener(v -> {
                if (!v.isEnabled()) return;
                if (k < RI_PRESETS.length) setBeforeIq(RI_PRESETS[k]);
                else pickBeforeIq();
            });
            riChips[i] = chip;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            r.addView(chip, lp);
        }
        wrap.addView(r);
        return wrap;
    }

    void paintChips() {
        boolean enabled = on(this, "ri", true);
        int mins = val(this, "rim", 5, 1, 60);
        int state = enabled ? mins : -mins;
        if (state == paintedChips) return;
        paintedChips = state;
        boolean preset = false;
        for (int p : RI_PRESETS) preset |= p == mins;
        for (int i = 0; i < riChips.length; i++) {
            boolean custom = i == RI_PRESETS.length;
            boolean sel = custom ? !preset : RI_PRESETS[i] == mins;
            riChips[i].setText(custom ? (preset ? "Custom" : mins + " min") : RI_PRESETS[i] + " min");
            riChips[i].setTextColor(sel ? U.ACCENT_ON : U.TXT_DIM);
            riChips[i].setBackground(sel ? U.round(U.ACCENT, 0, U.dp(this, 10)) : U.ripple(this, 0, 0, 10));
        }
        en(riChipsRow, enabled);
    }

    void setBeforeIq(int mins) {
        sp(this).edit().putInt("rim", mins).apply();
        after(this);
        draw();
    }

    void pickBeforeIq() {
        NumberPicker np = new NumberPicker(this);
        np.setMinValue(1);
        np.setMaxValue(60);
        np.setValue(val(this, "rim", 5, 1, 60));
        new AlertDialog.Builder(this)
                .setTitle("Minutes before Iqamah")
                .setMessage("If the iqamah gap is shorter than this, the reminder comes at azaan time.")
                .setView(np)
                .setPositiveButton("Save", (d, w) -> {
                    np.clearFocus(); // commits a typed value
                    setBeforeIq(np.getValue());
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    LinearLayout segmentedRow(final String key, boolean def, String label, String onLabel, String offLabel) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(U.dp(this, 16), U.dp(this, 13), U.dp(this, 16), U.dp(this, 13));
        r.addView(U.txt(this, label, 14.5f, U.TXT, false), new LinearLayout.LayoutParams(0, -2, 1));

        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setBackground(U.round(U.SEG_BG, U.STROKE, U.dp(this, 12)));
        seg.setPadding(U.dp(this, 3), U.dp(this, 3), U.dp(this, 3), U.dp(this, 3));

        TextView bOn = U.txt(this, onLabel, 12.5f, U.TXT, true);
        TextView bOff = U.txt(this, offLabel, 12.5f, U.TXT_DIM, true);
        for (TextView b : new TextView[]{bOn, bOff}) {
            b.setPadding(U.dp(this, 12), U.dp(this, 6), U.dp(this, 12), U.dp(this, 6));
            seg.addView(b);
        }

        Runnable paint = () -> {
            boolean isOn = on(this, key, def);
            bOn.setBackground(isOn ? U.round(U.ACCENT, 0, U.dp(this, 9)) : null);
            bOn.setTextColor(isOn ? U.ACCENT_ON : U.TXT_DIM);
            bOff.setBackground(!isOn ? U.round(U.ACCENT, 0, U.dp(this, 9)) : null);
            bOff.setTextColor(!isOn ? U.ACCENT_ON : U.TXT_DIM);
        };
        paint.run();

        bOn.setOnClickListener(v -> { U.tap(v); sp(this).edit().putBoolean(key, true).apply(); paint.run(); W.all(this); });
        bOff.setOnClickListener(v -> { U.tap(v); sp(this).edit().putBoolean(key, false).apply(); paint.run(); W.all(this); });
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
        pill.setBackground(U.round(U.SEG_BG, U.STROKE, U.dp(this, 12)));

        TextView minus = U.txt(this, "−", 16f, U.TXT, true);
        minus.setGravity(Gravity.CENTER);
        minus.setBackground(U.ripple(this, 0, 0, 10));

        EditText e = new EditText(this);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setTextColor(U.TXT);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        e.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        U.tnum(e);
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
        r.setOnClickListener(v -> { U.tap(v); onClick.onClick(v); });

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

    /** Current alarm sound; tapping warns about azaan audio, then opens the phone's own picker. */
    View soundPickRow() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setPadding(U.dp(this, 16), U.dp(this, 13), U.dp(this, 16), U.dp(this, 13));
        r.setBackground(U.ripple(this, 0, 0, 12));
        r.addView(U.txt(this, "Alarm sound", 14.5f, U.TXT, false));
        Uri cur = alarmSound(this);
        android.media.Ringtone t = cur != null ? android.media.RingtoneManager.getRingtone(this, cur) : null;
        r.addView(U.txt(this, (t == null ? "Default" : t.getTitle(this)) + "  \u203A", 12f, U.ACCENT_TXT, true));
        r.setOnClickListener(v -> {
            U.tap(v);
            new AlertDialog.Builder(this)
                    .setTitle("Please avoid azaan sounds")
                    .setMessage("The alarm may ring in places such as a restroom or inside a masjid, where playing the azaan is not recommended. Pick an ordinary alarm tone.")
                    .setPositiveButton("Choose sound", (d, w) -> startActivityForResult(new Intent(android.media.RingtoneManager.ACTION_RINGTONE_PICKER)
                            .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_TYPE, android.media.RingtoneManager.TYPE_ALARM)
                            .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                            .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, Settings.System.DEFAULT_ALARM_ALERT_URI)
                            .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, cur), PICK_SOUND))
                    .setNegativeButton("Cancel", null)
                    .show();
        });
        return r;
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != PICK_SOUND || res != RESULT_OK || data == null) return;
        Uri u = data.getParcelableExtra(android.media.RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
        if (u == null) return;
        sp(this).edit().putString("snd", u.toString()).apply();
        themeChanged(true);
    }

    void gates() {
        boolean d = on(this, "dnd", false);
        if (leadRow != null) en(leadRow, on(this, "np", true) || on(this, "l3r", false));
        if (dndbRow != null) en(dndbRow, d);
        if (dndaRow != null) en(dndaRow, d);
        if (azSoundRow != null) en(azSoundRow, on(this, "az", true));
        if (riSoundRow != null) en(riSoundRow, on(this, "ri", true));
        if (iqSoundRow != null) en(iqSoundRow, on(this, "iqa", false));
        if (cumRow != null) en(cumRow, on(this, "cu", false));
    }

    void updatePermBadges() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (dndBadge != null) setBadge(dndBadge, nm.isNotificationPolicyAccessGranted(), "Allowed", "Tap to allow");
        if (batBadge != null) setBadge(batBadge, ignoring(), "Unrestricted", "Tap to fix");
        if (notifBadge != null && Build.VERSION.SDK_INT >= 33) {
            boolean notifOk = checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED
                    && nm.areNotificationsEnabled();
            setBadge(notifBadge, notifOk, "Allowed", "Tap to allow");
        }
        if (exactBadge != null && Build.VERSION.SDK_INT >= 31) {
            setBadge(exactBadge, getSystemService(AlarmManager.class).canScheduleExactAlarms(), "Allowed", "Tap to allow");
        }
        if (fsiBadge != null && Build.VERSION.SDK_INT >= 34) {
            setBadge(fsiBadge, nm.canUseFullScreenIntent(), "Allowed", "Tap to allow");
        }
        if (ovBadge != null) setBadge(ovBadge, Settings.canDrawOverlays(this), "Allowed", "Tap to allow");
        if (kaBadge != null) {
            boolean guardOn = on(this, "ka", false);
            boolean hidden = isKeepHidden(this);
            setBadge(kaBadge, guardOn && hidden, "Hidden \u2713", guardOn ? "Visible" : "Guard off");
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
