package io.rfsj.adiraiprayer;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Pure logic (no Android classes): Adirampattinam (IST) prayer calculations and event scheduling. */
final class P {
    static final String[] N = {"Fajr", "Dhuhr", "Asr", "Maghrib", "Isha"};
    static final ZoneId Z = ZoneId.of("Asia/Kolkata");

    /** The stored line of day d split into {date, fajr, dhuhr, asr, maghrib, isha}, falling back to A.line(d). */
    static String[] row(List<String> lines, LocalDate d) {
        String k = d.toString();
        if (lines != null) {
            for (String l : lines) if (l.startsWith(k)) return l.split(",");
        }
        return A.line(d).split(",");
    }

    static long at(LocalDate d, String hhmm) {
        return d.atTime(LocalTime.parse(hhmm)).atZone(Z).toInstant().toEpochMilli();
    }

    static String hm(long ms) {
        return Instant.ofEpochMilli(ms).atZone(Z).format(DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT));
    }

    static String addMinutesHm(String hhmm, int mins) {
        return LocalTime.parse(hhmm).plusMinutes(mins).format(DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT));
    }

    private static String p2(long x) { return x < 10 ? "0" + x : "" + x; }

    /** Time left with seconds: "1h 12m 05s", "12m 05s", "05s". */
    static String left(long ms) {
        long s = Math.max(0, ms / 1000), h = s / 3600, m = s / 60 % 60;
        if (h > 0) return h + "h " + p2(m) + "m " + p2(s % 60) + "s";
        if (m > 0) return m + "m " + p2(s % 60) + "s";
        return p2(s) + "s";
    }

    /** Clock-style countdown: "01:12:05" or "12:05". */
    static String leftClock(long ms) {
        long s = Math.max(0, ms / 1000), h = s / 3600, m = s / 60 % 60, sec = s % 60;
        if (h > 0) return p2(h) + ":" + p2(m) + ":" + p2(sec);
        return p2(m) + ":" + p2(sec);
    }

    /** Prayer name; Dhuhr is Jumu'ah on Fridays. */
    static String name(int i, LocalDate d) {
        return i == 1 && d.getDayOfWeek() == DayOfWeek.FRIDAY ? "Jumu'ah" : N[i];
    }

    static String nameAt(int i, long ms) {
        return name(i, Instant.ofEpochMilli(ms).atZone(Z).toLocalDate());
    }

    /**
     * Start of the last third of the night (maghrib to fajr) for the night that is under way or next.
     */
    static long lastThird(List<String> lines, long now) {
        LocalDate d = Instant.ofEpochMilli(now).atZone(Z).toLocalDate();
        String[] y = row(lines, d.minusDays(1)), t = row(lines, d), n = row(lines, d.plusDays(1));
        long fajr = at(d, t[1]), m, f;
        if (now < fajr) { // after midnight: the night began yesterday
            m = at(d.minusDays(1), y[4]);
            f = fajr;
        } else {
            m = at(d, t[4]);
            f = at(d.plusDays(1), n[1]);
        }
        return m + (f - m) * 2 / 3;
    }

    /**
     * Display state for today:
     * {current prayer idx (0..4; Isha before Fajr),
     *  next prayer idx (0..4; tomorrow's Fajr=0 after Isha),
     *  next prayer time ms,
     *  current prayer time ms (previous prayer start for progress bar)}.
     */
    static long[] state(List<String> lines, long now) {
        LocalDate d = Instant.ofEpochMilli(now).atZone(Z).toLocalDate();
        String[] r = row(lines, d);
        int cur = 4, nx = -1;
        long nt = 0, pt = 0;
        for (int i = 0; i < 5; i++) {
            long t = at(d, r[i + 1]);
            if (t <= now) { cur = i; pt = t; }
            else if (nx < 0) { nx = i; nt = t; }
        }
        if (nx == 0) {
            String[] y = row(lines, d.minusDays(1));
            pt = at(d.minusDays(1), y[5]);
        }
        if (nx < 0) {
            String[] n = row(lines, d.plusDays(1));
            nx = 0;
            nt = at(d.plusDays(1), n[1]);
        }
        return new long[]{cur, nx, nt, pt};
    }

    /** What the big countdown on screen is counting to. */
    static final class Phase {
        boolean iqamah;     // true between an azaan and its iqamah
        int idx;            // prayer being counted to: the one awaiting iqamah, otherwise the next azaan
        long azaan, iqamahAt; // times of prayer idx
        int nextIdx;        // the next azaan
        long nextAzaan;
        long from;          // start of the current countdown, for the progress bar

        long target() { return iqamah ? iqamahAt : azaan; }
    }

    /** After an azaan the countdown goes to its iqamah; after the iqamah it goes to the next azaan. */
    static Phase phase(List<String> lines, long now, int[] iq) {
        long[] s = state(lines, now);
        int cur = (int) s[0], nx = (int) s[1];
        long curAt = s[3];
        if (curAt > now || curAt == 0) { // defensive: find the previous azaan on yesterday's row
            LocalDate y = Instant.ofEpochMilli(now).atZone(Z).toLocalDate().minusDays(1);
            curAt = at(y, row(lines, y)[5]);
        }
        long curIqamah = curAt + iq[cur] * 60000L;
        Phase p = new Phase();
        p.nextIdx = nx;
        p.nextAzaan = s[2];
        p.iqamah = now >= curAt && now < curIqamah;
        p.idx = p.iqamah ? cur : nx;
        p.azaan = p.iqamah ? curAt : s[2];
        p.iqamahAt = p.azaan + iq[p.idx] * 60000L;
        p.from = p.iqamah ? curAt : Math.min(curIqamah, now);
        return p;
    }

    /** When the "before iqamah" reminder fires: never earlier than the azaan itself. */
    static long beforeIqamah(long azaan, int iqMins, int before) {
        return azaan + Math.max(0, iqMins - before) * 60000L;
    }

    /** Start of the last third of the night that ends at Fajr on day d. */
    static long third(List<String> lines, LocalDate d) {
        String[] t = row(lines, d), y = row(lines, d.minusDays(1));
        long m = at(d.minusDays(1), y[4]), f = at(d, t[1]);
        return m + (f - m) * 2 / 3;
    }

    /** Countdown without seconds: "1h 12m", "12m", "<1m". */
    static String leftMin(long ms) {
        long m = Math.max(0, ms / 60000);
        return m < 1 ? "<1m" : m < 60 ? m + "m" : m / 60 + "h " + m % 60 + "m";
    }

    /** Text size (sp) for a widget list row so it fits comfortably. */
    static float lineSize(int wDp) { return Math.max(10f, Math.min(14f, Math.max(40, wDp - 24) / 11.5f)); }

    /** For a widget w x h dp: {prayers shown, text lines that fit}. */
    static int[] fit(int wDp, int hDp, boolean countdown) {
        int lines = Math.max(1, (int) ((hDp - 20) / (lineSize(wDp) * 1.45f)));
        return new int[]{wDp >= 130 ? count(lines, countdown) : 1, lines};
    }

    /** How many prayers a widget with this many text lines shows. */
    static int count(int lines, boolean countdown) { return lines < 4 ? 1 : Math.min(5, lines - (countdown ? 2 : 1)); }

    /** True overnight (after Isha or before Fajr), when the last third is the next thing to happen. */
    static boolean nightNow(List<String> lines, long now) {
        LocalDate d = Instant.ofEpochMilli(now).atZone(Z).toLocalDate();
        String[] t = row(lines, d);
        return t != null && (now < at(d, t[1]) || now >= at(d, t[5]));
    }

    /**
     * What a widget shows, as {name, "HH:mm", target millis, "1" if it is the next prayer}.
     */
    static List<String[]> upcoming(List<String> lines, long now, int n) {
        LocalDate d = Instant.ofEpochMilli(now).atZone(Z).toLocalDate();
        String[] r = row(lines, d), t = row(lines, d.plusDays(1));
        List<String[]> out = new ArrayList<>();
        List<String[]> seq = new ArrayList<>();
        for (int i = 0; i < 5; i++) seq.add(new String[]{name(i, d), r[i + 1], "" + at(d, r[i + 1])});
        for (int i = 0; i < 5; i++) seq.add(new String[]{name(i, d.plusDays(1)), t[i + 1], "" + at(d.plusDays(1), t[i + 1])});
        int nx = 5;
        for (int i = 4; i >= 0; i--) if (at(d, r[i + 1]) > now) nx = i;
        boolean roll = n >= 5 && nx == 5; // after Isha the full list rolls to tomorrow's 5 prayers
        int from = roll ? 5 : n >= 5 ? 0 : nx, to = roll ? 10 : n >= 5 ? 5 : Math.min(seq.size(), nx + n);
        for (int k = from; k < to; k++) out.add(new String[]{seq.get(k)[0], seq.get(k)[1], seq.get(k)[2], k == nx ? "1" : "0"});
        return out;
    }

    /** Orders events: by time, then kind (so two events at the same time are both handled, in order). */
    static long key(long time, int kind) { return time * 8 + kind; }

    private static long[] pick(long[] best, long time, int kind, int idx, long target, long afterKey) {
        if (key(time, kind) <= afterKey) return best;
        if (best != null && key(best[0], (int) best[1]) <= key(time, kind)) return best;
        return new long[]{time, kind, idx, target};
    }

    /**
     * Next audible event after `afterKey`: {fireAt, kind (1=azaan/last-third, 4=before-iqamah, 5=iqamah), idx, prayerTime}, or null.
     * `azMask`, `iqMask`, and `beforeMask` are 5-bit per-prayer masks (bit i = prayer i enabled).
     */
    static long[] nextRing(List<String> lines, long afterKey, int azMask, boolean ringL3, int iqMask, int[] iq, int before, int beforeMask) {
        long[] best = null;
        for (String l : lines) {
            String[] f = l.split(",");
            LocalDate d = LocalDate.parse(f[0]);
            if (ringL3) {
                long q = third(lines, d);
                if (q != 0) best = pick(best, q, 1, 5, q, afterKey);
            }
            for (int i = 0; i < 5; i++) {
                long t = at(d, f[i + 1]);
                if ((azMask >> i & 1) == 1) best = pick(best, t, 1, i, t, afterKey);
                if (before > 0 && (beforeMask >> i & 1) == 1) best = pick(best, beforeIqamah(t, iq[i], before), 4, i, t, afterKey);
                if ((iqMask >> i & 1) == 1) best = pick(best, t + iq[i] * 60000L, 5, i, t, afterKey);
            }
        }
        return best;
    }

    /** Returns up to `limit` upcoming audible events after `afterKey` (covers ~24-36h of alarms). */
    static List<long[]> upcomingRings(List<String> lines, long afterKey, int azMask, boolean ringL3, int iqMask, int[] iq, int before, int beforeMask, int limit) {
        List<long[]> out = new ArrayList<>();
        long k = afterKey;
        for (int n = 0; n < limit; n++) {
            long[] e = nextRing(lines, k, azMask, ringL3, iqMask, iq, before, beforeMask);
            if (e == null) break;
            out.add(e);
            k = key(e[0], (int) e[1]);
        }
        return out;
    }

    /**
     * Next silent/maintenance event after `afterKey`: {fireAt, kind (0=countdown, 1=silent azaan note, 3=daily refresh, 5=silent iqamah, 6/7=DND), idx, prayerTime}, or null.
     */
    static long[] nextSilent(List<String> lines, long afterKey, long pre, boolean third, int azMask, int iqMask, long dndB, long dndA, int[] iq) {
        long[] best = null;
        for (String l : lines) {
            String[] f = l.split(",");
            LocalDate d = LocalDate.parse(f[0]);
            best = pick(best, d.atStartOfDay(Z).toInstant().toEpochMilli() + 5000, 3, 0, 0, afterKey);
            if (third) {
                long q = third(lines, d);
                if (q != 0) best = pick(best, q - pre, 0, 5, q, afterKey);
            }
            for (int i = 0; i < 5; i++) {
                long t = at(d, f[i + 1]);
                best = pick(best, t - pre, 0, i, t, afterKey);
                if ((azMask >> i & 1) == 0) best = pick(best, t, 1, i, t, afterKey);
                if ((iqMask >> i & 1) == 0) best = pick(best, t + iq[i] * 60000L, 5, i, t, afterKey);
                if (dndB > 0) {
                    best = pick(best, t - dndB, 6, i, t, afterKey);
                    best = pick(best, t + dndA, 7, i, t, afterKey);
                }
            }
        }
        return best;
    }
}
