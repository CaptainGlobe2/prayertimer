package io.rfsj.adiraiprayer;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

/** Foreground service whose quiet notification keeps Android from killing prayer reminder alarms. */
public class S extends Service {
    static volatile boolean running;

    @Override public IBinder onBind(Intent i) { return null; }

    /** App swiped away from recents: register the next alarm again. */
    @Override public void onTaskRemoved(Intent root) {
        M.schedule(this, System.currentTimeMillis() * 8 + 7);
        super.onTaskRemoved(root);
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        running = true;
        M.ensureTimes(this);
        M.keepChannel(this);
        if (i == null) M.schedule(this, System.currentTimeMillis() * 8 + 7); // restarted by Android after being killed
        Notification.Builder b = new Notification.Builder(this, "keep")
                .setSmallIcon(R.drawable.ic_stat)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, M.class), PendingIntent.FLAG_IMMUTABLE));
        P.Phase ph = P.phase(M.lines(this), System.currentTimeMillis(), M.iqAll(this));
        b.setContentTitle(P.nameAt(ph.idx, ph.azaan) + (ph.iqamah ? " Iqamah  •  " : "  •  ") + M.fmt(this, P.hm(ph.target())))
                .setContentText(ph.iqamah
                        ? "Next azaan: " + P.nameAt(ph.nextIdx, ph.nextAzaan) + " " + M.fmt(this, P.hm(ph.nextAzaan))
                        : "Next prayer in Adirampattinam")
                .setWhen(ph.target()).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true);
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, b.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, b.build());
        return START_STICKY;
    }

    @Override public void onDestroy() {
        running = false;
        super.onDestroy();
    }
}
