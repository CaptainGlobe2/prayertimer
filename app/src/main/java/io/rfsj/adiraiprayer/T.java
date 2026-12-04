package io.rfsj.adiraiprayer;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class T extends BroadcastReceiver {
    @Override public void onReceive(final Context c, Intent i) {
        M.ensureTimes(c);
        String a = i.getAction();
        if (M.DISMISS.equals(a)) { M.dismissTimers(c); return; }
        if (M.MINUTE.equals(a)) { W.render(c); return; }
        long key = 0;
        if (M.EVT.equals(a)) {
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
            key = P.key(i.getLongExtra("e", now), k);
            if (k == 0) {
                long left = target - now;
                if (left >= 10000) {
                    if (M.on(c, "tp", true)) {
                        M.timer(c, n, (int) (left / 1000), 1);
                        if (M.on(c, "dt", true)) M.armDismiss(c, 2, target + (third ? 10 : M.iq(c, p)) * 60000L + 2500);
                    }
                    if (M.on(c, "np", true))
                        M.note(c, n, (third ? "Starts at " : "Azaan at ") + M.fmt(c, P.hm(target)), target, true, left + 60000, M.col(p));
                }
            } else if (k == 1) {
                int post = M.iq(c, p);
                if (!third && M.on(c, "ip", false)) M.timer(c, n + " Iqamah", post * 60, 2);
                if (!third && M.on(c, "ti", true))
                    M.note(c, "Iqamah • " + n, "Iqamah at " + M.fmt(c, P.hm(target + post * 60000L)), target, false, target + post * 60000L - now, M.col(p));
                else M.cancelNote(c);
            } else if (k == 6) {
                M.dndOn(c, target + M.val(c, "dnda", 35, 1, 120) * 60000L);
            } else if (k == 7) {
                M.dndOff(c);
            }
        }
        if (key != 0) M.after(c, key);
        else M.after(c);
    }
}
