package io.rfsj.adiraiprayer;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Full-screen alarm page: shows over the lock screen, turns the screen on and has one big Stop button. */
public class K extends Activity {
    private TextView title, text;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(U.BG);
        getWindow().setNavigationBarColor(U.BG);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(U.BG);
        root.setPadding(U.dp(this, 28), U.dp(this, 28), U.dp(this, 28), U.dp(this, 28));

        title = U.txt(this, "", 32f, U.TXT, true);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));

        text = U.txt(this, "", 18f, U.TXT_DIM, false);
        text.setGravity(Gravity.CENTER);
        text.setPadding(0, U.dp(this, 10), 0, U.dp(this, 48));
        root.addView(text, new LinearLayout.LayoutParams(-1, -2));

        TextView stop = U.actionBtn(this, "STOP", true, v -> { M.stopAlert(this); finish(); });
        stop.setTextSize(22f);
        stop.setPadding(0, U.dp(this, 24), 0, U.dp(this, 24));
        root.addView(stop, new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);
        show(getIntent());
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        show(i);
    }

    private void show(Intent i) {
        title.setText(i.getStringExtra("t"));
        text.setText(i.getStringExtra("x"));
        title.setTextColor(i.getIntExtra("c", U.TXT));
    }

    final Runnable watch = new Runnable() {
        @Override public void run() {
            if (!L.running) { finish(); return; } // stopped, timed out, or iqamah time reached
            title.postDelayed(this, 500);
        }
    };

    @Override protected void onResume() {
        super.onResume();
        title.postDelayed(watch, 1500); // gives the service a moment to start
    }

    @Override protected void onPause() {
        super.onPause();
        title.removeCallbacks(watch);
    }
}
