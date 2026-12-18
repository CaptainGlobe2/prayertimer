package io.rfsj.adiraiprayer;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;

public class T extends BroadcastReceiver {
    @Override public void onReceive(final Context c, Intent i) {
        Context app = c.getApplicationContext();
        if (app == null) app = c;
        M.ensureTimes(app);
        String a = i.getAction();
        if (M.STOP.equals(a)) { M.stopAlert(app); O.drop(); return; }
        if (M.OVD.equals(a)) { O.end(); M.cancelNote(app); return; }
        if (M.SNOOZE.equals(a)) {
            M.alert(app, i.getStringExtra("t"), i.getStringExtra("x"), i.getIntExtra("c", 0),
                    i.getBooleanExtra("r", true), i.getLongExtra("m", 30000));
            return;
        }
        if (M.TEST.equals(a)) {
            app.getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "adirai:test").acquire(15000);
            M.cancelNote(app);
            M.alert(app, "Test reminder", "Your before-iqamah reminder sounds like this", M.col(2), M.rings(app, "rir"), 30000);
            return;
        }
        if (M.MINUTE.equals(a)) { M.watchdog(app); W.render(app); return; }

        if (M.EVT_RING.equals(a) || M.EVT.equals(a)) {
            int k = i.getIntExtra("k", 2);
            if (k == 2 || k == 3) {
                if (k == 2) M.refresh(app);
                M.after(app);
                return;
            }
            String n = i.getStringExtra("n");
            int p = i.getIntExtra("p", 0);
            boolean third = p == 5;
            long target = i.getLongExtra("t", 0), now = System.currentTimeMillis();
            long fireAt = i.getLongExtra("e", now);
            long key = P.key(fireAt, k);
            long iqAt = third ? 0 : target + M.iq(app, p) * 60000L;
            boolean fresh = (now - fireAt < M.STALE) || (k == 1 && !third && now < iqAt);

            if (M.EVT_RING.equals(a)) {
                app.getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "adirai:ring_rx").acquire(15000);
                M.sp(app).edit().putLong("rk", key).commit();
                M.scheduleRing(app, false);
            }

            boolean ov = M.on(app, "ov", false);
            boolean muted = !third && M.muted(app, p);
            if (k == 0) {
                long left = target - now;
                if (!muted && left >= 10000 && (third || M.on(app, "np", true)))
                    M.note(app, n, (third ? "Starts at " : "Azaan at ") + M.fmt(app, P.hm(target)), target, left, M.col(p), false, false);
            } else if (k == 1) {
                long ovStop = iqAt - 5 * 60000L;
                boolean showOv = ov && !third && !muted && now < ovStop;
                if (!third && !muted && M.on(app, "ti", true) && iqAt > now)
                    M.note(app, n + " Iqamah", "Iqamah at " + M.fmt(app, P.hm(iqAt)), iqAt, iqAt - now, M.col(p), false, showOv);
                else M.cancelNote(app);
                if (showOv) O.show(app, iqAt, M.col(p), n + " Iqamah", ovStop);
                if (fresh && (third ? M.on(app, "l3r", false) : M.on(app, "az", true) && M.prayerOn(app, p) && !muted)) {
                    M.alert(app, third ? "Last third of the night" : n + " Azaan",
                            third ? "It has started" : "Iqamah at " + M.fmt(app, P.hm(iqAt)), M.col(p),
                            M.rings(app, "azr"), third ? 30000 : iqAt - now);
                }
            } else if (k == 4) {
                long left = iqAt - now;
                if (left <= 5 * 60000L + 15000L) O.hide();
                if (fresh && left > 0 && M.beforeIq(app) > 0 && M.prayerOn(app, p) && !muted) {
                    M.alert(app, n + " Iqamah in " + Math.max(1, Math.round(left / 60000f)) + " min",
                            "Iqamah at " + M.fmt(app, P.hm(iqAt)), M.col(p), M.rings(app, "rir"), left);
                }
            } else if (k == 5) {
                M.stopAlert(app);
                O.hide();
                boolean ringNow = fresh && !third && M.on(app, "iqa", false) && M.prayerOn(app, p) && !muted;
                if (ringNow) {
                    M.alert(app, n + " Iqamah", "Iqamah is now", M.col(p), M.rings(app, "iqar"), 30000);
                }
                long cuEnd = iqAt + M.val(app, "cum", 25, 5, 90) * 60000L;
                if (!third && !muted && M.on(app, "cu", false) && cuEnd > now) {
                    if (ov) O.showUp(app, target, cuEnd, M.col(p), n, ringNow || L.running);
                    M.note(app, "Since " + n + " azaan", "Counting up since the azaan", target, cuEnd - now, M.col(p), true, ov);
                } else {
                    M.cancelNote(app);
                }
            } else if (k == 6) {
                M.dndOn(app, target + M.val(app, "dnda", 35, 1, 120) * 60000L);
            } else if (k == 7) {
                M.dndOff(app);
            }

            if (M.EVT_RING.equals(a)) {
                M.dndOff(app);
                W.all(app);
                M.keep(app);
                M.ensureWatchdog(app);
            } else {
                M.afterSilent(app, key);
            }
            return;
        }

        // BOOT_COMPLETED, QUICKBOOT_POWERON, MY_PACKAGE_REPLACED, TIME_SET, TIMEZONE_CHANGED
        M.after(app);
    }
}
