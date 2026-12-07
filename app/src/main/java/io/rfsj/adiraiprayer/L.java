package io.rfsj.adiraiprayer;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;

/**
 * Plays a prayer reminder itself, like a Clock app: the sound belongs to this foreground service, not to a
 * notification, so swiping the notification away or opening the shade cannot cut it off. Alarm mode loops the
 * alarm sound (30 s at most), shows a full-screen Stop page over the lock screen and can only be ended by Stop.
 * Single mode plays one short sound.
 */
public class L extends Service {
    static volatile boolean running;

    private final Handler h = new Handler(Looper.getMainLooper());
    private MediaPlayer mp;
    private PowerManager.WakeLock wl;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (i == null) { stopSelf(); return START_NOT_STICKY; }
        String title = i.getStringExtra("t"), text = i.getStringExtra("x");
        int color = i.getIntExtra("c", U.ACCENT);
        boolean ring = i.getBooleanExtra("r", true);
        long max = i.getLongExtra("m", 30000);
        long len = ring ? Math.min(30000, max) : 6000;
        if (len < 1000) { stopSelf(); return START_NOT_STICKY; }

        silence(); // a newer reminder replaces one that is still sounding
        h.removeCallbacksAndMessages(null);
        try {
            Notification n = notification(title, text, color, ring);
            if (Build.VERSION.SDK_INT >= 34) startForeground(M.ALERT, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED);
            else startForeground(M.ALERT, n);
        } catch (RuntimeException e) { // Android refused a foreground start: fall back to a plain notification
            M.alertNote(this, title, text, color, ring, max);
            stopSelf();
            return START_NOT_STICKY;
        }
        running = ring;

        PowerManager pm = getSystemService(PowerManager.class);
        wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "adirai:ring");
        wl.acquire(len + 5000);

        play(ring);
        if (ring) buzz();
        h.postDelayed(() -> finish(!ring), len);
        return START_NOT_STICKY;
    }

    private Notification notification(String title, String text, int color, boolean ring) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        NotificationChannel ch = new NotificationChannel("ringing", "Prayer reminder (sound plays from the app)", NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(null, null); // the service plays the sound itself
        ch.enableVibration(false);
        ch.setBypassDnd(true);
        nm.createNotificationChannel(ch);

        PendingIntent stop = M.stopIntent(this);
        Intent page = new Intent(this, K.class).putExtra("t", title).putExtra("x", text).putExtra("c", color)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
        PendingIntent full = PendingIntent.getActivity(this, 6, page, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(this, "ringing")
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setColor(color)
                .setCategory(ring ? Notification.CATEGORY_ALARM : Notification.CATEGORY_REMINDER)
                .setOngoing(true)
                .setContentIntent(ring ? full : M.open(this))
                .addAction(new Notification.Action.Builder((Icon) null, "Stop", stop).build());
        if (ring) b.setFullScreenIntent(full, true);
        return b.build();
    }

    private void play(boolean ring) {
        Uri u = ring ? Settings.System.DEFAULT_ALARM_ALERT_URI : Settings.System.DEFAULT_NOTIFICATION_URI;
        for (int attempt = 0; attempt < 2 && mp == null; attempt++) {
            try {
                MediaPlayer m = new MediaPlayer();
                m.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(ring ? AudioAttributes.USAGE_ALARM : AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
                m.setDataSource(this, u != null ? u : Settings.System.DEFAULT_RINGTONE_URI);
                m.setLooping(ring);
                m.prepare();
                m.start();
                mp = m;
            } catch (Exception e) {
                u = Settings.System.DEFAULT_RINGTONE_URI; // phone has no default alarm sound: try the ringtone
            }
        }
    }

    private void buzz() {
        Vibrator v = getSystemService(Vibrator.class);
        if (v != null && v.hasVibrator()) v.vibrate(VibrationEffect.createWaveform(new long[]{0, 600, 500}, 0),
                new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
    }

    private void silence() {
        if (mp != null) { try { mp.stop(); } catch (Exception ignored) { } mp.release(); mp = null; }
        Vibrator v = getSystemService(Vibrator.class);
        if (v != null) v.cancel();
        if (wl != null && wl.isHeld()) wl.release();
        running = false;
    }

    /** keep = leave the notification in the shade (single sound), otherwise remove it. */
    private void finish(boolean keep) {
        silence();
        stopForeground(keep ? Service.STOP_FOREGROUND_DETACH : Service.STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override public void onDestroy() {
        h.removeCallbacksAndMessages(null);
        silence();
        super.onDestroy();
    }
}
