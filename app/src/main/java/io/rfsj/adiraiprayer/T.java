package io.rfsj.adiraiprayer;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class T extends BroadcastReceiver {
    @Override public void onReceive(final Context c, Intent i) {
        M.ensureTimes(c);
        String a = i.getAction();
        if (M.STOP.equals(a)) { M.stopAlert(c); return; }
        if (M.TEST.equals(a)) {
            M.cancelNote(c);
            M.alert(c, "Test reminder", "Your before-iqamah reminder sounds like this", M.col(2), M.rings(c, "rir"), 30000);
            return;
        }
        if (M.MINUTE.equals(a)) { W.render(c); return; }

        if (M.EVT_RING.equals(a) || M.EVT.equals(a)) {
            int k = i.getIntExtra("k", 2);
            if (k == 2) {
                M.refresh(c);
                M.after(c);
                return;
            }
            String n = i.getStringExtra("n");
            int p = i.getIntExtra("p", 0);
            boolean third = p == 5;
            long target = i.getLongExtra("t", 0), now = System.currentTimeMillis();
            long fireAt = i.getLongExtra("e", now);
            boolean fresh = now - fireAt < M.STALE;
            long key = P.key(fireAt, k);
            long iqAt = third ? 0 : target + M.iq(c, p) * 60000L;

            // Advance & re-arm the next AlarmClock FIRST before doing anything else
            if (M.EVT_RING.equals(a)) {
                M.sp(c).edit().putLong("rk", key).apply();
                M.scheduleRing(c);
            }

            if (k == 0) {
                long left = target - now;
                if (left >= 10000 && (third || M.on(c, "np", true)))
                    M.note(c, n, (third ? "Starts at " : "Azaan at ") + M.fmt(c, P.hm(target)), target, left, M.col(p));
            } else if (k == 1) {
                if (!third && M.on(c, "ti", true) && iqAt > now)
                    M.note(c, n + " Iqamah", "Iqamah at " + M.fmt(c, P.hm(iqAt)), iqAt, iqAt - now, M.col(p));
                else M.cancelNote(c);
                if (fresh && (third ? M.on(c, "l3r", false) : M.on(c, "az", true)))
                    M.alert(c, third ? "Last third of the night" : n + " Azaan",
                            third ? "It has started" : "Iqamah at " + M.fmt(c, P.hm(iqAt)), M.col(p),
                            M.rings(c, "azr"), third ? 30000 : iqAt - now);
            } else if (k == 4) {
                long left = iqAt - now;
                if (fresh && left > 0 && M.beforeIq(c) > 0)
                    M.alert(c, n + " Iqamah in " + Math.max(1, Math.round(left / 60000f)) + " min",
                            "Iqamah at " + M.fmt(c, P.hm(iqAt)), M.col(p), M.rings(c, "rir"), left);
            } else if (k == 5) {
                M.stopAlert(c);
            } else if (k == 6) {
                M.dndOn(c, target + M.val(c, "dnda", 35, 1, 120) * 60000L);
            } else if (k == 7) {
                M.dndOff(c);
            }

            if (M.EVT_RING.equals(a)) {
                M.dndOff(c);
                W.all(c);
                M.keep(c);
            } else {
                M.afterSilent(c, key);
            }
            return;
        }

        // BOOT_COMPLETED, MY_PACKAGE_REPLACED, TIME_SET, TIMEZONE_CHANGED
        M.after(c);
    }
}
